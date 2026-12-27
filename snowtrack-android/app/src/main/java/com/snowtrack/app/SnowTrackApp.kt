package com.snowtrack.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.snowtrack.app.camera.GitUpCameraController
import com.snowtrack.app.data.Prefs
import com.snowtrack.app.data.db.AppDatabase
import com.snowtrack.app.gpx.GpxManager
import com.snowtrack.app.model.LatLon
import com.snowtrack.app.net.ResortRepository
import com.snowtrack.app.net.ResortStore
import com.snowtrack.app.net.WeatherRepository
import com.snowtrack.app.social.FriendSyncFactory
import com.snowtrack.app.social.FriendSyncManager
import com.snowtrack.app.social.FriendSyncRepository
import com.snowtrack.app.tracking.TrackingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File

class SnowTrackApp : Application() {

    lateinit var prefs: Prefs
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var camera: GitUpCameraController
        private set
    lateinit var resorts: ResortRepository
        private set
    lateinit var weather: WeatherRepository
        private set
    lateinit var gpx: GpxManager
        private set
    lateinit var friendRepo: FriendSyncRepository
        private set
    lateinit var friendSync: FriendSyncManager
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Az első indításkor itt generálódik a helyi UUID (bejelentkezés nélkül).
        prefs = Prefs(this)
        db = AppDatabase.build(this)
        camera = GitUpCameraController(this)
        resorts = ResortRepository(db.resortCacheDao())
        weather = WeatherRepository(prefs)
        gpx = GpxManager(this, db)
        friendRepo = FriendSyncFactory.create(this) { demoCenter() }
        friendSync = FriendSyncManager(this)

        configureOsmdroid()
        createNotificationChannel()

        appScope.launch {
            val key = prefs.lastResortKey ?: return@launch
            resorts.loadFromCache(key)?.let { ResortStore.current.value = it }
        }
        friendSync.start()
    }

    private fun demoCenter(): LatLon {
        val live = TrackingState.live.value
        if (live.hasFix) return LatLon(live.lat, live.lon)
        TrackingState.previewLocation.value?.let { return it }
        ResortStore.current.value?.let { return LatLon(it.lat, it.lon) }
        return DEFAULT_CENTER
    }

    private fun configureOsmdroid() {
        val config = Configuration.getInstance()
        config.load(this, getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        config.userAgentValue = packageName
        val base = File(filesDir, "osmdroid").apply { mkdirs() }
        config.osmdroidBasePath = base
        config.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
        config.tileFileSystemCacheMaxBytes = 300L * 1024 * 1024
        config.tileFileSystemCacheTrimBytes = 250L * 1024 * 1024
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_TRACKING,
            "Aktív mérés",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "A háttérben futó pálya- és sebességmérés értesítése"
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_TRACKING = "tracking"

        /** Ždiar – Strachan környéke */
        val DEFAULT_CENTER = LatLon(49.2650, 20.2900)
    }
}
