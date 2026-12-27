package com.snowtrack.app.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_M = 6_371_000.0

    fun haversineM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_M * c
    }
}

object TimeUtils {
    fun startOfToday(now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** A szezon szeptember 1-jén kezdődik. */
    fun seasonStart(now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        val year = if (c.get(Calendar.MONTH) >= Calendar.SEPTEMBER) c.get(Calendar.YEAR) else c.get(Calendar.YEAR) - 1
        c.set(year, Calendar.SEPTEMBER, 1, 0, 0, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }
}

object Fmt {
    fun duration(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun clock(ms: Long): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))

    fun clockShort(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

    fun dateTime(ms: Long): String = SimpleDateFormat("MM.dd. HH:mm", Locale.getDefault()).format(Date(ms))

    fun dateLong(ms: Long): String = SimpleDateFormat("yyyy.MM.dd. HH:mm", Locale.getDefault()).format(Date(ms))

    fun km(meters: Double): String = String.format(Locale.US, "%.1f", meters / 1000.0)

    fun one(v: Double): String = String.format(Locale.US, "%.1f", v)

    fun zero(v: Double): String = String.format(Locale.US, "%.0f", v)

    fun typeLabel(type: String): String = when (type) {
        "RUN" -> "Csúszás"
        "LIFT" -> "Felvonó"
        else -> "Pihenő"
    }

    fun relativeAge(ms: Long, now: Long = System.currentTimeMillis()): String {
        if (ms <= 0L) return "még nem látható"
        val diff = ((now - ms) / 1000).coerceAtLeast(0)
        return when {
            diff < 60 -> "most"
            diff < 3600 -> "${diff / 60} perce"
            diff < 86400 -> "${diff / 3600} órája"
            else -> "${diff / 86400} napja"
        }
    }
}
