package com.snowtrack.app.ui

import android.Manifest
import android.os.Build
import android.os.Looper
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.model.LatLon
import com.snowtrack.app.net.ResortStore
import com.snowtrack.app.social.LocationHelper
import com.snowtrack.app.tracking.LiveState
import com.snowtrack.app.tracking.TrackingService
import com.snowtrack.app.tracking.TrackingState
import com.snowtrack.app.ui.theme.SnowColors
import com.snowtrack.app.util.Fmt
import kotlinx.coroutines.delay
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun MapScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as SnowTrackApp
    val live by TrackingState.live.collectAsState()
    val trail by TrackingState.trail.collectAsState()
    val preview by TrackingState.previewLocation.collectAsState()
    val resort by ResortStore.current.collectAsState()
    val friends by remember { app.db.friendDao().observeAll() }.collectAsState(initial = emptyList())
    val nickname by app.prefs.nickname.collectAsState()

    var hasPermission by remember { mutableStateOf(LocationHelper.hasPermission(context)) }
    var startAfterGrant by remember { mutableStateOf(false) }
    var permissionNote by remember { mutableStateOf<String?>(null) }
    var follow by remember { mutableStateOf(true) }
    var topo by remember { mutableStateOf(MapMemory.topo) }
    var fitToken by remember { mutableIntStateOf(0) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val mapRef = remember { arrayOfNulls<MapView>(1) }

    val permissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        hasPermission = LocationHelper.hasPermission(context)
        if (hasPermission) {
            permissionNote = null
            if (startAfterGrant) TrackingService.start(context)
        } else {
            permissionNote = "A méréshez és a térképes pozícióhoz helymeghatározási engedély kell."
        }
        startAfterGrant = false
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && !MapMemory.askedPermission) {
            MapMemory.askedPermission = true
            launcher.launch(permissions)
        }
    }

    // Mérés nélküli, könnyű pozíciókövetés (a térképen és az SOS-hez)
    DisposableEffect(hasPermission, live.tracking) {
        if (!hasPermission || live.tracking) {
            return@DisposableEffect onDispose { }
        }
        val client = LocationServices.getFusedLocationProviderClient(context)
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let {
                    TrackingState.previewLocation.value = LatLon(it.latitude, it.longitude)
                }
            }
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 5_000L).build()
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            // nincs engedély – a pozíció nélküli térkép is használható
        }
        onDispose { client.removeLocationUpdates(callback) }
    }

    LaunchedEffect(live.tracking) {
        if (live.tracking) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000)
            }
        }
    }

    val myPos: LatLon? = if (live.tracking && live.hasFix) LatLon(live.lat, live.lon) else preview

    LaunchedEffect(myPos, follow) {
        val mv = mapRef[0]
        val p = myPos
        if (follow && p != null && mv != null) {
            mv.controller.animateTo(GeoPoint(p.lat, p.lon))
        }
    }

    // Életciklus: a MapView-t megfelelően szüneteltetjük / folytatjuk
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapRef[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapRef[0]?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentResort = resort

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setMultiTouchControls(true)
                    isTilesScaledToDpi = true
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    minZoomLevel = 3.0
                    controller.setZoom(MapMemory.zoom)
                    controller.setCenter(GeoPoint(MapMemory.lat, MapMemory.lon))
                    val holder = MapHolder(FolderOverlay(), FolderOverlay(), FolderOverlay())
                    overlays.add(holder.resortFolder)
                    overlays.add(holder.friendsFolder)
                    overlays.add(holder.meFolder)
                    tag = holder
                    setOnTouchListener { _, ev ->
                        if (ev.action == MotionEvent.ACTION_MOVE) follow = false
                        false
                    }
                    onResume()
                    mapRef[0] = this
                }
            },
            update = { mv ->
                val h = mv.tag as MapHolder

                if (h.topo != topo) {
                    mv.setTileSource(if (topo) TileSourceFactory.OpenTopo else TileSourceFactory.MAPNIK)
                    h.topo = topo
                }

                if (h.resortKey != currentResort?.key) {
                    MapOverlays.rebuildResort(mv, h.resortFolder, currentResort)
                    h.resortKey = currentResort?.key
                    if (currentResort != null && MapMemory.fittedKey != currentResort.key) {
                        MapMemory.fittedKey = currentResort.key
                        MapOverlays.fitToResort(mv, currentResort)
                        follow = false
                    }
                }
                if (h.fitToken != fitToken) {
                    h.fitToken = fitToken
                    if (currentResort != null) MapOverlays.fitToResort(mv, currentResort)
                }

                h.friendsFolder.items.clear()
                for (f in friends) {
                    val la = f.lat
                    val lo = f.lon
                    if (f.sharing && la != null && lo != null && f.lastUpdate > 0) {
                        val (icon, anchorY) = MapOverlays.labelIcon(mv.context, f.nickname, 0xFFFFD600.toInt())
                        val marker = Marker(mv)
                        marker.position = GeoPoint(la, lo)
                        marker.icon = icon
                        marker.setAnchor(Marker.ANCHOR_CENTER, anchorY)
                        marker.title = f.nickname
                        marker.snippet = Fmt.zero(f.speedKmh) + " km/h · " + (f.altitude?.let { Fmt.zero(it) + " m · " } ?: "") +
                            Fmt.relativeAge(f.lastUpdate)
                        h.friendsFolder.add(marker)
                    }
                }

                h.meFolder.items.clear()
                if (live.tracking && trail.size > 1) {
                    val line = Polyline(mv)
                    line.setPoints(trail.map { GeoPoint(it.lat, it.lon) })
                    line.outlinePaint.color = 0xFF00E5FF.toInt()
                    line.outlinePaint.strokeWidth = 10f
                    h.meFolder.add(line)
                }
                if (myPos != null) {
                    val (icon, anchorY) = MapOverlays.labelIcon(mv.context, nickname.ifBlank { "Én" }, 0xFF00E5FF.toInt())
                    val marker = Marker(mv)
                    marker.position = GeoPoint(myPos.lat, myPos.lon)
                    marker.icon = icon
                    marker.setAnchor(Marker.ANCHOR_CENTER, anchorY)
                    marker.title = "Itt vagy"
                    h.meFolder.add(marker)
                }
                mv.invalidate()
            },
            onRelease = { mv ->
                MapMemory.save(mv)
                mv.onPause()
                mv.onDetach()
                mapRef[0] = null
            }
        )

        // Felső HUD
        Column(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(12.dp)
                .fillMaxWidth(0.82f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiveHud(live, nowMs)
            live.lastHighlight?.let { text ->
                Surface(shape = RoundedCornerShape(50), color = Color(0xE8000000)) {
                    Text(
                        "⭐ $text",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        fontSize = 13.sp,
                        color = SnowColors.Gold,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (currentResort != null) ResortLegend(currentResort.name)
        }

        // Jobb oldali gombok
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .statusBarsPadding()
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MapFab(Icons.Filled.MyLocation, "Saját pozíció") {
                follow = true
                myPos?.let { mapRef[0]?.controller?.animateTo(GeoPoint(it.lat, it.lon)) }
            }
            MapFab(Icons.Filled.Layers, "Térkép réteg") {
                topo = !topo
                MapMemory.topo = topo
            }
            if (currentResort != null) {
                MapFab(Icons.Filled.Terrain, "Terep megjelenítése") {
                    follow = false
                    fitToken++
                }
            }
        }

        // Alsó vezérlők
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            permissionNote?.let {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xE8000000)) {
                    Text(
                        it,
                        modifier = Modifier.padding(12.dp),
                        fontSize = 13.sp,
                        color = SnowColors.Lift,
                        textAlign = TextAlign.Center
                    )
                }
            }
            CameraCard()
            BigButton(
                text = if (live.tracking) "STOP – MÉRÉS LEÁLLÍTÁSA" else "START – MÉRÉS INDÍTÁSA",
                onClick = {
                    if (live.tracking) {
                        TrackingService.stop(context)
                    } else if (LocationHelper.hasPermission(context)) {
                        TrackingService.start(context)
                    } else {
                        startAfterGrant = true
                        launcher.launch(permissions)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                icon = if (live.tracking) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                container = if (live.tracking) SnowColors.Sos else SnowColors.Good,
                content = if (live.tracking) Color.White else Color.Black,
                height = 76.dp,
                fontSize = 20
            )
        }
    }
}

@Composable
private fun MapFab(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick,
        containerColor = Color(0xE8000000),
        contentColor = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(18.dp)
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun ResortLegend(name: String) {
    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xE8000000)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(name, fontSize = 12.sp, color = SnowColors.TextDim, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDot(SnowColors.PisteBlue, "könnyű")
                LegendDot(SnowColors.PisteRed, "közepes")
                LegendDot(Color.White, "nehéz", border = true)
                LegendDot(Color(0xFFFFC400), "felvonó")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, border: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (border) Color(0xFF111111) else color)
                .then(if (border) Modifier.border(1.dp, Color.White, CircleShape) else Modifier)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 11.sp, color = Color(0xFFCCCCCC))
    }
}

@Composable
private fun LiveHud(live: LiveState, nowMs: Long) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xE8000000),
        border = BorderStroke(1.dp, SnowColors.Border)
    ) {
        if (!live.tracking) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Speed, null, tint = SnowColors.TextDim, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Nincs aktív mérés", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Indítsd el az alsó nagy START gombbal.", fontSize = 13.sp, color = SnowColors.TextDim)
                }
            }
        } else {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                Fmt.zero(live.speedKmh),
                                fontSize = 56.sp,
                                fontWeight = FontWeight.Black,
                                color = typeColor(live.type)
                            )
                            Text(
                                " km/h",
                                fontSize = 16.sp,
                                color = SnowColors.TextDim,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            Fmt.typeLabel(live.type).uppercase(),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = typeColor(live.type)
                        )
                        Text(Fmt.zero(live.altitude) + " m", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (!live.hasFix) {
                    Text("GPS-jelre várakozás…", fontSize = 13.sp, color = SnowColors.Lift)
                }
                Spacer(Modifier.size(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniStat("Idő", Fmt.duration(nowMs - live.startTime))
                    MiniStat("Csúszás", live.runs.toString())
                    MiniStat("Táv", Fmt.km(live.runDistanceM) + " km")
                    MiniStat("Süllyedés", Fmt.zero(live.runDropM) + " m")
                    MiniStat("Max", Fmt.zero(live.topSpeedKmh))
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 10.sp, color = SnowColors.TextDim)
    }
}
