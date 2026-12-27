package com.snowtrack.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class StatsAggregate(
    val runCount: Int,
    val totalDistanceM: Double,
    val totalVerticalM: Double,
    val topSpeedKmh: Double,
    val runTimeMs: Long
)

data class SessionAggregate(
    val sessionId: Long,
    val runCount: Int,
    val totalDistanceM: Double,
    val totalVerticalM: Double,
    val topSpeedKmh: Double
)

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Update
    suspend fun update(session: SessionEntity)

    @Query("SELECT * FROM sessions ORDER BY startTime DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: Long): SessionEntity?

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM sessions WHERE startTime >= :from")
    fun observeCountSince(from: Long): Flow<Int>
}

@Dao
interface TrackPointDao {
    @Insert
    suspend fun insert(point: TrackPointEntity)

    @Insert
    suspend fun insertAll(points: List<TrackPointEntity>)

    @Query("SELECT * FROM track_points WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getForSession(sessionId: Long): List<TrackPointEntity>

    @Query("SELECT COUNT(*) FROM track_points WHERE sessionId = :sessionId")
    suspend fun count(sessionId: Long): Int
}

@Dao
interface SegmentDao {
    @Insert
    suspend fun insert(segment: SegmentEntity)

    @Insert
    suspend fun insertAll(segments: List<SegmentEntity>)

    @Query("SELECT * FROM segments WHERE sessionId = :sessionId ORDER BY startTime ASC")
    fun observeForSession(sessionId: Long): Flow<List<SegmentEntity>>

    @Query("SELECT * FROM segments WHERE sessionId = :sessionId ORDER BY startTime ASC")
    suspend fun getForSession(sessionId: Long): List<SegmentEntity>

    @Query(
        "SELECT COUNT(*) AS runCount, " +
            "COALESCE(SUM(distanceM), 0.0) AS totalDistanceM, " +
            "COALESCE(SUM(verticalDropM), 0.0) AS totalVerticalM, " +
            "COALESCE(MAX(maxSpeedKmh), 0.0) AS topSpeedKmh, " +
            "COALESCE(SUM(endTime - startTime), 0) AS runTimeMs " +
            "FROM segments WHERE type = 'RUN' AND startTime >= :from"
    )
    fun observeStatsSince(from: Long): Flow<StatsAggregate>

    @Query(
        "SELECT COUNT(*) AS runCount, " +
            "COALESCE(SUM(distanceM), 0.0) AS totalDistanceM, " +
            "COALESCE(SUM(verticalDropM), 0.0) AS totalVerticalM, " +
            "COALESCE(MAX(maxSpeedKmh), 0.0) AS topSpeedKmh, " +
            "COALESCE(SUM(endTime - startTime), 0) AS runTimeMs " +
            "FROM segments WHERE type = 'RUN' AND startTime >= :from"
    )
    suspend fun statsSince(from: Long): StatsAggregate

    @Query(
        "SELECT COUNT(*) AS runCount, " +
            "COALESCE(SUM(distanceM), 0.0) AS totalDistanceM, " +
            "COALESCE(SUM(verticalDropM), 0.0) AS totalVerticalM, " +
            "COALESCE(MAX(maxSpeedKmh), 0.0) AS topSpeedKmh, " +
            "COALESCE(SUM(endTime - startTime), 0) AS runTimeMs " +
            "FROM segments WHERE type = 'RUN' AND sessionId = :sessionId"
    )
    fun observeStatsForSession(sessionId: Long): Flow<StatsAggregate>

    @Query("SELECT COUNT(*) FROM segments WHERE type = 'LIFT' AND startTime >= :from")
    fun observeLiftCountSince(from: Long): Flow<Int>

    @Query(
        "SELECT sessionId AS sessionId, COUNT(*) AS runCount, " +
            "COALESCE(SUM(distanceM), 0.0) AS totalDistanceM, " +
            "COALESCE(SUM(verticalDropM), 0.0) AS totalVerticalM, " +
            "COALESCE(MAX(maxSpeedKmh), 0.0) AS topSpeedKmh " +
            "FROM segments WHERE type = 'RUN' GROUP BY sessionId"
    )
    fun observeSessionAggregates(): Flow<List<SessionAggregate>>
}

@Dao
interface HighlightDao {
    @Insert
    suspend fun insert(highlight: HighlightEntity)

    @Insert
    suspend fun insertAll(highlights: List<HighlightEntity>)

    @Query("SELECT * FROM highlights WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeForSession(sessionId: Long): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getForSession(sessionId: Long): List<HighlightEntity>
}

@Dao
interface FriendDao {
    @Query("SELECT * FROM friends ORDER BY nickname COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<FriendEntity>>

    @Query("SELECT * FROM friends")
    suspend fun getAll(): List<FriendEntity>

    @Query("SELECT * FROM friends WHERE uuid = :uuid")
    suspend fun getById(uuid: String): FriendEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(friend: FriendEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(friend: FriendEntity)

    @Update
    suspend fun update(friend: FriendEntity)

    @Query("DELETE FROM friends WHERE uuid = :uuid")
    suspend fun delete(uuid: String)

    @Query("DELETE FROM friends WHERE isDemo = 1")
    suspend fun deleteDemo()
}

@Dao
interface ResortCacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ResortCacheEntity)

    @Query("SELECT * FROM resort_cache WHERE `key` = :key")
    suspend fun get(key: String): ResortCacheEntity?

    @Query("SELECT * FROM resort_cache ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ResortCacheEntity>>

    @Query("DELETE FROM resort_cache WHERE `key` = :key")
    suspend fun delete(key: String)
}
