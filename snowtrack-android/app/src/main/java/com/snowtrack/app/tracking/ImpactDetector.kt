package com.snowtrack.app.tracking

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import kotlin.math.sqrt

/**
 * Gyorsulásmérőből ugrást (szabadesés ≥ 0,4 s) és erős becsapódást (> ~4 g) érzékel.
 * Csak csúszás közben van regisztrálva, hogy kíméljük az akkut.
 */
class ImpactDetector(
    private val onAirtime: (startTimeMs: Long, durationMs: Long) -> Unit,
    private val onImpact: (timeMs: Long, peakMs2: Double) -> Unit
) : SensorEventListener {

    private var freeFallStartMs = 0L
    private var lastImpactWall = 0L

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt((x * x + y * y + z * z).toDouble())
        val sensorMs = event.timestamp / 1_000_000L
        val wallNow = System.currentTimeMillis()

        if (magnitude < FREE_FALL_MS2) {
            if (freeFallStartMs == 0L) freeFallStartMs = sensorMs
        } else {
            if (freeFallStartMs != 0L) {
                val duration = sensorMs - freeFallStartMs
                freeFallStartMs = 0L
                if (duration in MIN_AIR_MS..MAX_AIR_MS) {
                    onAirtime(wallNow - duration, duration)
                }
            }
            if (magnitude > IMPACT_MS2 && wallNow - lastImpactWall > 3_000) {
                lastImpactWall = wallNow
                onImpact(wallNow, magnitude)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val FREE_FALL_MS2 = 3.0
        const val IMPACT_MS2 = 40.0
        const val MIN_AIR_MS = 400L
        const val MAX_AIR_MS = 3_000L
    }
}
