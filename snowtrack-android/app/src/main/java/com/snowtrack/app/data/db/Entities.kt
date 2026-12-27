package com.snowtrack.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val endTime: Long? = null,
    val title: String,
    /** LIVE vagy GPX (importált) */
    val source: String = "LIVE"
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId", "timestamp"])]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestamp: Long,
    val lat: Double,
    val lon: Double,
    val altitude: Double,
    val speedKmh: Double,
    /** RUN / LIFT / IDLE */
    val type: String
)

@Entity(
    tableName = "segments",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("startTime")]
)
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val type: String,
    val startTime: Long,
    val endTime: Long,
    val distanceM: Double,
    val verticalDropM: Double,
    val verticalGainM: Double,
    val maxSpeedKmh: Double,
    val avgSpeedKmh: Double,
    val avgSlopeDeg: Double
)

@Entity(
    tableName = "highlights",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestamp: Long,
    /** MAX_SPEED / JUMP / FALL */
    val type: String,
    val value: Double,
    val label: String,
    val lat: Double,
    val lon: Double
)

@Entity(tableName = "friends")
data class FriendEntity(
    @PrimaryKey val uuid: String,
    val nickname: String,
    val addedAt: Long,
    val isDemo: Boolean = false,
    val sharing: Boolean = false,
    val lat: Double? = null,
    val lon: Double? = null,
    val altitude: Double? = null,
    val speedKmh: Double = 0.0,
    val battery: Int = -1,
    val lastUpdate: Long = 0,
    val dayMaxKmh: Double = 0.0,
    val dayDistanceM: Double = 0.0,
    val dayVerticalM: Double = 0.0,
    val dayRuns: Int = 0,
    val seasonMaxKmh: Double = 0.0,
    val seasonDistanceM: Double = 0.0,
    val seasonVerticalM: Double = 0.0,
    val seasonRuns: Int = 0
)

@Entity(tableName = "resort_cache")
data class ResortCacheEntity(
    @PrimaryKey val key: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
    /** Nyers Overpass JSON válasz */
    val payload: String,
    val updatedAt: Long
)
