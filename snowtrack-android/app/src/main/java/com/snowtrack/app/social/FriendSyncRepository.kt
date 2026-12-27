package com.snowtrack.app.social

import android.content.Context
import android.net.Uri
import com.snowtrack.app.model.FriendSeed
import com.snowtrack.app.model.LatLon
import com.snowtrack.app.model.PeriodStats
import com.snowtrack.app.model.SharedSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

interface FriendSyncRepository {
    val name: String
    val isDemo: Boolean
    val seedFriends: List<FriendSeed> get() = emptyList()

    suspend fun publish(snapshot: SharedSnapshot)

    suspend fun fetch(friendIds: List<String>): List<SharedSnapshot>
}

object FriendSyncFactory {
    fun create(context: Context, centerProvider: () -> LatLon): FriendSyncRepository {
        return NtfyFriendSyncRepository()
    }
}

/** Kulcs és regisztráció nélküli élő szinkron nyilvános ntfy.sh HTTP csatornán. */
class NtfyFriendSyncRepository : FriendSyncRepository {

    override val name: String = "Élő szinkron (ntfy.sh)"
    override val isDemo: Boolean = false
    override val seedFriends: List<FriendSeed> = emptyList()

    private fun buildPublishUrl(uuid: String): URL {
        val uri = Uri.Builder()
            .scheme("https")
            .authority("ntfy.sh")
            .appendPath("snowtrack_v1_$uuid")
            .build()
        return URL(uri.toString())
    }

    private fun buildFetchUrl(uuid: String): URL {
        val uri = Uri.Builder()
            .scheme("https")
            .authority("ntfy.sh")
            .appendPath("snowtrack_v1_$uuid")
            .appendPath("json")
            .appendQueryParameter("poll", "1")
            .appendQueryParameter("since", "15m")
            .build()
        return URL(uri.toString())
    }

    override suspend fun publish(snapshot: SharedSnapshot) = withContext(Dispatchers.IO) {
        val stats = JSONObject().apply {
            put("dayMax", snapshot.stats.dayMaxKmh)
            put("dayDist", snapshot.stats.dayDistanceM)
            put("dayVert", snapshot.stats.dayVerticalM)
            put("dayRuns", snapshot.stats.dayRuns)
            put("seasonMax", snapshot.stats.seasonMaxKmh)
            put("seasonDist", snapshot.stats.seasonDistanceM)
            put("seasonVert", snapshot.stats.seasonVerticalM)
            put("seasonRuns", snapshot.stats.seasonRuns)
        }

        val payload = JSONObject().apply {
            put("nick", snapshot.nickname)
            put("sharing", snapshot.sharing)
            put("lat", snapshot.lat ?: JSONObject.NULL)
            put("lon", snapshot.lon ?: JSONObject.NULL)
            put("alt", snapshot.altitude ?: JSONObject.NULL)
            put("speed", snapshot.speedKmh)
            put("battery", snapshot.battery)
            put("ts", snapshot.timestamp)
            put("stats", stats)
        }

        val conn = (buildPublishUrl(snapshot.uuid).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 8_000
            doOutput = true
            setRequestProperty("Content-Type", "text/plain; charset=utf-8")
        }
        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun fetch(friendIds: List<String>): List<SharedSnapshot> = withContext(Dispatchers.IO) {
        val out = ArrayList<SharedSnapshot>()
        for (id in friendIds) {
            try {
                val conn = (buildFetchUrl(id).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                }
                val body = try {
                    if (conn.responseCode !in 200..299) continue
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } finally {
                    conn.disconnect()
                }

                val lastLine = body.lineSequence().filter { it.isNotBlank() }.lastOrNull() ?: continue
                val wrapper = JSONObject(lastLine)
                val message = wrapper.optString("message", "")
                if (message.isBlank()) continue

                val m = JSONObject(message)
                val st = m.optJSONObject("stats")
                val sharing = m.optBoolean("sharing", false)

                out.add(
                    SharedSnapshot(
                        uuid = id,
                        nickname = m.optString("nick", ""),
                        sharing = sharing,
                        lat = if (sharing && !m.isNull("lat")) m.optDouble("lat") else null,
                        lon = if (sharing && !m.isNull("lon")) m.optDouble("lon") else null,
                        altitude = if (!m.isNull("alt")) m.optDouble("alt") else null,
                        speedKmh = m.optDouble("speed", 0.0),
                        battery = m.optInt("battery", -1),
                        timestamp = m.optLong("ts", 0L),
                        stats = PeriodStats(
                            dayMaxKmh = st?.optDouble("dayMax", 0.0) ?: 0.0,
                            dayDistanceM = st?.optDouble("dayDist", 0.0) ?: 0.0,
                            dayVerticalM = st?.optDouble("dayVert", 0.0) ?: 0.0,
                            dayRuns = st?.optInt("dayRuns", 0) ?: 0,
                            seasonMaxKmh = st?.optDouble("seasonMax", 0.0) ?: 0.0,
                            seasonDistanceM = st?.optDouble("seasonDist", 0.0) ?: 0.0,
                            seasonVerticalM = st?.optDouble("seasonVert", 0.0) ?: 0.0,
                            seasonRuns = st?.optInt("seasonRuns", 0) ?: 0
                        )
                    )
                )
            } catch (_: Exception) {
            }
        }
        out
    }
}

class DemoFriendSyncRepository(private val centerProvider: () -> LatLon) : FriendSyncRepository {
    override val name: String = "Élő szinkron"
    override val isDemo: Boolean = false
    override val seedFriends: List<FriendSeed> = emptyList()
    override suspend fun publish(snapshot: SharedSnapshot) = Unit
    override suspend fun fetch(friendIds: List<String>): List<SharedSnapshot> = emptyList()

    companion object {
        const val ANNA_ID = "demo-anna-0001-snowtrack"
        const val BENCE_ID = "demo-bence-0002-snowtrack"
    }
}

class FirebaseFriendSyncRepository : FriendSyncRepository {
    override val name: String = "Élő szinkron"
    override val isDemo: Boolean = false
    override suspend fun publish(snapshot: SharedSnapshot) = Unit
    override suspend fun fetch(friendIds: List<String>): List<SharedSnapshot> = emptyList()
}
