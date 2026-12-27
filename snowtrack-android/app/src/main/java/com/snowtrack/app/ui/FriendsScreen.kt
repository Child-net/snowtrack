package com.snowtrack.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.FriendEntity
import com.snowtrack.app.social.AddOutcome
import com.snowtrack.app.social.FriendLink
import com.snowtrack.app.social.LocationHelper
import com.snowtrack.app.social.SosManager
import com.snowtrack.app.ui.theme.SnowColors
import com.snowtrack.app.util.Fmt
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Text(
            "Barátok",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp)
        )
        InnerTabs(listOf("Barátok", "Párbaj", "Profil / QR", "SOS"), tab, { tab = it }, redIndex = 3)
        when (tab) {
            0 -> FriendListTab()
            1 -> DuelTab()
            2 -> ProfileTab()
            else -> SosTab()
        }
    }
}

@Composable
private fun FriendListTab() {
    val context = LocalContext.current
    val app = context.applicationContext as SnowTrackApp
    val scope = rememberCoroutineScope()
    val friends by remember { app.db.friendDao().observeAll() }.collectAsState(initial = emptyList())
    val share by app.prefs.shareLive.collectAsState()
    val sync by app.friendSync.status.collectAsState()
    var scanning by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<FriendEntity?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scanning = true
        else Toast.makeText(context, "A QR-olvasáshoz kameraengedély kell.", Toast.LENGTH_LONG).show()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard {
                SwitchRow(
                    title = "Élő helyzetmegosztás",
                    subtitle = if (share) "A barátaid látják a pozíciódat a térképen" else "Kikapcsolva – nem osztod meg a helyzeted",
                    checked = share,
                    onChange = {
                        app.prefs.setShareLive(it)
                        app.friendSync.syncNow()
                    }
                )
            }
        }
        item {
            BigButton(
                text = "Barát hozzáadása – QR beolvasása",
                onClick = {
                    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                        context, Manifest.permission.CAMERA
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (granted) scanning = true else cameraLauncher.launch(Manifest.permission.CAMERA)
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.QrCodeScanner,
                height = 72.dp
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Forrás: " + sync.repoName,
                        fontSize = 13.sp,
                        color = if (sync.isDemo) SnowColors.Lift else SnowColors.Good
                    )
                    Text(
                        when {
                            sync.syncing -> "Szinkronizálás…"
                            sync.lastSync > 0 -> "Utolsó szinkron: " + Fmt.clock(sync.lastSync) + if (sync.error) " (hiba)" else ""
                            sync.error -> "Nincs kapcsolat – offline módban vagy"
                            else -> "Még nem szinkronizált"
                        },
                        fontSize = 12.sp,
                        color = SnowColors.TextDim
                    )
                }
                IconButton(onClick = { app.friendSync.syncNow() }, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Szinkron most", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (friends.isEmpty()) {
            item {
                Text(
                    "Még nincs barátod. Olvasd be a barátod QR-kódját – egyszeri beolvasás után örökre a listán marad.",
                    fontSize = 15.sp,
                    color = SnowColors.TextDim
                )
            }
        }
        items(friends, key = { it.uuid }) { f ->
            FriendCard(f, onDelete = { toDelete = f })
        }
        item { Spacer(Modifier.height(8.dp)) }
    }

    if (scanning) {
        QrScannerDialog(
            onDismiss = { scanning = false },
            onResult = { raw ->
                scope.launch {
                    val result = FriendLink.addFriend(app, raw)
                    val msg = when (result.outcome) {
                        AddOutcome.ADDED -> "${result.nickname} hozzáadva – örökre a listádon marad"
                        AddOutcome.UPDATED -> "${result.nickname} már a barátaid között van"
                        AddOutcome.SELF -> "Ez a saját QR-kódod"
                        AddOutcome.INVALID -> "Ez nem SnowTrack QR-kód"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    if (result.outcome == AddOutcome.ADDED || result.outcome == AddOutcome.UPDATED) scanning = false
                }
            }
        )
    }

    toDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Barát törlése") },
            text = { Text("Biztosan eltávolítod: ${f.nickname}?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { app.db.friendDao().delete(f.uuid) }
                    toDelete = null
                }) { Text("Törlés", color = SnowColors.Sos, fontSize = 16.sp) }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text("Mégse", fontSize = 16.sp) }
            }
        )
    }
}

@Composable
private fun FriendCard(f: FriendEntity, onDelete: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    f.nickname.take(1).uppercase(),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(f.nickname, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                val subtitle = when {
                    f.lastUpdate <= 0L -> "Még nem szinkronizált"
                    !f.sharing -> "Nem oszt meg helyzetet · " + Fmt.relativeAge(f.lastUpdate)
                    else -> Fmt.zero(f.speedKmh) + " km/h" +
                        (f.altitude?.let { " · " + Fmt.zero(it) + " m" } ?: "") +
                        " · " + Fmt.relativeAge(f.lastUpdate)
                }
                Text(subtitle, fontSize = 13.sp, color = SnowColors.TextDim)
                if (f.battery >= 0 && f.lastUpdate > 0) {
                    Text("🔋 ${f.battery}%", fontSize = 12.sp, color = SnowColors.TextDim)
                }
                if (f.isDemo) Text("Szimulált demó barát", fontSize = 11.sp, color = SnowColors.Lift)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Törlés", tint = SnowColors.TextDim)
            }
        }
    }
}

@Composable
private fun ProfileTab() {
    val context = LocalContext.current
    val app = context.applicationContext as SnowTrackApp
    val nickname by app.prefs.nickname.collectAsState()
    var draft by rememberSaveable(nickname) { mutableStateOf(nickname) }
    val uuid = app.prefs.uuid
    val qr = remember(uuid, nickname) {
        FriendLink.qrBitmap(FriendLink.build(uuid, nickname)).asImageBitmap()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionCard(title = "Állandó helyi profil") {
            Text(
                "Nincs fiók és nincs jelszó: az azonosítód automatikusan jött létre ezen a készüléken.",
                fontSize = 13.sp,
                color = SnowColors.TextDim
            )
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(24) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Becenév") },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)
            )
            BigButton(
                text = "Becenév mentése",
                onClick = {
                    app.prefs.setNickname(draft)
                    app.friendSync.syncNow()
                    Toast.makeText(context, "Mentve", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = draft.trim().length >= 2 && draft.trim() != nickname,
                height = 60.dp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "ID: $uuid",
                    fontSize = 11.sp,
                    color = SnowColors.TextDim,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("SnowTrack ID", uuid))
                    Toast.makeText(context, "ID másolva", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "ID másolása", tint = SnowColors.TextDim)
                }
            }
        }

        SectionCard(title = "Saját QR-kódom") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .padding(14.dp)
                ) {
                    Image(
                        bitmap = qr,
                        contentDescription = "Saját QR-kód",
                        modifier = Modifier.size(260.dp)
                    )
                }
            }
            Text(
                nickname,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Mutasd meg a barátodnak: egyszeri beolvasás után örökre a barátlistájában marad. " +
                    "Hogy mindketten lássátok egymást, olvassátok be kölcsönösen egymás kódját.",
                fontSize = 13.sp,
                color = SnowColors.TextDim,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SosTab() {
    val context = LocalContext.current
    val app = context.applicationContext as SnowTrackApp
    val scope = rememberCoroutineScope()
    val nickname by app.prefs.nickname.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var lastText by remember { mutableStateOf<String?>(null) }
    var lastHadLocation by remember { mutableStateOf(true) }

    fun trigger() {
        if (busy) return
        scope.launch {
            busy = true
            val payload = SosManager.prepare(context, nickname)
            lastText = payload.text
            lastHadLocation = payload.hasLocation
            SosManager.copyAndShare(context, payload.text)
            Toast.makeText(context, "SOS szöveg a vágólapra másolva", Toast.LENGTH_LONG).show()
            busy = false
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        trigger() // engedély nélkül is elmegy a segélykérés, csak koordináta nélkül
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Vészhelyzet esetén nyomd meg a gombot: a telefon kiolvassa a pozíciódat, a magasságodat és az akkuszintet, " +
                "vágólapra másolja, és azonnal megnyitja a megosztás menüt (SMS / Messenger / WhatsApp).",
            fontSize = 14.sp,
            color = Color(0xFFCFCFCF),
            textAlign = TextAlign.Center
        )
        Box(
            Modifier
                .padding(vertical = 8.dp)
                .size(250.dp)
                .clip(CircleShape)
                .background(if (busy) Color(0xFF8B0A20) else SnowColors.Sos)
                .clickable(enabled = !busy) {
                    if (LocationHelper.hasPermission(context)) {
                        trigger()
                    } else {
                        permLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SOS", fontSize = 76.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text(
                    if (busy) "Pozíció lekérése…" else "SEGÉLYKÉRÉS",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
        if (lastText != null) {
            SectionCard(title = if (lastHadLocation) "Elküldött szöveg" else "Elküldött szöveg (GPS nélkül)") {
                Text(lastText ?: "", fontSize = 13.sp, color = Color(0xFFDDDDDD))
            }
        }
        Text(
            "Európai segélyhívó: 112. A gomb nem helyettesíti a hívást – ha van térerőd, hívd a hegyimentőket is.",
            fontSize = 12.sp,
            color = SnowColors.TextDim,
            textAlign = TextAlign.Center
        )
    }
}
