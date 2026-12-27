package com.snowtrack.app.tracking

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.snowtrack.app.MainActivity
import com.snowtrack.app.R
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.HighlightEntity
import com.snowtrack.app.data.db.SegmentEntity
import com.snowtrack.app.data.db.SessionEntity
import com.snowtrack.app.data.db.TrackPointEntity
import com.snowtrack.app.model.LatLon
import com.snowtrack.app.util.Fmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Háttérben (lezárt képernyővel is) futó mérés:
 * FusedLocationProvider + barométer + (csúszás közben) gyorsulásmérő.
 */
class TrackingService : Service() {

    private lateinit var app: SnowTrackApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dbExecutor = Executors.newSingleThreadExecutor()
    private val dbDispatcher = dbExecutor.asCoroutineDispatcher()

    private lateinit var fused: FusedLocationProviderClient
    private lateinit var sensorManager: SensorManager
    private var pressureSensor: Sensor? = null
    private var accelSensor: Sensor? = null

    private var engine: TrackingEngine? = null
    private var sessionId = 0L
    private var startTime = 0L
    private var running = false
    private var stopping = false
    private var locationActive = false

    private var pressureHpa: Float? = null
    private var baroOffset: Double? = null
    private var lastLocationTime = 0L
    private var lastNotifyTime = 0L
    private var accelRegistered = false
    private var lastHighlightText: String? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private var prefsJob: Job? = null
    private val trail = ArrayDeque<LatLon>()

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            for (loc in result.locations) handleLocation(loc)
        }
    }

    private val pressureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val p = event.values[0]
            val prev = pressureHpa
            pressureHpa = if (prev == null) p else prev + 0.25f * (p - prev)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val impactDetector = ImpactDetector(
        onAirtime = { time, duration -> engine?.onAirtime(time, duration) },
        onImpact = { time, peak -> engine?.onImpact(time, peak) }
    )

    private val engineListener = object : TrackingEngine.Listener {
        override fun onPoint(point: TrackPointEntity) {
            scope.launch(dbDispatcher) { app.db.trackPointDao().insert(point) }
        }

        override fun onSegment(segment: SegmentEntity) {
            scope.launch(dbDispatcher) { app.db.segmentDao().insert(segment) }
        }

        override fun onTypeChanged(oldType: String, newType: String, time: Long) {
            updateAccelerometer(newType == SegmentType.RUN)
            if (app.prefs.autoRecord.value) {
                if (newType == SegmentType.RUN) {
                    scope.launch(Dispatchers.IO) { app.camera.startRecording(silent = true) }
                } else if (oldType == SegmentType.RUN) {
                    scope.launch(Dispatchers.IO) { app.camera.stopRecording(silent = true) }
                }
            }
            updateNotification(force = true)
        }

        override fun onHighlight(highlight: HighlightEntity) {
            scope.launch(dbDispatcher) { app.db.highlightDao().insert(highlight) }
            lastHighlightText = "${Fmt.clock(highlight.timestamp)} · ${highlight.label}"
            TrackingState.live.update { it.copy(lastHighlight = lastHighlightText) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as SnowTrackApp
        fused = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startTracking()
            ACTION_STOP -> stopTracking()
            else -> if (!running) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startTracking() {
        if (running) return
        running = true
        stopping = false
        startTime = System.currentTimeMillis()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification("Indítás…"),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        )
        acquireWakeLock()

        scope.launch {
            val title = "Napi mérés " + Fmt.dateLong(startTime)
            val id = withContext(dbDispatcher) {
                app.db.sessionDao().insert(SessionEntity(startTime = startTime, title = title))
            }
            sessionId = id
            engine = TrackingEngine(id, engineListener)
            trail.clear()
            TrackingState.trail.value = emptyList()
            TrackingState.live.value = LiveState(
                tracking = true,
                sessionId = id,
                startTime = startTime,
                hasBarometer = pressureSensor != null
            )
            pressureSensor?.let {
                sensorManager.registerListener(pressureListener, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            if (!requestLocation()) {
                stopTracking()
                return@launch
            }
            prefsJob = launch {
                app.prefs.batterySaver.drop(1).collect { requestLocation() }
            }
        }
    }

    private fun requestLocation(): Boolean {
        return try {
            val saver = app.prefs.batterySaver.value
            val interval = if (saver) 3_000L else 1_000L
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, interval)
                .setMinUpdateIntervalMillis(interval)
                .setWaitForAccurateLocation(false)
                .build()
            if (locationActive) fused.removeLocationUpdates(locationCallback)
            fused.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            locationActive = true
            true
        } catch (e: SecurityException) {
            false
        }
    }

    private fun handleLocation(loc: Location) {
        val eng = engine ?: return
        if (!running || stopping) return
        val time = if (loc.time > 0) loc.time else System.currentTimeMillis()
        if (time <= lastLocationTime) return
        if (loc.hasAccuracy() && loc.accuracy > MAX_ACCURACY_M) return

        val prevTime = lastLocationTime
        lastLocationTime = time
        val alt = fusedAltitude(loc)
        val speedMs = if (loc.hasSpeed()) loc.speed.toDouble() else {
            val last = trail.lastOrNull()
            if (last != null && prevTime > 0) {
                com.snowtrack.app.util.GeoUtils.haversineM(last.lat, last.lon, loc.latitude, loc.longitude) /
                    ((time - prevTime) / 1000.0).coerceAtLeast(0.5)
            } else 0.0
        }

        eng.process(Sample(time, loc.latitude, loc.longitude, alt, speedMs))

        trail.addLast(LatLon(loc.latitude, loc.longitude))
        while (trail.size > MAX_TRAIL) trail.removeFirst()
        TrackingState.trail.value = trail.toList()

        val totals = eng.totals()
        TrackingState.live.update {
            it.copy(
                hasFix = true,
                lat = loc.latitude,
                lon = loc.longitude,
                altitude = alt,
                speedKmh = speedMs * 3.6,
                type = eng.currentType,
                runs = totals.runs,
                runDistanceM = totals.distanceM,
                runDropM = totals.dropM,
                topSpeedKmh = totals.topSpeedKmh,
                accuracy = if (loc.hasAccuracy()) loc.accuracy else 0f
            )
        }
        updateNotification(force = false)
    }

    private fun fusedAltitude(loc: Location): Double {
        val gpsAlt = if (Build.VERSION.SDK_INT >= 34 && loc.hasMslAltitude()) {
            loc.mslAltitudeMeters
        } else {
            loc.altitude
        }
        val p = pressureHpa ?: return gpsAlt
        val baroAlt = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, p).toDouble()
        val goodVertical = !loc.hasVerticalAccuracy() || loc.verticalAccuracyMeters < 25f
        if (loc.hasAltitude() && goodVertical) {
            val diff = gpsAlt - baroAlt
            val current = baroOffset
            baroOffset = if (current == null) diff else current + 0.02 * (diff - current)
        }
        return baroAlt + (baroOffset ?: 0.0)
    }

    private fun updateAccelerometer(enable: Boolean) {
        val sensor = accelSensor ?: return
        if (enable && !accelRegistered) {
            val delay = if (app.prefs.batterySaver.value) SensorManager.SENSOR_DELAY_UI else SensorManager.SENSOR_DELAY_GAME
            sensorManager.registerListener(impactDetector, sensor, delay)
            accelRegistered = true
        } else if (!enable && accelRegistered) {
            sensorManager.unregisterListener(impactDetector)
            accelRegistered = false
        }
    }

    private fun stopTracking() {
        if (stopping) return
        if (!running) {
            stopSelf()
            return
        }
        stopping = true
        running = false
        prefsJob?.cancel()
        if (locationActive) {
            fused.removeLocationUpdates(locationCallback)
            locationActive = false
        }
        sensorManager.unregisterListener(pressureListener)
        sensorManager.unregisterListener(impactDetector)
        accelRegistered = false

        val eng = engine
        val wasRunning = eng?.currentType == SegmentType.RUN
        eng?.finish(System.currentTimeMillis())
        engine = null
        if (wasRunning && app.prefs.autoRecord.value) {
            scope.launch(Dispatchers.IO) { app.camera.stopRecording(silent = true) }
        }

        TrackingState.live.update { it.copy(tracking = false, type = SegmentType.IDLE, speedKmh = 0.0) }

        val sid = sessionId
        val end = System.currentTimeMillis()
        scope.launch {
            withContext(dbDispatcher) {
                val dao = app.db.sessionDao()
                val count = app.db.trackPointDao().count(sid)
                if (count < 2) {
                    dao.delete(sid)
                } else {
                    dao.getById(sid)?.let { dao.update(it.copy(endTime = end)) }
                }
            }
            releaseWakeLock()
            ServiceCompat.stopForeground(this@TrackingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SnowTrack:tracking").apply {
            setReferenceCounted(false)
            acquire(12L * 60 * 60 * 1000)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun updateNotification(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotifyTime < 10_000) return
        lastNotifyTime = now
        val live = TrackingState.live.value
        val text = String.format(
            Locale.US, "%s · %.0f km/h · %.0f m · %d csúszás",
            Fmt.typeLabel(live.type), live.speedKmh, live.altitude, live.runs
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, TrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, SnowTrackApp.CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("SnowTrack – mérés aktív")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .addAction(0, "Leállítás", stopIntent)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (locationActive) fused.removeLocationUpdates(locationCallback)
        sensorManager.unregisterListener(pressureListener)
        sensorManager.unregisterListener(impactDetector)
        releaseWakeLock()
        if (TrackingState.live.value.tracking) {
            TrackingState.live.update { it.copy(tracking = false, speedKmh = 0.0) }
        }
        scope.cancel()
        dbExecutor.shutdown()
    }

    companion object {
        const val ACTION_START = "com.snowtrack.app.START"
        const val ACTION_STOP = "com.snowtrack.app.STOP"
        private const val NOTIFICATION_ID = 4711
        private const val MAX_ACCURACY_M = 40f
        private const val MAX_TRAIL = 600

        fun start(context: Context) {
            val intent = Intent(context, TrackingService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_STOP))
        }
    }
}
