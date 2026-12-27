package com.snowtrack.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.HighlightEntity
import com.snowtrack.app.data.db.SegmentEntity
import com.snowtrack.app.data.db.SessionEntity
import com.snowtrack.app.ui.theme.SnowColors
import com.snowtrack.app.util.Fmt
import com.snowtrack.app.util.TimeUtils
import java.io.File

@Composable
fun StatsScreen(vm: StatsViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Text(
            "Statisztika",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp)
        )
        InnerTabs(listOf("Nap", "Szezon", "Videó + GPX"), tab, { tab = it })
        when (tab) {
            0 -> DayTab(vm)
            1 -> SeasonTab(vm)
            else -> VideoTab(vm)
        }
    }
}

/** Hideg idő / Akkukímélő mód kapcsoló. */
@Composable
fun BatteryModeCard() {
    val app = LocalContext.current.applicationContext as SnowTrackApp
    val saver by app.prefs.batterySaver.collectAsState()
    SectionCard {
        SwitchRow(
            title = "Hideg idő / Akkukímélő mód",
            subtitle = "GPS 3 mp-enként, barát-szinkron 30 mp-enként, ritkább szenzorfrissítés – hidegben tovább bírja az akksi",
            checked = saver,
            onChange = { app.prefs.setBatterySaver(it) }
        )
    }
}

@Composable
private fun DayTab(vm: StatsViewModel) {
    val context = LocalContext.current
    val sessions by vm.sessions.collectAsState()
    val selected by vm.effectiveId.collectAsState()
    val segments by vm.segments.collectAsState()
    val highlights by vm.highlights.collectAsState()
    val stats by vm.sessionStats.collectAsState()
    val points by vm.points.collectAsState()
    val message by vm.message.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importGpx(uri)
    }

    val session = sessions.firstOrNull { it.id == selected }

    val speedChart = remember(points) {
        points.downsample(400).map { ChartPoint(it.timestamp, it.speedKmh.toFloat(), it.type) }
    }
    val altChart = remember(points) {
        points.downsample(400).map { ChartPoint(it.timestamp, it.altitude.toFloat(), it.type) }
    }

    LaunchedEffect(message) {
        if (message != null) {
            kotlinx.coroutines.delay(5_000)
            vm.clearMessage()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { BatteryModeCard() }

        message?.let { m ->
            item { Text(m, fontSize = 14.sp, color = SnowColors.Good) }
        }

        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sessions.forEach { s ->
                    PillButton(Fmt.dateTime(s.startTime), selected = s.id == selected, onClick = { vm.select(s.id) })
                }
            }
        }

        if (session == null) {
            item {
                SectionCard(title = "Még nincs rögzített mérés") {
                    Text(
                        "Indítsd el a mérést a Térkép fülön, vagy importálj egy GPX fájlt.",
                        fontSize = 14.sp,
                        color = SnowColors.TextDim
                    )
                    BigButton(
                        text = "GPX importálása",
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.FileUpload
                    )
                }
            }
        } else {
            item { SessionSummary(session, stats.runCount, stats.totalDistanceM, stats.totalVerticalM, stats.topSpeedKmh, points) }

            item {
                SectionCard(title = "Sebességprofil (km/h)") {
                    ProfileChart(speedChart)
                    ChartLegend()
                }
            }
            item {
                SectionCard(title = "Magasságprofil (m)") {
                    ProfileChart(altChart)
                    if (altChart.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("min " + Fmt.zero(altChart.minOf { it.v }.toDouble()) + " m", fontSize = 12.sp, color = SnowColors.TextDim)
                            Text("max " + Fmt.zero(altChart.maxOf { it.v }.toDouble()) + " m", fontSize = 12.sp, color = SnowColors.TextDim)
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton(
                        text = "GPX export",
                        onClick = { vm.exportGpx(session.id) { shareGpx(context, it) } },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.FileDownload,
                        height = 60.dp,
                        fontSize = 15
                    )
                    BigButton(
                        text = "GPX import",
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.FileUpload,
                        container = Color(0xFF2A2A2A),
                        content = Color.White,
                        height = 60.dp,
                        fontSize = 15
                    )
                    BigButton(
                        text = "",
                        onClick = { confirmDelete = true },
                        modifier = Modifier.width(64.dp),
                        icon = Icons.Filled.Delete,
                        container = Color(0xFF3A1016),
                        content = SnowColors.Sos,
                        height = 60.dp
                    )
                }
            }

            item { HighlightsCard(session, highlights, context) }

            item {
                Text("Csúszásonkénti bontás", style = MaterialTheme.typography.titleMedium)
            }
            if (segments.isEmpty()) {
                item {
                    Text(
                        "Még nincs lezárt szegmens ebben a mérésben.",
                        fontSize = 14.sp,
                        color = SnowColors.TextDim
                    )
                }
            }
            val runIndex = HashMap<Long, Int>()
            var counter = 0
            segments.forEach { if (it.type == "RUN") runIndex[it.id] = ++counter }
            items(segments, key = { it.id }) { seg -> SegmentRow(seg, runIndex[seg.id]) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }

    if (confirmDelete && session != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Mérés törlése") },
            text = { Text("Biztosan törlöd ezt a mérést (${Fmt.dateLong(session.startTime)}) a pontokkal és highlightokkal együtt?") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteSession(session.id)
                    confirmDelete = false
                }) { Text("Törlés", color = SnowColors.Sos, fontSize = 16.sp) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Mégse", fontSize = 16.sp) } }
        )
    }
}

@Composable
private fun SessionSummary(
    session: SessionEntity,
    runs: Int,
    distanceM: Double,
    dropM: Double,
    topSpeed: Double,
    points: List<com.snowtrack.app.data.db.TrackPointEntity>
) {
    val end = session.endTime ?: points.lastOrNull()?.timestamp ?: session.startTime
    val maxAlt = points.maxOfOrNull { it.altitude }
    SectionCard(title = session.title) {
        Text(
            Fmt.dateLong(session.startTime) + " – " + Fmt.clockShort(end) +
                (if (session.endTime == null) " (folyamatban)" else "") +
                (if (session.source == "GPX") " · GPX import" else ""),
            fontSize = 12.sp,
            color = SnowColors.TextDim
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Csúszások", runs.toString(), Modifier.weight(1f), accent = SnowColors.Run)
            StatTile("Táv", Fmt.km(distanceM), Modifier.weight(1f), unit = "km")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Süllyedés", Fmt.zero(dropM), Modifier.weight(1f), unit = "m")
            StatTile("Csúcssebesség", Fmt.one(topSpeed), Modifier.weight(1f), unit = "km/h", accent = SnowColors.Gold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Időtartam", Fmt.duration(end - session.startTime), Modifier.weight(1f))
            StatTile("Legmagasabb pont", if (maxAlt != null) Fmt.zero(maxAlt) else "–", Modifier.weight(1f), unit = "m")
        }
    }
}

@Composable
private fun ChartLegend() {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LegendItem(SnowColors.Run, "csúszás")
        LegendItem(SnowColors.Lift, "felvonó")
        LegendItem(SnowColors.Idle, "pihenő")
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(16.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, color = SnowColors.TextDim)
    }
}

@Composable
private fun SegmentRow(seg: SegmentEntity, runNumber: Int?) {
    val color = typeColor(seg.type)
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(16.dp))
            .background(SnowColors.Surface)
    ) {
        Box(
            Modifier
                .width(6.dp)
                .fillMaxHeight()
                .background(color)
        )
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (runNumber != null) "Csúszás #$runNumber" else Fmt.typeLabel(seg.type),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = color,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    Fmt.clock(seg.startTime) + " · " + Fmt.duration(seg.endTime - seg.startTime),
                    fontSize = 12.sp,
                    color = SnowColors.TextDim
                )
            }
            if (seg.type == "RUN") {
                Text(
                    "Táv ${Fmt.km(seg.distanceM)} km · süllyedés ${Fmt.zero(seg.verticalDropM)} m · " +
                        "meredekség ${Fmt.one(seg.avgSlopeDeg)}°",
                    fontSize = 13.sp
                )
                Text(
                    "Max ${Fmt.one(seg.maxSpeedKmh)} km/h · átlag ${Fmt.one(seg.avgSpeedKmh)} km/h",
                    fontSize = 13.sp,
                    color = Color(0xFFCCCCCC)
                )
            } else if (seg.type == "LIFT") {
                Text(
                    "Emelkedés ${Fmt.zero(seg.verticalGainM)} m · táv ${Fmt.km(seg.distanceM)} km",
                    fontSize = 13.sp
                )
            } else {
                Text("Pihenő / várakozás", fontSize = 13.sp, color = SnowColors.TextDim)
            }
        }
    }
}

private fun highlightEmoji(type: String) = when (type) {
    "MAX_SPEED" -> "⚡"
    "JUMP" -> "🚀"
    "FALL" -> "💥"
    else -> "⭐"
}

@Composable
private fun HighlightsCard(session: SessionEntity, highlights: List<HighlightEntity>, context: Context) {
    SectionCard(title = "Highlight időbélyegek (videóvágáshoz)") {
        if (highlights.isEmpty()) {
            Text(
                "Még nincs highlight. A csúcssebességet, nagyobb ugrásokat és eséseket automatikusan rögzítjük.",
                fontSize = 13.sp,
                color = SnowColors.TextDim
            )
        } else {
            highlights.forEach { h ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SnowColors.SurfaceHigh)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(highlightEmoji(h.type), fontSize = 24.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.label, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Mérés kezdetétől: " + Fmt.duration(h.timestamp - session.startTime) +
                                " · óra: " + Fmt.clock(h.timestamp),
                            fontSize = 12.sp,
                            color = SnowColors.TextDim
                        )
                    }
                }
            }
            BigButton(
                text = "Highlight lista megosztása",
                onClick = {
                    val text = buildString {
                        append("SnowTrack highlightok – ").append(Fmt.dateLong(session.startTime)).append('\n')
                        highlights.forEach {
                            append(Fmt.duration(it.timestamp - session.startTime))
                                .append("  (").append(Fmt.clock(it.timestamp)).append(")  ")
                                .append(it.label).append('\n')
                        }
                    }
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(
                        Intent.createChooser(send, "Highlightok megosztása").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Share,
                container = Color(0xFF2A2A2A),
                content = Color.White,
                height = 56.dp,
                fontSize = 15
            )
        }
    }
}

private fun shareGpx(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/gpx+xml"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("GPX", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "GPX megosztása").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun SeasonTab(vm: StatsViewModel) {
    val season by vm.seasonStats.collectAsState()
    val lifts by vm.seasonLifts.collectAsState()
    val days by vm.seasonDays.collectAsState()
    val sessions by vm.sessions.collectAsState()
    val aggregates by vm.sessionAggregates.collectAsState()
    val seasonStart = remember { TimeUtils.seasonStart() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { BatteryModeCard() }
        item {
            SectionCard(title = "Szezon összesítő (${Fmt.dateLong(seasonStart).substringBefore(' ')} óta)") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Sínapok", days.toString(), Modifier.weight(1f), accent = SnowColors.Run)
                    StatTile("Csúszások", season.runCount.toString(), Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Összes táv", Fmt.km(season.totalDistanceM), Modifier.weight(1f), unit = "km")
                    StatTile("Süllyedés", Fmt.zero(season.totalVerticalM), Modifier.weight(1f), unit = "m")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Csúcssebesség", Fmt.one(season.topSpeedKmh), Modifier.weight(1f), unit = "km/h", accent = SnowColors.Gold)
                    StatTile("Felvonózás", lifts.toString(), Modifier.weight(1f), accent = SnowColors.Lift)
                }
                StatTile("Csúszással töltött idő", Fmt.duration(season.runTimeMs), Modifier.fillMaxWidth())
            }
        }
        item { Text("Sínapok", style = MaterialTheme.typography.titleMedium) }
        val byId = aggregates.associateBy { it.sessionId }
        val listed = sessions.filter { it.startTime >= seasonStart }
        if (listed.isEmpty()) {
            item { Text("Ebben a szezonban még nincs mérés.", fontSize = 14.sp, color = SnowColors.TextDim) }
        }
        items(listed, key = { it.id }) { s ->
            val a = byId[s.id]
            SectionCard {
                Text(Fmt.dateLong(s.startTime), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (a == null) "Nincs lezárt csúszás"
                    else "${a.runCount} csúszás · ${Fmt.km(a.totalDistanceM)} km · ${Fmt.zero(a.totalVerticalM)} m · max ${Fmt.one(a.topSpeedKmh)} km/h",
                    fontSize = 13.sp,
                    color = SnowColors.TextDim
                )
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}
