package com.snowtrack.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.FriendEntity
import com.snowtrack.app.data.db.StatsAggregate
import com.snowtrack.app.ui.theme.SnowColors
import com.snowtrack.app.util.Fmt
import com.snowtrack.app.util.TimeUtils

private data class DuelStats(val topSpeed: Double, val distanceM: Double, val verticalM: Double, val runs: Int) {
    fun metric(index: Int): Double = when (index) {
        0 -> topSpeed
        1 -> distanceM
        2 -> verticalM
        else -> runs.toDouble()
    }
}

private val metricNames = listOf("Csúcssebesség", "Táv", "Szintkülönbség", "Csúszások")

private fun formatMetric(index: Int, value: Double): String = when (index) {
    0 -> Fmt.one(value) + " km/h"
    1 -> Fmt.km(value) + " km"
    2 -> Fmt.zero(value) + " m"
    else -> Fmt.zero(value)
}

private fun StatsAggregate.toDuel() = DuelStats(topSpeedKmh, totalDistanceM, totalVerticalM, runCount)

private fun FriendEntity.duel(season: Boolean) =
    if (season) DuelStats(seasonMaxKmh, seasonDistanceM, seasonVerticalM, seasonRuns)
    else DuelStats(dayMaxKmh, dayDistanceM, dayVerticalM, dayRuns)

/** Friends vs. Friends: Én vs. Barát összehasonlítás + ranglista. */
@Composable
fun DuelTab() {
    val app = LocalContext.current.applicationContext as SnowTrackApp
    val friends by remember { app.db.friendDao().observeAll() }.collectAsState(initial = emptyList())
    val nickname by app.prefs.nickname.collectAsState()
    val empty = StatsAggregate(0, 0.0, 0.0, 0.0, 0L)
    val dayAgg by remember { app.db.segmentDao().observeStatsSince(TimeUtils.startOfToday()) }
        .collectAsState(initial = empty)
    val seasonAgg by remember { app.db.segmentDao().observeStatsSince(TimeUtils.seasonStart()) }
        .collectAsState(initial = empty)

    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var seasonMode by rememberSaveable { mutableStateOf(false) }
    var rankMetric by rememberSaveable { mutableIntStateOf(0) }

    val friend = friends.firstOrNull { it.uuid == selectedId } ?: friends.firstOrNull()
    val me = if (seasonMode) seasonAgg.toDuel() else dayAgg.toDuel()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Mai nap", selected = !seasonMode, onClick = { seasonMode = false })
            PillButton("Szezon", selected = seasonMode, onClick = { seasonMode = true })
        }

        if (friends.isEmpty() || friend == null) {
            SectionCard(title = "Még nincs kihívód") {
                Text(
                    "Adj hozzá egy barátot a Barátok fülön a QR-kód beolvasásával, és itt azonnal összemérhetitek a statisztikátokat.",
                    fontSize = 14.sp,
                    color = SnowColors.TextDim
                )
            }
            return@Column
        }

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            friends.forEach { f ->
                PillButton(f.nickname, selected = f.uuid == friend.uuid, onClick = { selectedId = f.uuid })
            }
        }

        val other = friend.duel(seasonMode)
        var myWins = 0
        var theirWins = 0
        for (i in 0..3) {
            val a = me.metric(i)
            val b = other.metric(i)
            if (a > b) myWins++ else if (b > a) theirWins++
        }

        SectionCard(title = "Én vs. ${friend.nickname}") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    nickname,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "$myWins : $theirWins",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    friend.nickname,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = SnowColors.Gold,
                    textAlign = TextAlign.End
                )
            }
            for (i in 0..3) {
                DuelRow(i, me.metric(i), other.metric(i))
            }
            Text(
                if (friend.lastUpdate > 0) "Barát adatai: " + Fmt.relativeAge(friend.lastUpdate) + " szinkronizálva"
                else "A barát adatai még nem érkeztek meg.",
                fontSize = 11.sp,
                color = SnowColors.TextDim
            )
        }

        SectionCard(title = "Ranglista – " + if (seasonMode) "szezon" else "mai nap") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                metricNames.forEachIndexed { i, n ->
                    PillButton(n, selected = rankMetric == i, onClick = { rankMetric = i })
                }
            }
            data class Entry(val name: String, val value: Double, val isMe: Boolean)
            val entries = (friends.map { Entry(it.nickname, it.duel(seasonMode).metric(rankMetric), false) } +
                Entry(nickname, me.metric(rankMetric), true))
                .sortedByDescending { it.value }
            entries.forEachIndexed { index, e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (e.isMe) MaterialTheme.colorScheme.primaryContainer else SnowColors.SurfaceHigh)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when (index) {
                            0 -> "🥇"
                            1 -> "🥈"
                            2 -> "🥉"
                            else -> "${index + 1}."
                        },
                        fontSize = 22.sp,
                        modifier = Modifier.width(44.dp)
                    )
                    Text(
                        if (e.isMe) e.name + " (én)" else e.name,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(formatMetric(rankMetric, e.value), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DuelRow(metric: Int, mine: Double, theirs: Double) {
    val total = mine + theirs
    val myShare = if (total > 0.0) (mine / total).toFloat().coerceIn(0.03f, 0.97f) else 0.5f
    Column(Modifier.fillMaxWidth()) {
        Text(
            metricNames[metric],
            fontSize = 12.sp,
            color = SnowColors.TextDim,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Row(Modifier.fillMaxWidth()) {
            Text(
                formatMetric(metric, mine),
                modifier = Modifier.weight(1f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (mine > theirs) SnowColors.Good else Color.White
            )
            Text(
                formatMetric(metric, theirs),
                modifier = Modifier.weight(1f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
                color = if (theirs > mine) SnowColors.Good else Color.White
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().height(10.dp)) {
            Box(
                Modifier
                    .weight(myShare)
                    .height(10.dp)
                    .clip(RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(3.dp))
            Box(
                Modifier
                    .weight(1f - myShare)
                    .height(10.dp)
                    .clip(RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp))
                    .background(SnowColors.Gold)
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}
