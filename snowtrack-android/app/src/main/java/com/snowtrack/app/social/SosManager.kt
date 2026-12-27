package com.snowtrack.app.social

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.snowtrack.app.tracking.TrackingState
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LocationHelper {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Friss pozíció (max. [timeoutMs] ideig vár), különben az utolsó ismert. */
    @SuppressLint("MissingPermission")
    suspend fun currentLocation(context: Context, timeoutMs: Long = 8_000): Location? {
        if (!hasPermission(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        return try {
            val cts = CancellationTokenSource()
            val fresh = withTimeoutOrNull(timeoutMs) {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            }
            if (fresh == null) cts.cancel()
            fresh ?: withTimeoutOrNull(2_000) { client.lastLocation.await() }
        } catch (e: Exception) {
            null
        }
    }
}

data class SosPayload(val text: String, val hasLocation: Boolean)

/** 1-gombos SOS: koordináta + magasság + akkuszint → vágólap + megosztás menü. */
object SosManager {

    suspend fun prepare(context: Context, nickname: String): SosPayload {
        val live = TrackingState.live.value
        val loc = LocationHelper.currentLocation(context)

        var lat: Double? = loc?.latitude
        var lon: Double? = loc?.longitude
        var alt: Double? = loc?.let {
            if (Build.VERSION.SDK_INT >= 34 && it.hasMslAltitude()) it.mslAltitudeMeters
            else if (it.hasAltitude()) it.altitude else null
        }
        // Mérés közben a barométerrel javított magasság pontosabb
        if (live.tracking && live.hasFix) {
            if (lat == null || lon == null) {
                lat = live.lat
                lon = live.lon
            }
            alt = live.altitude
        }
        if (lat == null || lon == null) {
            TrackingState.previewLocation.value?.let {
                lat = it.lat
                lon = it.lon
            }
        }

        val battery = FriendSyncManager.batteryLevel(context)
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val who = nickname.ifBlank { "SnowTrack felhasználó" }

        val sb = StringBuilder()
        sb.append("🆘 SEGÉLYKÉRÉS – SnowTrack\n")
        sb.append("Segítségre van szükségem a pályán!\n\n")
        sb.append("Név: ").append(who).append('\n')
        val la = lat
        val lo = lon
        if (la != null && lo != null) {
            val coords = String.format(Locale.US, "%.6f,%.6f", la, lo)
            sb.append("Koordináták: ").append(coords).append('\n')
            if (alt != null) sb.append("Magasság: ").append(String.format(Locale.US, "%.0f m (tszf.)", alt)).append('\n')
            sb.append("Akkumulátor: ").append(battery).append("%\n")
            sb.append("Időpont: ").append(time).append("\n\n")
            sb.append("📍 Térkép: https://maps.google.com/?q=").append(coords).append("\n\n")
        } else {
            sb.append("Koordináták: a GPS pozíció jelenleg nem elérhető\n")
            sb.append("Akkumulátor: ").append(battery).append("%\n")
            sb.append("Időpont: ").append(time).append("\n\n")
        }
        sb.append("Kérlek, azonnal értesítsd a hegyimentőket / hívd a 112-t!")
        return SosPayload(sb.toString(), la != null && lo != null)
    }

    fun copyAndShare(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("SnowTrack SOS", text))

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "SOS – segélykérés")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, "SOS küldése (SMS / Messenger / WhatsApp)")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
