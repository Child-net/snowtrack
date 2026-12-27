package com.snowtrack.app.tracking

import com.snowtrack.app.data.db.HighlightEntity
import com.snowtrack.app.data.db.SegmentEntity
import com.snowtrack.app.data.db.TrackPointEntity
import com.snowtrack.app.util.GeoUtils
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max

object SegmentType {
    const val RUN = "RUN"
    const val LIFT = "LIFT"
    const val IDLE = "IDLE"
}

object HighlightType {
    const val MAX_SPEED = "MAX_SPEED"
    const val JUMP = "JUMP"
    const val FALL = "FALL"
}

data class Sample(
    val time: Long,
    val lat: Double,
    val lon: Double,
    /** Barométerrel kiegészített (fúzionált) tengerszint feletti magasság, méter */
    val altitude: Double,
    val speedMs: Double
)

/**
 * Tiszta Kotlin logika (Android-függőség nélkül): a GPS/barométer mintákból
 * szétválogatja a csúszást (RUN), felvonózást (LIFT) és pihenőt (IDLE),
 * szegmenseket zár le, és highlight időbélyegeket állít elő.
 * A szolgáltatás és a GPX-import is ezt használja.
 */
class TrackingEngine(
    private val sessionId: Long,
    private val listener: Listener
) {

    interface Listener {
        fun onPoint(point: TrackPointEntity)
        fun onSegment(segment: SegmentEntity)
        fun onTypeChanged(oldType: String, newType: String, time: Long)
        fun onHighlight(highlight: HighlightEntity)
    }

    data class Totals(
        val runs: Int,
        val distanceM: Double,
        val dropM: Double,
        val topSpeedKmh: Double
    )

    private class Acc(val type: String, val startTime: Long) {
        var endTime = startTime
        var distance = 0.0
        var drop = 0.0
        var gain = 0.0
        var maxSpeed = 0.0
        var peakTime = startTime
        var peakLat = 0.0
        var peakLon = 0.0
        var speedSum = 0.0
        var count = 0
        var lastLat = Double.NaN
        var lastLon = Double.NaN
        var refAlt = Double.NaN

        fun add(s: Sample, alt: Double, speedKmh: Double) {
            if (!lastLat.isNaN() && s.speedMs >= MIN_MOVING_MS) {
                distance += GeoUtils.haversineM(lastLat, lastLon, s.lat, s.lon)
            }
            lastLat = s.lat
            lastLon = s.lon
            if (refAlt.isNaN()) {
                refAlt = alt
            } else if (alt <= refAlt - ALT_HYSTERESIS) {
                drop += refAlt - alt
                refAlt = alt
            } else if (alt >= refAlt + ALT_HYSTERESIS) {
                gain += alt - refAlt
                refAlt = alt
            }
            if (speedKmh > maxSpeed) {
                maxSpeed = speedKmh
                peakTime = s.time
                peakLat = s.lat
                peakLon = s.lon
            }
            speedSum += speedKmh
            count++
            endTime = s.time
        }

        fun copy(): Acc {
            val c = Acc(type, startTime)
            c.endTime = endTime
            c.distance = distance
            c.drop = drop
            c.gain = gain
            c.maxSpeed = maxSpeed
            c.peakTime = peakTime
            c.peakLat = peakLat
            c.peakLon = peakLon
            c.speedSum = speedSum
            c.count = count
            c.lastLat = lastLat
            c.lastLon = lastLon
            c.refAlt = refAlt
            return c
        }
    }

    private class PendingSample(val sample: Sample, val alt: Double, val speedKmh: Double)
    private class Impact(val time: Long, val peak: Double)

    var currentType: String = SegmentType.IDLE
        private set

    var lastVerticalSpeed: Double = 0.0
        private set

    private var acc: Acc? = null
    private var smoothAlt: Double? = null
    private val altWindow = ArrayDeque<Pair<Long, Double>>()

    private var candidate: String? = null
    private var candidateSince = 0L
    private var snapshot: Acc? = null
    private val pending = ArrayList<PendingSample>()

    private var closedRuns = 0
    private var closedRunDistance = 0.0
    private var closedRunDrop = 0.0
    private var closedTopSpeed = 0.0
    private var recordSpeed = 0.0

    private var lastSample: Sample? = null
    private var pendingImpact: Impact? = null
    private var lastJumpTime = 0L
    private var lastFallTime = 0L

    fun totals(): Totals {
        val a = acc
        val inRun = a != null && a.type == SegmentType.RUN
        return Totals(
            runs = closedRuns + if (inRun) 1 else 0,
            distanceM = closedRunDistance + if (inRun) a!!.distance else 0.0,
            dropM = closedRunDrop + if (inRun) a!!.drop else 0.0,
            topSpeedKmh = max(closedTopSpeed, if (inRun) a!!.maxSpeed else 0.0)
        )
    }

    fun process(s: Sample) {
        val alt = smoothAltitude(s.altitude)
        altWindow.addLast(s.time to alt)
        while (altWindow.size > 1 && s.time - altWindow.first().first > VS_WINDOW_MS) {
            altWindow.removeFirst()
        }
        val head = altWindow.first()
        val dtSec = (s.time - head.first) / 1000.0
        val vs = if (dtSec >= 3.0) (alt - head.second) / dtSec else 0.0
        lastVerticalSpeed = vs

        val speedMs = if (s.speedMs.isNaN() || s.speedMs < 0) 0.0 else s.speedMs
        val speedKmh = speedMs * 3.6

        val current = acc ?: Acc(SegmentType.IDLE, s.time).also { acc = it }
        val target = classify(speedMs, vs)

        if (target == currentType) {
            candidate = null
            snapshot = null
            pending.clear()
            current.add(s, alt, speedKmh)
        } else {
            if (candidate != target) {
                candidate = target
                candidateSince = s.time
                snapshot = current.copy()
                pending.clear()
            }
            pending.add(PendingSample(s, alt, speedKmh))
            current.add(s, alt, speedKmh)
            if (s.time - candidateSince >= holdMs(target)) {
                commitSwitch(target)
            }
        }

        checkFall(s, speedMs)
        lastSample = s

        listener.onPoint(
            TrackPointEntity(
                sessionId = sessionId,
                timestamp = s.time,
                lat = s.lat,
                lon = s.lon,
                altitude = alt,
                speedKmh = speedKmh,
                type = currentType
            )
        )
    }

    /** A mérés végén: az aktuális szegmens lezárása. */
    fun finish(endTime: Long) {
        val a = acc ?: return
        a.endTime = max(a.endTime, endTime)
        closeSegment(a)
        acc = null
        candidate = null
        snapshot = null
        pending.clear()
    }

    /** Gyorsulásmérő alapú ugrás (szabadesés ideje) – csak csúszás közben számít. */
    fun onAirtime(time: Long, airtimeMs: Long) {
        if (currentType != SegmentType.RUN) return
        if (time - lastJumpTime < 4000) return
        lastJumpTime = time
        val ls = lastSample
        listener.onHighlight(
            HighlightEntity(
                sessionId = sessionId,
                timestamp = time,
                type = HighlightType.JUMP,
                value = airtimeMs / 1000.0,
                label = String.format(Locale.US, "Ugrás – %.2f s levegőben", airtimeMs / 1000.0),
                lat = ls?.lat ?: 0.0,
                lon = ls?.lon ?: 0.0
            )
        )
    }

    /** Erős becsapódás: ha utána hamar megáll, esésként rögzítjük. */
    fun onImpact(time: Long, peakMs2: Double) {
        if (currentType != SegmentType.RUN) return
        val ls = lastSample ?: return
        if (ls.speedMs < 3.0) return
        pendingImpact = Impact(time, peakMs2)
    }

    private fun checkFall(s: Sample, speedMs: Double) {
        val imp = pendingImpact ?: return
        val dt = s.time - imp.time
        if (dt > 7000) {
            pendingImpact = null
        } else if (dt >= 1000 && speedMs < 1.5 && s.time - lastFallTime > 15_000) {
            lastFallTime = s.time
            pendingImpact = null
            listener.onHighlight(
                HighlightEntity(
                    sessionId = sessionId,
                    timestamp = imp.time,
                    type = HighlightType.FALL,
                    value = imp.peak / 9.81,
                    label = String.format(Locale.US, "Esés – %.1f g ütközés", imp.peak / 9.81),
                    lat = s.lat,
                    lon = s.lon
                )
            )
        }
    }

    private fun smoothAltitude(raw: Double): Double {
        val prev = smoothAlt
        val next = if (prev == null) raw else prev + ALT_ALPHA * (raw - prev)
        smoothAlt = next
        return next
    }

    private fun classify(speedMs: Double, verticalSpeed: Double): String {
        if (speedMs < MIN_MOVING_MS) return SegmentType.IDLE
        if (verticalSpeed <= -0.5 && speedMs >= 2.0) return SegmentType.RUN
        if (verticalSpeed >= 0.25 && speedMs <= 12.0) return SegmentType.LIFT
        if (currentType == SegmentType.RUN && speedMs >= 2.5) return SegmentType.RUN
        return SegmentType.IDLE
    }

    private fun holdMs(type: String): Long = when (type) {
        SegmentType.RUN -> 4_000L
        SegmentType.LIFT -> 8_000L
        else -> 10_000L
    }

    private fun commitSwitch(newType: String) {
        val old = snapshot ?: acc ?: return
        old.endTime = candidateSince
        val oldType = currentType
        closeSegment(old)

        val fresh = Acc(newType, candidateSince)
        for (p in pending) fresh.add(p.sample, p.alt, p.speedKmh)
        acc = fresh
        currentType = newType
        candidate = null
        snapshot = null
        pending.clear()
        listener.onTypeChanged(oldType, newType, fresh.startTime)
    }

    private fun closeSegment(a: Acc) {
        val duration = a.endTime - a.startTime
        val keep = when (a.type) {
            SegmentType.RUN -> duration >= 10_000 && a.distance >= 30.0
            else -> duration >= 30_000
        }
        if (!keep) return

        val avgSlope = if (a.distance > 5.0) Math.toDegrees(atan2(a.drop, a.distance)) else 0.0
        val avgSpeed = if (a.count > 0) a.speedSum / a.count else 0.0

        listener.onSegment(
            SegmentEntity(
                sessionId = sessionId,
                type = a.type,
                startTime = a.startTime,
                endTime = a.endTime,
                distanceM = a.distance,
                verticalDropM = a.drop,
                verticalGainM = a.gain,
                maxSpeedKmh = a.maxSpeed,
                avgSpeedKmh = avgSpeed,
                avgSlopeDeg = abs(avgSlope)
            )
        )

        if (a.type == SegmentType.RUN) {
            closedRuns++
            closedRunDistance += a.distance
            closedRunDrop += a.drop
            if (a.maxSpeed > closedTopSpeed) closedTopSpeed = a.maxSpeed
            if (a.maxSpeed >= 20.0 && a.maxSpeed > recordSpeed + 0.5) {
                recordSpeed = a.maxSpeed
                listener.onHighlight(
                    HighlightEntity(
                        sessionId = sessionId,
                        timestamp = a.peakTime,
                        type = HighlightType.MAX_SPEED,
                        value = a.maxSpeed,
                        label = String.format(Locale.US, "Csúcssebesség – %.1f km/h", a.maxSpeed),
                        lat = a.peakLat,
                        lon = a.peakLon
                    )
                )
            }
        }
    }

    private companion object {
        const val MIN_MOVING_MS = 1.0
        const val VS_WINDOW_MS = 9_000L
        const val ALT_ALPHA = 0.3
        const val ALT_HYSTERESIS = 1.5
    }
}
