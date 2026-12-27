package com.snowtrack.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.ResortCacheEntity
import com.snowtrack.app.model.ResortSearchResult
import com.snowtrack.app.model.WeatherData
import com.snowtrack.app.net.ResortStore
import com.snowtrack.app.social.LocationHelper
import com.snowtrack.app.tracking.TrackingState
import kotlinx.coroutines.launch

class ResortViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SnowTrackApp

    var query by mutableStateOf("Ždiar Strachan")
    var searching by mutableStateOf(false)
    var results by mutableStateOf<List<ResortSearchResult>>(emptyList())
    var loadingResort by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var weather by mutableStateOf<WeatherData?>(app.weather.cached())
    var weatherLoading by mutableStateOf(false)
    var weatherError by mutableStateOf<String?>(null)

    val cached = app.db.resortCacheDao().observeAll()

    private var weatherSource: Triple<Double, Double, String>? = null

    fun search() {
        val q = query.trim()
        if (q.length < 2 || searching) return
        viewModelScope.launch {
            searching = true
            message = null
            try {
                results = app.resorts.search(q)
                if (results.isEmpty()) message = "Nincs találat. Próbáld másképp (pl. „Jasná”, „Kasprowy Wierch”)."
            } catch (e: Exception) {
                results = emptyList()
                message = "A keresés nem sikerült (nincs internet?). A korábban mentett terepeket lent offline is megnyithatod."
            } finally {
                searching = false
            }
        }
    }

    fun select(result: ResortSearchResult, forceRefresh: Boolean = false) {
        if (loadingResort) return
        viewModelScope.launch {
            loadingResort = true
            message = null
            try {
                val data = app.resorts.load(result, forceRefresh)
                ResortStore.current.value = data
                app.prefs.lastResortKey = data.key
                results = emptyList()
                message = if (data.fromCache) {
                    "Offline cache-ből betöltve: ${data.pistes.size} pálya, ${data.lifts.size} felvonó."
                } else {
                    "Letöltve és elmentve offline használatra: ${data.pistes.size} pálya, ${data.lifts.size} felvonó."
                }
                loadWeather(data.lat, data.lon, data.name)
            } catch (e: Exception) {
                message = "A terep letöltése nem sikerült (nincs internet vagy az Overpass szerver terhelt)."
            } finally {
                loadingResort = false
            }
        }
    }

    fun selectCached(entity: ResortCacheEntity) {
        select(
            ResortSearchResult(entity.name, entity.lat, entity.lon, entity.south, entity.west, entity.north, entity.east)
        )
    }

    fun refreshCurrent() {
        val r = ResortStore.current.value ?: return
        select(ResortSearchResult(r.name, r.lat, r.lon, r.south, r.west, r.north, r.east), forceRefresh = true)
    }

    fun deleteCached(key: String) {
        viewModelScope.launch {
            app.resorts.deleteCache(key)
            if (ResortStore.current.value?.key == key) {
                ResortStore.current.value = null
                app.prefs.lastResortKey = null
            }
        }
    }

    fun loadWeather(lat: Double, lon: Double, label: String) {
        weatherSource = Triple(lat, lon, label)
        viewModelScope.launch {
            weatherLoading = true
            weatherError = null
            try {
                weather = app.weather.fetch(lat, lon, label)
            } catch (e: Exception) {
                weatherError = "Az időjárás most nem frissíthető (offline)."
            } finally {
                weatherLoading = false
            }
        }
    }

    fun refreshWeather() {
        val src = weatherSource
        val resort = ResortStore.current.value
        when {
            src != null -> loadWeather(src.first, src.second, src.third)
            resort != null -> loadWeather(resort.lat, resort.lon, resort.name)
            else -> loadLocalWeather()
        }
    }

    fun loadLocalWeather() {
        viewModelScope.launch {
            val live = TrackingState.live.value
            val preview = TrackingState.previewLocation.value
            var lat: Double? = null
            var lon: Double? = null
            if (live.tracking && live.hasFix) {
                lat = live.lat
                lon = live.lon
            } else if (preview != null) {
                lat = preview.lat
                lon = preview.lon
            } else {
                val loc = LocationHelper.currentLocation(app, 6_000)
                lat = loc?.latitude
                lon = loc?.longitude
            }
            if (lat == null || lon == null) {
                weatherError = "Nincs GPS pozíció – válassz inkább síterepet a kereséssel."
            } else {
                loadWeather(lat, lon, "Jelenlegi helyzetem")
            }
        }
    }
}
