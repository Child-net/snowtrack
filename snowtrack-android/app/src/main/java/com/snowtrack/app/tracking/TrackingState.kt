package com.snowtrack.app.tracking

import com.snowtrack.app.model.LatLon
import kotlinx.coroutines.flow.MutableStateFlow

data class LiveState(
    val tracking: Boolean = false,
    val sessionId: Long = 0,
    val startTime: Long = 0,
    val hasFix: Boolean = false,
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val altitude: Double = 0.0,
    val speedKmh: Double = 0.0,
    val type: String = SegmentType.IDLE,
    val runs: Int = 0,
    val runDistanceM: Double = 0.0,
    val runDropM: Double = 0.0,
    val topSpeedKmh: Double = 0.0,
    val accuracy: Float = 0f,
    val lastHighlight: String? = null,
    val hasBarometer: Boolean = false
)

/** A szolgáltatás és a felület közötti, folyamaton belüli közös állapot. */
object TrackingState {
    val live = MutableStateFlow(LiveState())
    val trail = MutableStateFlow<List<LatLon>>(emptyList())

    /** Mérés nélküli, könnyű pozíció a térképhez / SOS-hez. */
    val previewLocation = MutableStateFlow<LatLon?>(null)
}
