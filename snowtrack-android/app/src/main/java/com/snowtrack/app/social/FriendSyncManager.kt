package com.snowtrack.app.social

import android.content.Context
import android.os.BatteryManager
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.FriendEntity
import com.snowtrack.app.model.PeriodStats
import com.snowtrack.app.model.SharedSnapshot
import com.snowtrack.app.tracking.TrackingState
import com.snowtrack.app.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SyncStatus(
    val repoName: String,
    val isDemo: Boolean,
    val lastSync: Long = 0L,
    val syncing: Boolean = false,
    val error: Boolean = false
)

/**
 * 15 másodpercenként (akkukímélő módban 30 mp-enként) feltölti a saját állapotot
 * és letölti a barátokét a Room adatbázisba.
 */
class FriendSyncManager(private val app: SnowTrackApp) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _status = MutableStateFlow(SyncStatus(app.friendRepo.name, app.friendRepo.isDemo))
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    fun start() {
        scope.launch {
            while (isActive) {
                if (app.prefs.nickname.value.isNotBlank()) syncOnce()
                delay(if (app.prefs.batterySaver.value) 30_000L else 15_000L)
            }
        }
    }

    fun syncNow() {
        scope.launch { syncOnce() }
    }

    private suspend fun syncOnce() = mutex.withLock {
        _status.update { it.copy(syncing = true) }
        try {
            val repo = app.friendRepo
            val dao = app.db.friendDao()
            val now = System.currentTimeMillis()

            if (repo.isDemo) {
                repo.seedFriends.forEach {
                    dao.insertIgnore(FriendEntity(uuid = it.uuid, nickname = it.nickname, addedAt = now, isDemo = true))
                }
            } else {
                dao.deleteDemo()
            }

            repo.publish(buildOwnSnapshot(now))

            val friends = dao.getAll()
            val snapshots = repo.fetch(friends.map { it.uuid }).associateBy { it.uuid }
            for (f in friends) {
                val s = snapshots[f.uuid] ?: continue
                dao.update(
                    f.copy(
                        nickname = s.nickname.ifBlank { f.nickname },
                        sharing = s.sharing,
                        lat = s.lat,
                        lon = s.lon,
                        altitude = s.altitude,
                        speedKmh = s.speedKmh,
                        battery = s.battery,
                        lastUpdate = s.timestamp,
                        dayMaxKmh = s.stats.dayMaxKmh,
                        dayDistanceM = s.stats.dayDistanceM,
                        dayVerticalM = s.stats.dayVerticalM,
                        dayRuns = s.stats.dayRuns,
                        seasonMaxKmh = s.stats.seasonMaxKmh,
                        seasonDistanceM = s.stats.seasonDistanceM,
                        seasonVerticalM = s.stats.seasonVerticalM,
                        seasonRuns = s.stats.seasonRuns
                    )
                )
            }
            _status.update { it.copy(lastSync = now, syncing = false, error = false) }
        } catch (e: Exception) {
            _status.update { it.copy(syncing = false, error = true) }
        }
    }

    private suspend fun buildOwnSnapshot(now: Long): SharedSnapshot {
        val live = TrackingState.live.value
        val preview = TrackingState.previewLocation.value
        val sharing = app.prefs.shareLive.value

        var lat: Double? = null
        var lon: Double? = null
        var alt: Double? = null
        if (sharing) {
            if (live.hasFix) {
                lat = live.lat
                lon = live.lon
                alt = live.altitude
            } else if (preview != null) {
                lat = preview.lat
                lon = preview.lon
            }
        }

        val dao = app.db.segmentDao()
        val day = dao.statsSince(TimeUtils.startOfToday(now))
        val season = dao.statsSince(TimeUtils.seasonStart(now))
        return SharedSnapshot(
            uuid = app.prefs.uuid,
            nickname = app.prefs.nickname.value,
            sharing = sharing,
            lat = lat,
            lon = lon,
            altitude = alt,
            speedKmh = if (live.tracking) live.speedKmh else 0.0,
            battery = batteryLevel(app),
            timestamp = now,
            stats = PeriodStats(
                dayMaxKmh = day.topSpeedKmh,
                dayDistanceM = day.totalDistanceM,
                dayVerticalM = day.totalVerticalM,
                dayRuns = day.runCount,
                seasonMaxKmh = season.topSpeedKmh,
                seasonDistanceM = season.totalDistanceM,
                seasonVerticalM = season.totalVerticalM,
                seasonRuns = season.runCount
            )
        )
    }

    companion object {
        fun batteryLevel(context: Context): Int {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }
    }
}
