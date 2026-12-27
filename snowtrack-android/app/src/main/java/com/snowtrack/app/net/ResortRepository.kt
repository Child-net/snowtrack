package com.snowtrack.app.net

import com.snowtrack.app.data.db.ResortCacheDao
import com.snowtrack.app.data.db.ResortCacheEntity
import com.snowtrack.app.model.LatLon
import com.snowtrack.app.model.Lift
import com.snowtrack.app.model.Piste
import com.snowtrack.app.model.ResortData
import com.snowtrack.app.model.ResortSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** A kiválasztott síterep – a Terep fül tölti, a Térkép fül rajzolja ki. */
object ResortStore {
    val current = MutableStateFlow<ResortData?>(null)
}

/**
 * Nominatim (keresés) + Overpass (pályák, felvonók) lekérdezés, helyi (Room) offline cache-sel.
 */
class ResortRepository(private val dao: ResortCacheDao) {

    suspend fun search(query: String): List<ResortSearchResult> = withContext(Dispatchers.IO) {
        val url = "https://nominatim.openstreetmap.org/search?q=${Http.enc(query)}" +
            "&format=jsonv2&limit=8&accept-language=hu"
        val arr = JSONArray(Http.get(url, 15_000))
        val out = ArrayList<ResortSearchResult>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val lat = o.optString("lat").toDoubleOrNull() ?: continue
            val lon = o.optString("lon").toDoubleOrNull() ?: continue
            val bb = o.optJSONArray("boundingbox")
            val south = bb?.optString(0)?.toDoubleOrNull() ?: lat
            val north = bb?.optString(1)?.toDoubleOrNull() ?: lat
            val west = bb?.optString(2)?.toDoubleOrNull() ?: lon
            val east = bb?.optString(3)?.toDoubleOrNull() ?: lon
            val name = o.optString("display_name").split(",").map { it.trim() }.take(3).joinToString(", ")
            out.add(ResortSearchResult(name.ifBlank { "Névtelen hely" }, lat, lon, south, west, north, east))
        }
        out
    }

    /**
     * Betölti a terepet: friss cache esetén abból, különben hálózatról.
     * Hálózati hiba esetén a régi cache-t adja vissza, ha van.
     */
    suspend fun load(result: ResortSearchResult, forceRefresh: Boolean): ResortData =
        withContext(Dispatchers.IO) {
            val key = keyFor(result.lat, result.lon)
            val cached = dao.get(key)
            val fresh = cached != null && System.currentTimeMillis() - cached.updatedAt < CACHE_TTL_MS
            if (cached != null && fresh && !forceRefresh) {
                return@withContext parse(cached.key, cached.name, cached.lat, cached.lon, cached.south, cached.west,
                    cached.north, cached.east, cached.payload, cached.updatedAt, true)
            }

            // A síterep pályái gyakran a Nominatim határoló doboz fölé nyúlnak: kibővítjük.
            val halfLat = ((result.north - result.south) / 2).coerceIn(0.035, 0.12)
            val halfLon = ((result.east - result.west) / 2).coerceIn(0.05, 0.17)
            val south = result.lat - halfLat
            val north = result.lat + halfLat
            val west = result.lon - halfLon
            val east = result.lon + halfLon

            try {
                val payload = fetchOverpass(south, west, north, east)
                val now = System.currentTimeMillis()
                dao.upsert(
                    ResortCacheEntity(key, result.name, result.lat, result.lon, south, west, north, east, payload, now)
                )
                parse(key, result.name, result.lat, result.lon, south, west, north, east, payload, now, false)
            } catch (e: Exception) {
                if (cached != null) {
                    parse(cached.key, cached.name, cached.lat, cached.lon, cached.south, cached.west,
                        cached.north, cached.east, cached.payload, cached.updatedAt, true)
                } else {
                    throw e
                }
            }
        }

    suspend fun loadFromCache(key: String): ResortData? = withContext(Dispatchers.IO) {
        val c = dao.get(key) ?: return@withContext null
        parse(c.key, c.name, c.lat, c.lon, c.south, c.west, c.north, c.east, c.payload, c.updatedAt, true)
    }

    suspend fun deleteCache(key: String) = withContext(Dispatchers.IO) { dao.delete(key) }

    private fun fetchOverpass(south: Double, west: Double, north: Double, east: Double): String {
        val bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", south, west, north, east)
        val query = "[out:json][timeout:60];(" +
            "way[\"piste:type\"=\"downhill\"]($bbox);" +
            "way[\"aerialway\"~\"^(chair_lift|gondola|cable_car|drag_lift|t-bar|j-bar|platter|magic_carpet|rope_tow|mixed_lift|canopy)\"]($bbox);" +
            ");out geom tags;"
        var lastError: Exception? = null
        for (endpoint in OVERPASS_ENDPOINTS) {
            try {
                return Http.postForm(endpoint, mapOf("data" to query))
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Overpass nem elérhető")
    }

    private fun parse(
        key: String, name: String, lat: Double, lon: Double,
        south: Double, west: Double, north: Double, east: Double,
        payload: String, updatedAt: Long, fromCache: Boolean
    ): ResortData {
        val pistes = ArrayList<Piste>()
        val lifts = ArrayList<Lift>()
        val elements = JSONObject(payload).optJSONArray("elements") ?: JSONArray()
        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tags = el.optJSONObject("tags") ?: continue
            val geom = el.optJSONArray("geometry") ?: continue
            val pts = ArrayList<LatLon>(geom.length())
            for (j in 0 until geom.length()) {
                val g = geom.optJSONObject(j) ?: continue
                pts.add(LatLon(g.optDouble("lat"), g.optDouble("lon")))
            }
            if (pts.size < 2) continue
            val label = tags.optString("name").ifBlank { tags.optString("piste:name") }
            val aerialway = tags.optString("aerialway")
            if (tags.optString("piste:type") == "downhill") {
                val diff = tags.optString("piste:difficulty").ifBlank { null }
                pistes.add(Piste(label, diff, pts))
            } else if (aerialway.isNotEmpty()) {
                lifts.add(Lift(label, aerialway, pts))
            }
        }
        return ResortData(key, name, lat, lon, south, west, north, east, pistes, lifts, updatedAt, fromCache)
    }

    companion object {
        private const val CACHE_TTL_MS = 14L * 24 * 60 * 60 * 1000
        private val OVERPASS_ENDPOINTS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter"
        )

        fun keyFor(lat: Double, lon: Double): String = String.format(Locale.US, "%.3f,%.3f", lat, lon)
    }
}
