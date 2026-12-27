package com.snowtrack.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.snowtrack.app.model.ResortData
import com.snowtrack.app.model.WeatherData
import com.snowtrack.app.net.ResortStore
import com.snowtrack.app.net.WeatherRepository
import com.snowtrack.app.ui.theme.SnowColors
import com.snowtrack.app.util.Fmt
import com.snowtrack.app.util.GeoUtils

@Composable
fun PillButton(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else SnowColors.SurfaceHigh,
        contentColor = if (selected) Color.Black else Color(0xFFE0E0E0)
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
fun ResortScreen(onOpenMap: () -> Unit, vm: ResortViewModel = viewModel()) {
    val resort by ResortStore.current.collectAsState()
    val cached by vm.cached.collectAsState(initial = emptyList())

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Terepkereső & Hójelentés", style = MaterialTheme.typography.titleLarge)
        }

        item {
            SectionCard(title = "Síterep keresése") {
                OutlinedTextField(
                    value = vm.query,
                    onValueChange = { vm.query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Terep neve (OpenStreetMap)") },
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.search() })
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Ždiar Strachan", "Jasná Nízke Tatry", "Kasprowy Wierch", "Kitzbühel").forEach { s ->
                        PillButton(s, selected = false, onClick = { vm.query = s })
                    }
                }
                BigButton(
                    text = if (vm.searching) "Keresés…" else "Keresés",
                    onClick = { vm.search() },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Search,
                    enabled = !vm.searching && !vm.loadingResort
                )
                if (vm.searching || vm.loadingResort) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (vm.loadingResort) "Pályák és felvonók letöltése (Overpass)…" else "Keresés (Nominatim)…",
                            fontSize = 14.sp,
                            color = SnowColors.TextDim
                        )
                    }
                }
                vm.message?.let { Text(it, fontSize = 14.sp, color = Color(0xFFCFCFCF)) }
            }
        }

        if (vm.results.isNotEmpty()) {
            item { Text("Találatok", style = MaterialTheme.typography.titleMedium) }
            items(vm.results, key = { it.lat.toString() + it.lon.toString() }) { r ->
                SectionCard(modifier = Modifier.clickable { vm.select(r) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Terrain, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.name, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Érintsd meg a pályák letöltéséhez",
                                fontSize = 12.sp,
                                color = SnowColors.TextDim
                            )
                        }
                    }
                }
            }
        }

        resort?.let { r ->
            item { CurrentResortCard(r, onOpenMap = onOpenMap, onRefresh = { vm.refreshCurrent() }, busy = vm.loadingResort) }
        }

        item { WeatherCard(vm) }

        if (cached.isNotEmpty()) {
            item { Text("Offline mentett terepek", style = MaterialTheme.typography.titleMedium) }
            items(cached, key = { it.key }) { c ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Mentve: " + Fmt.dateLong(c.updatedAt), fontSize = 12.sp, color = SnowColors.TextDim)
                        }
                        IconButton(onClick = { vm.deleteCached(c.key) }, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = "Törlés", tint = SnowColors.TextDim)
                        }
                    }
                    BigButton(
                        text = "Betöltés (offline is)",
                        onClick = { vm.selectCached(c) },
                        modifier = Modifier.fillMaxWidth(),
                        height = 56.dp,
                        container = Color(0xFF2A2A2A),
                        content = Color.White,
                        fontSize = 16
                    )
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun CurrentResortCard(resort: ResortData, onOpenMap: () -> Unit, onRefresh: () -> Unit, busy: Boolean) {
    val counts = remember(resort.key, resort.updatedAt) {
        var blue = 0
        var red = 0
        var black = 0
        var green = 0
        var unknown = 0
        var lengthM = 0.0
        for (p in resort.pistes) {
            when (p.difficulty?.lowercase()) {
                "novice" -> green++
                "easy" -> blue++
                "intermediate" -> red++
                "advanced", "expert", "freeride", "extreme" -> black++
                else -> unknown++
            }
            for (i in 1 until p.points.size) {
                lengthM += GeoUtils.haversineM(p.points[i - 1].lat, p.points[i - 1].lon, p.points[i].lat, p.points[i].lon)
            }
        }
        listOf(green, blue, red, black, unknown) to lengthM
    }
    val (c, lengthM) = counts

    SectionCard(title = "Kiválasztott terep") {
        Text(resort.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            (if (resort.fromCache) "Offline cache · " else "Frissen letöltve · ") + Fmt.dateLong(resort.updatedAt),
            fontSize = 12.sp,
            color = if (resort.fromCache) SnowColors.Lift else SnowColors.Good
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DifficultyBadge("Kezdő", SnowColors.PisteGreen, c[0], Modifier.weight(1f))
            DifficultyBadge("Kék", SnowColors.PisteBlue, c[1], Modifier.weight(1f))
            DifficultyBadge("Piros", SnowColors.PisteRed, c[2], Modifier.weight(1f))
            DifficultyBadge("Fekete", SnowColors.PisteBlack, c[3], Modifier.weight(1f), outline = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Pályák összesen", resort.pistes.size.toString(), Modifier.weight(1f), unit = "db")
            StatTile("Pályahossz", Fmt.km(lengthM), Modifier.weight(1f), unit = "km")
            StatTile("Felvonók", resort.lifts.size.toString(), Modifier.weight(1f), unit = "db", accent = Color(0xFFFFC400))
        }
        if (resort.pistes.isEmpty() && resort.lifts.isEmpty()) {
            Text(
                "Ehhez a területhez nincs piste/aerialway adat az OpenStreetMapben.",
                fontSize = 13.sp,
                color = SnowColors.Lift
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(
                text = "Térképen",
                onClick = onOpenMap,
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.Terrain
            )
            BigButton(
                text = "Frissítés",
                onClick = onRefresh,
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.Refresh,
                container = Color(0xFF2A2A2A),
                content = Color.White,
                enabled = !busy
            )
        }
    }
}

@Composable
private fun DifficultyBadge(label: String, color: Color, count: Int, modifier: Modifier, outline: Boolean = false) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(SnowColors.SurfaceHigh)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(color)
                .then(if (outline) Modifier.border(1.5.dp, Color.White, CircleShape) else Modifier)
        )
        Text(count.toString(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 11.sp, color = SnowColors.TextDim)
    }
}

@Composable
private fun WeatherCard(vm: ResortViewModel) {
    val w = vm.weather
    SectionCard(title = "Élő hójelentés (Open-Meteo)") {
        if (w == null) {
            Text(
                "Válassz síterepet, vagy kérd le a helyi időjárást a GPS pozícióddal.",
                fontSize = 14.sp,
                color = SnowColors.TextDim
            )
        } else {
            WeatherContent(w)
        }
        if (vm.weatherLoading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(10.dp))
                Text("Frissítés…", fontSize = 13.sp, color = SnowColors.TextDim)
            }
        }
        vm.weatherError?.let { Text(it, fontSize = 13.sp, color = SnowColors.Lift) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(
                text = "Frissítés",
                onClick = { vm.refreshWeather() },
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.Cloud,
                enabled = !vm.weatherLoading,
                height = 56.dp,
                fontSize = 16
            )
            BigButton(
                text = "Itt (GPS)",
                onClick = { vm.loadLocalWeather() },
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.MyLocation,
                container = Color(0xFF2A2A2A),
                content = Color.White,
                enabled = !vm.weatherLoading,
                height = 56.dp,
                fontSize = 16
            )
        }
    }
}

@Composable
private fun WeatherContent(w: WeatherData) {
    Text(w.label, fontSize = 13.sp, color = SnowColors.TextDim)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(Fmt.one(w.temperatureC) + "°C", fontSize = 48.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(14.dp))
        Text(WeatherRepository.describe(w.weatherCode), fontSize = 17.sp)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Szél", Fmt.zero(w.windKmh), Modifier.weight(1f), unit = "km/h")
        StatTile("Széllökés", Fmt.zero(w.gustKmh), Modifier.weight(1f), unit = "km/h")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Hóvastagság", Fmt.zero(w.snowDepthCm), Modifier.weight(1f), unit = "cm", accent = MaterialTheme.colorScheme.primary)
        StatTile("24 órás havazás", Fmt.one(w.snowfall24hCm), Modifier.weight(1f), unit = "cm", accent = MaterialTheme.colorScheme.primary)
    }
    Text("Havazás-előrejelzés, következő 24 óra (cm/óra)", fontSize = 12.sp, color = SnowColors.TextDim)
    SnowBars(w.hourly.map { it.snowfallCm })
    if (w.hourly.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(w.hourly.first().timeLabel, fontSize = 11.sp, color = SnowColors.TextDim)
            Text(w.hourly[w.hourly.size / 2].timeLabel, fontSize = 11.sp, color = SnowColors.TextDim)
            Text(w.hourly.last().timeLabel, fontSize = 11.sp, color = SnowColors.TextDim)
        }
    }
    Text(
        (if (w.fromCache) "Offline – utoljára mentve: " else "Frissítve: ") + Fmt.dateLong(w.fetchedAt) +
            " · modell magasság: " + Fmt.zero(w.elevationM) + " m",
        fontSize = 11.sp,
        color = if (w.fromCache) SnowColors.Lift else SnowColors.TextDim
    )
}

@Composable
private fun SnowBars(values: List<Double>) {
    val primary = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(90.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF080808))
    ) {
        if (values.isEmpty()) return@Canvas
        val maxV = values.max().coerceAtLeast(0.2)
        val pad = 8.dp.toPx()
        val slot = (size.width - 2 * pad) / values.size
        val barW = slot * 0.65f
        values.forEachIndexed { i, v ->
            val h = ((v / maxV).toFloat() * (size.height - 2 * pad)).coerceAtLeast(2.dp.toPx())
            drawRoundRect(
                color = if (v > 0.0) primary else Color(0xFF2A2A2A),
                topLeft = Offset(pad + slot * i + (slot - barW) / 2f, size.height - pad - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
        }
    }
}
