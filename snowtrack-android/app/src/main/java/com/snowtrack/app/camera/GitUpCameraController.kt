package com.snowtrack.app.camera

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CameraState(
    val connected: Boolean = false,
    val recording: Boolean = false,
    val busy: Boolean = false,
    /** Diszkrét, nem hibajellegű információ (pl. "Felvétel elindítva"). */
    val message: String? = null
)

/**
 * GitUp Git2P (Novatek NT96660) Wi-Fi vezérlés a 192.168.1.254 címen.
 *  - Felvétel START: cmd=2001&par=1, STOP: cmd=2001&par=0
 *  - Fotó: cmd=1001
 *  - Óraszinkron: cmd=3005 (dátum) + cmd=3006 (idő)
 * Ha a kamera nincs csatlakoztatva, nem dob hibát: csak a státusz marad "nincs kapcsolat".
 */
class GitUpCameraController(private val context: Context) {

    private val _state = MutableStateFlow(CameraState())
    val state: StateFlow<CameraState> = _state.asStateFlow()

    private val mutex = Mutex()

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    suspend fun refreshStatus() {
        if (mutex.isLocked) return
        val response = send(cmd = 3016)
        _state.update {
            if (response != null) it.copy(connected = true)
            else it.copy(connected = false, recording = false)
        }
    }

    suspend fun startRecording(silent: Boolean = false): Boolean {
        val ok = send(cmd = 2001, par = "1") != null
        publish(ok, silent, "Felvétel elindítva") { it.copy(recording = true) }
        return ok
    }

    suspend fun stopRecording(silent: Boolean = false): Boolean {
        val ok = send(cmd = 2001, par = "0") != null
        publish(ok, silent, "Felvétel leállítva") { it.copy(recording = false) }
        return ok
    }

    suspend fun takePhoto(): Boolean {
        val ok = send(cmd = 1001) != null
        publish(ok, false, "Fotó elkészült") { it }
        return ok
    }

    suspend fun syncClock(): Boolean {
        val now = Date()
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(now)
        val ok = send(cmd = 3005, str = date) != null && send(cmd = 3006, str = time) != null
        publish(ok, false, "Kamera órája szinkronizálva") { it }
        return ok
    }

    private fun publish(ok: Boolean, silent: Boolean, successText: String, transform: (CameraState) -> CameraState) {
        _state.update { current ->
            if (ok) {
                transform(current).copy(connected = true, message = if (silent) null else successText)
            } else {
                current.copy(
                    connected = false,
                    recording = false,
                    message = if (silent) null else "Nincs kapcsolat a kamerával (csatlakozz a GitUp Wi-Fi-hez)"
                )
            }
        }
    }

    private suspend fun send(cmd: Int, par: String? = null, str: String? = null): String? =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    val sb = StringBuilder("http://$HOST/?custom=1&cmd=$cmd")
                    if (par != null) sb.append("&par=").append(par)
                    if (str != null) sb.append("&str=").append(URLEncoder.encode(str, "UTF-8"))
                    val url = URL(sb.toString())
                    val conn = openConnection(url)
                    try {
                        conn.connectTimeout = 2_500
                        conn.readTimeout = 3_000
                        conn.requestMethod = "GET"
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.bufferedReader().use { it.readText() }
                        } else {
                            null
                        }
                    } finally {
                        conn.disconnect()
                    }
                } catch (e: Exception) {
                    null
                }
            }
        }

    /**
     * A kamera Wi-Fi-jének nincs internetje, ezért az Android alapból a mobiladatra
     * terelné a forgalmat. Ezért kifejezetten a Wi-Fi hálózaton nyitjuk meg a kapcsolatot.
     */
    private fun openConnection(url: URL): HttpURLConnection {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val wifi = wifiNetwork(cm)
        val conn = if (wifi != null) wifi.openConnection(url) else url.openConnection()
        return conn as HttpURLConnection
    }

    @Suppress("DEPRECATION")
    private fun wifiNetwork(cm: ConnectivityManager): Network? =
        cm.allNetworks.firstOrNull { network ->
            cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }

    private companion object {
        const val HOST = "192.168.1.254"
    }
}
