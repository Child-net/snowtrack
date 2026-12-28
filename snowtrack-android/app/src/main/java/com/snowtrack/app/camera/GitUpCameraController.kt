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
    val pipMode: Int = 0,
    val message: String? = null
)

/**
 * GitUp Git2P & GitUp G3 Duo (Novatek NT96660) Wi-Fi vezérlés a 192.168.1.254 címen.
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
        publish(ok, silent, "GitUp felvétel elindítva") { it.copy(recording = true) }
        return ok
    }

    suspend fun stopRecording(silent: Boolean = false): Boolean {
        val ok = send(cmd = 2001, par = "0") != null
        publish(ok, silent, "GitUp felvétel leállítva") { it.copy(recording = false) }
        return ok
    }

    suspend fun takePhoto(): Boolean {
        val ok = send(cmd = 1001) != null
        publish(ok, false, "Fotó elkészült") { it }
        return ok
    }

    /** GitUp G3 Duo második kamera (PIP) átváltása. */
    suspend fun switchPipMode(): Boolean {
        val nextMode = (_state.value.pipMode + 1) % 3
        val ok = send(cmd = 3028, par = nextMode.toString()) != null
        val label = when (nextMode) {
            1 -> "G3 Duo: Hátsó/Második kamera"
            2 -> "G3 Duo: Kép a képben (PIP)"
            else -> "G3 Duo: Első főkamera"
        }
        publish(ok, false, label) { it.copy(pipMode = nextMode) }
        return ok
    }

    suspend fun syncClock(): Boolean {
        val now = Date()
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(now)
        val ok = send(cmd = 3005, str = date) != null && send(cmd = 3006, str = time) != null
        publish(ok, false, "GitUp órája szinkronizálva") { it }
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
                    message = if (silent) null else "Nincs kapcsolat a GitUp kamerával (csatlakozz a Wi-Fi-hez)"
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
