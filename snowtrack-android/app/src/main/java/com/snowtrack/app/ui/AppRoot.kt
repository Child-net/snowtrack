package com.snowtrack.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.ui.theme.SnowColors

@Composable
fun AppRoot() {
    val app = LocalContext.current.applicationContext as SnowTrackApp
    val nickname by app.prefs.nickname.collectAsState()
    if (nickname.isBlank()) {
        OnboardingScreen(uuid = app.prefs.uuid, onDone = { app.prefs.setNickname(it) })
    } else {
        MainScaffold()
    }
}

/** Első indítás: nincs regisztráció, csak egy becenév. A UUID a háttérben már létrejött. */
@Composable
fun OnboardingScreen(uuid: String, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val canStart = name.trim().length >= 2

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .imePadding()
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.AcUnit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(96.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("SnowTrack", fontSize = 38.sp, fontWeight = FontWeight.Black)
            Text(
                "Snowboard & sí nyomkövető",
                fontSize = 16.sp,
                color = SnowColors.TextDim
            )
            Spacer(Modifier.height(36.dp))
            Text(
                "Nincs regisztráció, nincs jelszó.\nCsak add meg a becenevedet – a profilod ezen a készüléken jön létre, és internet nélkül is működik.",
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                color = Color(0xFFD0D0D0)
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(24) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Becenév") },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canStart) onDone(name) })
            )
            Spacer(Modifier.height(20.dp))
            BigButton(
                text = "Indulás",
                onClick = { onDone(name) },
                enabled = canStart,
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
                height = 72.dp,
                fontSize = 22
            )
            Spacer(Modifier.height(20.dp))
            Text(
                "Egyedi azonosítód: ${uuid.take(8)}…",
                fontSize = 12.sp,
                color = SnowColors.TextDim
            )
        }
    }
}

private data class TabItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun MainScaffold() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val items = listOf(
        TabItem("Térkép", Icons.Filled.Map),
        TabItem("Terep", Icons.Filled.Terrain),
        TabItem("Barátok", Icons.Filled.Groups),
        TabItem("Statisztika", Icons.Filled.BarChart)
    )

    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF060606), tonalElevation = 0.dp) {
                items.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(28.dp)) },
                        label = { Text(item.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.Black,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = SnowColors.TextDim,
                            unselectedTextColor = SnowColors.TextDim
                        )
                    )
                }
            }
        }
    ) { padding ->
        val topModifier = if (tab == 0) Modifier else Modifier.statusBarsPadding()
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .then(topModifier)
        ) {
            when (tab) {
                0 -> MapScreen()
                1 -> ResortScreen(onOpenMap = { tab = 0 })
                2 -> FriendsScreen()
                else -> StatsScreen()
            }
        }
    }
}
