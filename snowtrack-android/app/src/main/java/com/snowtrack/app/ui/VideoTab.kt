package com.snowtrack.app.ui

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.HighlightEntity
import com.snowtrack.app.data.db.TrackPointEntity
import com.snowtrack.app.ui.theme.SnowColors
import com.snowtrack.app.util.Fmt
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private data class Telemetry(val speedKmh: Double, val altitude: Double, val type: String)

private fun telemetryAt(points: List<TrackPointEntity>, t: Long): Telemetry? {
    if (points.isEmpty()) return null
    if (t < points.first().timestamp - 3_000 || t > points.last().timestamp + 3_000) return null
    var lo = 0
    var hi = points.size - 1
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (points[mid].timestamp < t) lo = mid + 1 else hi = mid
    }
    val b = points[lo]
    val a = if (lo > 0) points[lo - 1] else b
    val span = b.timestamp - a.timestamp
    val f = if (span <= 0 || span > 15_000) 1.0 else ((t - a.timestamp).toDouble() / span).coerceIn(0.0, 1.0)
    return Telemetry(
        speedKmh = a.speedKmh + (b.speedKmh - a.speedKmh) * f,
        altitude = a.altitude + (b.altitude - a.altitude) * f,
        type = if (f < 0.5) a.type else b.type
    )
}

/** A videó létrehozási ideje (UTC-ként értelmezve) a metaadatokból. */
private fun readVideoCreationTime(context: Context, uri: Uri): Long? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val date = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
        if (date == null) {
            null
        } else {
            val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            fmt.parse(date.take(15))?.time
        }
    } catch (e: Exception) {
        null
    } finally {
        try {
            retriever.release()
        } catch (e2: Exception) {
            // nincs teendő
        }
    }
}

private fun formatOffset(ms: Long): String {
    val sign = if (ms >= 0) "+" else "−"
    val abs = kotlin.math.abs(ms)
    val hours = abs / 3_600_000
    val rest = (abs % 3_600_000) / 1000.0
    return sign + (if (hours > 0) "${hours} ó " else "") + String.format(Locale.US, "%.1f mp", rest)
}

/**
 * Videó + GPX telemetria: a galériából betöltött MP4-et a rögzített pontokkal
 * az időbélyeg alapján párosítja, és élő sebességet / magasságot ír a videóra.
 */
@Composable
fun VideoTab(vm: StatsViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as SnowTrackApp
    val sessions by vm.sessions.collectAsState()
    val effectiveId by vm.effectiveId.collectAsState()

    var sessionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val activeId = sessionId ?: effectiveId
    val session = sessions.firstOrNull { it.id == activeId }

    var points by remember { mutableStateOf<List<TrackPointEntity>>(emptyList()) }
    var highlights by remember { mutableStateOf<List<HighlightEntity>>(emptyList()) }
    var firstRunStart by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(activeId) {
        val id = activeId
        if (id == null) {
            points = emptyList()
            highlights = emptyList()
            firstRunStart = null
        } else {
            points = app.db.trackPointDao().getForSession(id)
            highlights = app.db.highlightDao().getForSession(id)
            firstRunStart = app.db.segmentDao().getForSession(id).firstOrNull { it.type == "RUN" }?.startTime
        }
    }

    var videoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var videoCreated by rememberSaveable { mutableStateOf<Long?>(null) }
    var offsetMs by rememberSaveable { mutableLongStateOf(0L) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    val videoRef = remember { arrayOfNulls<VideoView>(1) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            videoUri = uri
            videoCreated = readVideoCreationTime(context, uri)
            positionMs = 0
            durationMs = 0
            playing = false
            offsetMs = 0
        }
    }

    // A videó 0. másodpercének óra-ideje (metaadat + eltolás); ha nincs metaadat, a mérés kezdete
    val videoStartWall = (videoCreated ?: session?.startTime ?: 0L) + offsetMs
    val telemetry = remember(points, videoStartWall, positionMs) { telemetryAt(points, videoStartWall + positionMs) }

    LaunchedEffect(videoUri) {
        while (true) {
            val vv = videoRef[0]
            if (vv != null && videoUri != null) {
                try {
                    positionMs = vv.currentPosition
                    playing = vv.isPlaying
                } catch (e: Exception) {
                    // a VideoView még nem kész
                }
            }
            delay(100)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionCard(title = "1. GPX mérés kiválasztása") {
            if (sessions.isEmpty()) {
                Text(
                    "Nincs mérés. Rögzíts egyet, vagy importálj GPX fájlt a Nap fülön.",
                    fontSize = 14.sp,
                    color = SnowColors.TextDim
                )
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sessions.forEach { s ->
                        PillButton(Fmt.dateTime(s.startTime), selected = s.id == activeId, onClick = { sessionId = s.id })
                    }
                }
            }
        }

        SectionCard(title = "2. Videó betöltése galériából") {
            BigButton(
                text = if (videoUri == null) "MP4 videó kiválasztása" else "Másik videó választása",
                onClick = { picker.launch("video/*") },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.VideoLibrary
            )
            if (videoUri != null) {
                Text(
                    if (videoCreated != null) "Videó készítési ideje (metaadat): " + Fmt.dateLong(videoCreated!!)
                    else "A videó nem tartalmaz készítési időt – a mérés kezdetéhez illesztve.",
                    fontSize = 12.sp,
                    color = if (videoCreated != null) SnowColors.TextDim else SnowColors.Lift
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black)
        ) {
            val uri = videoUri
            if (uri == null) {
                Text(
                    "Itt jelenik meg a videó a GPX telemetriával",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    color = SnowColors.TextDim,
                    textAlign = TextAlign.Center
                )
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val frame = FrameLayout(ctx)
                        val vv = VideoView(ctx)
                        vv.setOnPreparedListener { mp ->
                            durationMs = mp.duration
                            vv.seekTo(1)
                        }
                        vv.setOnCompletionListener { playing = false }
                        frame.addView(
                            vv,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER
                            )
                        )
                        videoRef[0] = vv
                        frame
                    },
                    update = { _ ->
                        val vv = videoRef[0]
                        if (vv != null && vv.tag != uri) {
                            vv.tag = uri
                            vv.setVideoURI(uri)
                        }
                    },
                    onRelease = {
                        videoRef[0]?.stopPlayback()
                        videoRef[0] = null
                    }
                )
                TelemetryOverlay(telemetry, Modifier.align(Alignment.BottomStart).padding(10.dp))
            }
        }

        if (videoUri != null) {
            SectionCard(title = "Lejátszás") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(
                        text = if (playing) "Szünet" else "Lejátszás",
                        onClick = {
                            val vv = videoRef[0]
                            if (vv != null) {
                                if (vv.isPlaying) {
                                    vv.pause()
                                    playing = false
                                } else {
                                    vv.start()
                                    playing = true
                                }
                            }
                        },
                        icon = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        Fmt.duration(positionMs.toLong()) + " / " + Fmt.duration(durationMs.toLong()),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = positionMs.toFloat().coerceAtMost(durationMs.coerceAtLeast(1).toFloat()),
                    onValueChange = {
                        positionMs = it.toInt()
                        videoRef[0]?.seekTo(it.toInt())
                    },
                    valueRange = 0f..durationMs.coerceAtLeast(1).toFloat()
                )
            }

            SectionCard(title = "3. Időszinkron finomhangolása") {
                Text(
                    "Alkalmazott eltolás: " + formatOffset(offsetMs),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme3Primary
                )
                Text(
                    "Ha a kamera órája eltér (pl. helyi idő UTC-ként mentve), told el a videót a GPX-hez képest. " +
                        "Tipp: használd előtte a kamera Óraszinkron gombját.",
                    fontSize = 12.sp,
                    color = SnowColors.TextDim
                )
                OffsetRow(listOf("−1 ó" to -3_600_000L, "+1 ó" to 3_600_000L), offsetMs) { offsetMs = it }
                OffsetRow(listOf("−10 mp" to -10_000L, "−1 mp" to -1_000L, "+1 mp" to 1_000L, "+10 mp" to 10_000L), offsetMs) {
                    offsetMs = it
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val base = videoCreated ?: session?.startTime ?: 0L
                    BigButton(
                        text = "Videó eleje = mérés kezdete",
                        onClick = { session?.let { offsetMs = it.startTime - base } },
                        modifier = Modifier.weight(1f),
                        container = Color(0xFF2A2A2A),
                        content = Color.White,
                        height = 56.dp,
                        fontSize = 13,
                        enabled = session != null
                    )
                    BigButton(
                        text = "Videó eleje = első csúszás",
                        onClick = { firstRunStart?.let { offsetMs = it - base } },
                        modifier = Modifier.weight(1f),
                        container = Color(0xFF2A2A2A),
                        content = Color.White,
                        height = 56.dp,
                        fontSize = 13,
                        enabled = firstRunStart != null
                    )
                }
                BigButton(
                    text = "Eltolás nullázása",
                    onClick = { offsetMs = 0 },
                    modifier = Modifier.fillMaxWidth(),
                    container = Color(0xFF1A1A1A),
                    content = Color.White,
                    height = 48.dp,
                    fontSize = 14
                )
            }

            if (highlights.isNotEmpty()) {
                SectionCard(title = "Ugrás a highlightokra") {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        highlights.forEach { h ->
                            PillButton(
                                Fmt.clock(h.timestamp) + " · " + h.label,
                                selected = false,
                                onClick = {
                                    val target = (h.timestamp - videoStartWall - 3_000L).coerceAtLeast(0L).toInt()
                                    positionMs = target
                                    videoRef[0]?.seekTo(target)
                                }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private val MaterialTheme3Primary = Color(0xFF4FC3F7)

@Composable
private fun OffsetRow(options: List<Pair<String, Long>>, offset: Long, onChange: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, delta) ->
            BigButton(
                text = label,
                onClick = { onChange(offset + delta) },
                modifier = Modifier.weight(1f),
                container = Color(0xFF222222),
                content = Color.White,
                height = 56.dp,
                fontSize = 15
            )
        }
    }
}

@Composable
private fun TelemetryOverlay(t: Telemetry?, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xAA000000))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        if (t == null) {
            Text("Nincs GPX adat ennél az időpontnál", fontSize = 12.sp, color = SnowColors.TextDim)
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    Fmt.zero(t.speedKmh),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Black,
                    color = typeColor(t.type)
                )
                Text(" km/h", fontSize = 14.sp, color = Color.White, modifier = Modifier.padding(bottom = 7.dp))
                Spacer(Modifier.width(16.dp))
                Text(
                    Fmt.zero(t.altitude),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(" m", fontSize = 13.sp, color = Color.White, modifier = Modifier.padding(bottom = 4.dp))
            }
            Text(Fmt.typeLabel(t.type).uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = typeColor(t.type))
        }
    }
}
