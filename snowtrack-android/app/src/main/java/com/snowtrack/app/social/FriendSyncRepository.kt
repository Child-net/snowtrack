package com.snowtrack.app.social

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.database.FirebaseDatabase
import com.snowtrack.app.BuildConfig
import com.snowtrack.app.model.FriendSeed
import com.snowtrack.app.model.LatLon
import com.snowtrack.app.model.PeriodStats
import com.snowtrack.app.model.SharedSnapshot
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.cos
import kotlin.math.sin

/**
 * A barát-szinkron absztrakciója.
 *  - Ha létezik az app/google-services.json → [FirebaseFriendSyncRepository]
 *  - Ha nem → [DemoFriendSyncRepository] (2 szimulált baráttal), így hiba nélkül fordul és fut.
 */
interface FriendSyncRepository {
    val name: String
    val isDemo: Boolean

    /** Demó módban automatikusan felvett barátok. */
    val seedFriends: List<FriendSeed> get() = emptyList()

    suspend fun publish(snapshot: SharedSnapshot)

    suspend fun fetch(friendIds: List<String>): List<SharedSnapshot>
}

object FriendSyncFactory {
    fun create(context: Context, centerProvider: () -> LatLon): FriendSyncRepository {
        val firebaseReady = BuildConfig.FIREBASE_CONFIGURED && try {
            FirebaseApp.getApps(context).isNotEmpty()
        } catch (e: Throwable) {
            false
        }
        return if (firebaseReady) FirebaseFriendSyncRepository() else DemoFriendSyncRepository(centerProvider)
    }
}

/** Szimulált barátok: a felhasználó (vagy a kiválasztott terep) körül mozognak. */
class DemoFriendSyncRepository(private val centerProvider: () -> LatLon) : FriendSyncRepository {

    override val name: String = "Demó mód (szimulált barátok)"
    override val isDemo: Boolean = true

    override val seedFriends: List<FriendSeed> = listOf(
        FriendSeed(ANNA_ID, "Anna (demó)"),
        FriendSeed(BENCE_ID, "Bence (demó)")
    )

    override suspend fun publish(snapshot: SharedSnapshot) = Unit

    override suspend fun fetch(friendIds: List<String>): List<SharedSnapshot> {
        val now = System.currentTimeMillis()
        val center = centerProvider()
        val out = ArrayList<SharedSnapshot>()
        for (id in friendIds) {
            when (id) {
                ANNA_ID -> out.add(
                    simulate(
                        ANNA_ID, "Anna (demó)", now, center, radiusDeg = 0.0035, periodSec = 240.0, phase = 0.6,
                        baseSpeed = 34.0, battery = 71,
                        stats = PeriodStats(58.4, 21_300.0, 4_200.0, 14, 71.9, 186_000.0, 31_800.0, 129)
                    )
                )
                BENCE_ID -> out.add(
                    simulate(
                        BENCE_ID, "Bence (demó)", now, center, radiusDeg = 0.0055, periodSec = 330.0, phase = 2.4,
                        baseSpeed = 41.0, battery = 46,
                        stats = PeriodStats(74.2, 17_800.0, 3_600.0, 11, 88.6, 152_000.0, 27_400.0, 97)
                    )
                )
            }
        }
        return out
    }

    private fun simulate(
        id: String, nick: String, now: Long, center: LatLon,
        radiusDeg: Double, periodSec: Double, phase: Double,
        baseSpeed: Double, battery: Int, stats: PeriodStats
    ): SharedSnapshot {
        val angle = 2 * Math.PI * (now / 1000.0 / periodSec) + phase
        return SharedSnapshot(
            uuid = id,
            nickname = nick,
            sharing = true,
            lat = center.lat + radiusDeg * sin(angle),
            lon = center.lon + radiusDeg * 1.5 * cos(angle),
            altitude = 1650.0 + 80.0 * sin(angle),
            speedKmh = (baseSpeed + 12.0 * sin(angle * 3)).coerceAtLeast(0.0),
            battery = battery,
            timestamp = now,
            stats = stats
        )
    }

    companion object {
        const val ANNA_ID = "demo-anna-0001-snowtrack"
        const val BENCE_ID = "demo-bence-0002-snowtrack"
    }
}

/** Firebase Realtime Database: /users/{uuid} alatt tárolja a megosztott állapotot. */
class FirebaseFriendSyncRepository : FriendSyncRepository {

    override val name: String = "Firebase Realtime Database"
    override val isDemo: Boolean = false

    private val users by lazy { FirebaseDatabase.getInstance().getReference("users") }

    override suspend fun publish(snapshot: SharedSnapshot) {
        val stats = HashMap<String, Any?>()
        stats["dayMax"] = snapshot.stats.dayMaxKmh
        stats["dayDist"] = snapshot.stats.dayDistanceM
        stats["dayVert"] = snapshot.stats.dayVerticalM
        stats["dayRuns"] = snapshot.stats.dayRuns
        stats["seasonMax"] = snapshot.stats.seasonMaxKmh
        stats["seasonDist"] = snapshot.stats.seasonDistanceM
        stats["seasonVert"] = snapshot.stats.seasonVerticalM
        stats["seasonRuns"] = snapshot.stats.seasonRuns

        val map = HashMap<String, Any?>()
        map["nick"] = snapshot.nickname
        map["sharing"] = snapshot.sharing
        map["lat"] = snapshot.lat
        map["lon"] = snapshot.lon
        map["alt"] = snapshot.altitude
        map["speed"] = snapshot.speedKmh
        map["battery"] = snapshot.battery
        map["ts"] = snapshot.timestamp
        map["stats"] = stats
        withTimeoutOrNull(8_000) { users.child(snapshot.uuid).setValue(map).await() }
    }

    override suspend fun fetch(friendIds: List<String>): List<SharedSnapshot> {
        val out = ArrayList<SharedSnapshot>()
        for (id in friendIds) {
            val data = withTimeoutOrNull(8_000) { users.child(id).get().await() } ?: continue
            val m = data.value as? Map<*, *> ?: continue
            val st = m["stats"] as? Map<*, *>
            fun num(map: Map<*, *>?, key: String): Double = (map?.get(key) as? Number)?.toDouble() ?: 0.0
            val sharing = m["sharing"] as? Boolean ?: false
            out.add(
                SharedSnapshot(
                    uuid = id,
                    nickname = m["nick"] as? String ?: "",
                    sharing = sharing,
                    lat = if (sharing) (m["lat"] as? Number)?.toDouble() else null,
                    lon = if (sharing) (m["lon"] as? Number)?.toDouble() else null,
                    altitude = (m["alt"] as? Number)?.toDouble(),
                    speedKmh = num(m, "speed"),
                    battery = (m["battery"] as? Number)?.toInt() ?: -1,
                    timestamp = (m["ts"] as? Number)?.toLong() ?: 0L,
                    stats = PeriodStats(
                        dayMaxKmh = num(st, "dayMax"),
                        dayDistanceM = num(st, "dayDist"),
                        dayVerticalM = num(st, "dayVert"),
                        dayRuns = num(st, "dayRuns").toInt(),
                        seasonMaxKmh = num(st, "seasonMax"),
                        seasonDistanceM = num(st, "seasonDist"),
                        seasonVerticalM = num(st, "seasonVert"),
                        seasonRuns = num(st, "seasonRuns").toInt()
                    )
                )
            )
        }
        return out
    }
}
