package com.snowtrack.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.ui.theme.SnowColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Összecsukható Akciókamera vezérlés vezérlő kártya.
 * Ha nincs csatlakoztatva kamera, csak egy halvány, diszkrét állapotsor látszik – hibaüzenet nélkül.
 */
@Composable
fun CameraCard(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as SnowTrackApp
    val camera = app.camera
    val scope = rememberCoroutineScope()
    val st by camera.state.collectAsState()
    val autoRecord by app.prefs.autoRecord.collectAsState()
    var expanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            camera.refreshStatus()
            delay(if (expanded) 6_000L else 15_000L)
        }
    }
    LaunchedEffect(st.message) {
        if (st.message != null) {
            delay(3_500)
            camera.clearMessage()
        }
    }

    val statusColor = if (st.connected) SnowColors.Good else SnowColors.TextDim
    val statusText = when {
        st.recording -> "Felvétel folyamatban"
        st.connected -> "Csatlakoztatva"
        else -> "Nincs csatlakoztatva"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xE8000000)
    ) {
        Column(
            Modifier
                .animateContentSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Videocam, contentDescription = null, tint = statusColor, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Akciókamera vezérlés kamera", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(statusText, fontSize = 12.sp, color = statusColor)
                }
                if (st.recording) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(SnowColors.Sos))
                    Spacer(Modifier.width(6.dp))
                    Text("REC", color = SnowColors.Sos, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Összecsukás" else "Kibontás",
                    tint = SnowColors.TextDim,
                    modifier = Modifier.size(32.dp)
                )
            }

            if (expanded) {
                Spacer(Modifier.size(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton(
                        text = "REC",
                        onClick = { scope.launch { camera.startRecording() } },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.FiberManualRecord,
                        container = SnowColors.Sos,
                        content = Color.White,
                        height = 64.dp
                    )
                    BigButton(
                        text = "STOP",
                        onClick = { scope.launch { camera.stopRecording() } },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Stop,
                        container = Color(0xFF2A2A2A),
                        content = Color.White,
                        height = 64.dp
                    )
                    BigButton(
                        text = "FOTÓ",
                        onClick = { scope.launch { camera.takePhoto() } },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.PhotoCamera,
                        height = 64.dp
                    )
                }
                Spacer(Modifier.size(8.dp))
                BigButton(
                    text = "Óraszinkron (telefon ideje → kamera)",
                    onClick = { scope.launch { camera.syncClock() } },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Schedule,
                    container = Color(0xFF2A2A2A),
                    content = Color.White,
                    height = 56.dp,
                    fontSize = 15
                )
                SwitchRow(
                    title = "Auto-Record csúszáskor",
                    subtitle = "A felvétel magától indul a lejtőn, és megáll a felvonónál / pihenőnél",
                    checked = autoRecord,
                    onChange = { app.prefs.setAutoRecord(it) }
                )
                val message = st.message
                if (message != null) {
                    Text(message, fontSize = 13.sp, color = SnowColors.TextDim)
                } else if (!st.connected) {
                    Text(
                        "Csatlakozz a kamera Wi-Fi hálózatához (192.168.1.254).",
                        fontSize = 12.sp,
                        color = SnowColors.TextDim
                    )
                }
            }
        }
    }
}
