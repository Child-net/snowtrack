package com.snowtrack.app.model

data class LatLon(val lat: Double, val lon: Double)

data class PeriodStats(
    val dayMaxKmh: Double = 0.0,
    val dayDistanceM: Double = 0.0,
    val dayVerticalM: Double = 0.0,
    val dayRuns: Int = 0,
    val seasonMaxKmh: Double = 0.0,
    val seasonDistanceM: Double = 0.0,
    val seasonVerticalM: Double = 0.0,
    val seasonRuns: Int = 0
)

/** Egy felhasználó megosztott állapota (saját feltöltés / barát letöltés). */
data class SharedSnapshot(
    val uuid: String,
    val nickname: String,
    val sharing: Boolean,
    val lat: Double?,
    val lon: Double?,
    val altitude: Double?,
    val speedKmh: Double,
    val battery: Int,
    val timestamp: Long,
    val stats: PeriodStats
)

data class FriendSeed(val uuid: String, val nickname: String)

data class Piste(val name: String, val difficulty: String?, val points: List<LatLon>)

data class Lift(val name: String, val type: String, val points: List<LatLon>)

data class ResortSearchResult(
    val name: String,
    val lat: Double,
    val lon: Double,
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double
)

data class ResortData(
    val key: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
    val pistes: List<Piste>,
    val lifts: List<Lift>,
    val updatedAt: Long,
    val fromCache: Boolean
)

data class HourlyWeather(
    val timeLabel: String,
    val snowfallCm: Double,
    val temperatureC: Double
)

data class WeatherData(
    val label: String,
    val temperatureC: Double,
    val windKmh: Double,
    val gustKmh: Double,
    val weatherCode: Int,
    val snowDepthCm: Double,
    val snowfall24hCm: Double,
    val elevationM: Double,
    val hourly: List<HourlyWeather>,
    val fetchedAt: Long,
    val fromCache: Boolean
)
