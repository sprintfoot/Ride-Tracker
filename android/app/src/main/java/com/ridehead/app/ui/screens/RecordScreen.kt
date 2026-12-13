package com.ridehead.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ridehead.app.data.ActivityType
import com.ridehead.app.data.TrackPoint
import com.ridehead.app.data.TrackingRepository
import com.ridehead.app.navigation.GeocodeHelper
import com.ridehead.app.navigation.LatLng
import com.ridehead.app.navigation.NavRepository
import com.ridehead.app.navigation.OrsClient
import com.ridehead.app.navigation.RouteResult
import com.ridehead.app.service.LocationTrackingService
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.*
import com.ridehead.app.viewmodel.RecordViewModel
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.Marker
import android.graphics.Color as AColor

@Composable
fun RecordScreen(
    viewModel: RecordViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val state by TrackingRepository.state.collectAsStateWithLifecycle()
    val navState by NavRepository.state.collectAsStateWithLifecycle()
    val sensorState by com.ridehead.app.sensors.SensorRepository.state.collectAsStateWithLifecycle()
    var showSaveDialog by remember { mutableStateOf(false) }
    var showActivityDialog by remember { mutableStateOf(false) }
    var showStartFlag by remember { mutableStateOf(false) }
    var showWrapOverlay by remember { mutableStateOf(false) }
    var showSegmentNameDialog by remember { mutableStateOf(false) }
    var showNavigateDialog by remember { mutableStateOf(false) }
    var rideName by remember { mutableStateOf("") }
    var segmentName by remember { mutableStateOf("") }
    var segMarkStart by remember { mutableStateOf<TrackPoint?>(null) }

    fun sendAction(action: String, activityType: String? = null) {
        val intent = Intent(context, LocationTrackingService::class.java).apply {
            this.action = action
            if (activityType != null) putExtra(LocationTrackingService.EXTRA_ACTIVITY_TYPE, activityType)
        }
        context.startForegroundService(intent)
    }

    Box(modifier = Modifier.fillMaxSize()) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .zIndex(10f) // AndroidView (the map) can render on its own layer above
                             // regular Compose content regardless of declaration order —
                             // this forces the header to always stay on top of it.
                .background(BgDark),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("RIDEHEAD", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Lime)
            val gpsLabel = when {
                !state.gpsHasFix -> "GPS idle"
                else -> "${state.gpsFixAccuracy?.toInt() ?: "--"}m fix"
            }
            Text(gpsLabel, fontFamily = MonoFamily, fontSize = 11.sp, color = TextMuted)
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = TextMuted)
            }
        }

        // Light/white basemap: much easier to read in direct sunlight than a dark map.
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .padding(bottom = 14.dp),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(recordLightTileSource())
                    setMultiTouchControls(true)
                    controller.setZoom(17.0)
                    controller.setCenter(GeoPoint(37.7749, -122.4194)) // default until first fix arrives
                    // Replace osmdroid's default white/hash "still loading" placeholder tile
                    // with something close to the real basemap color, so brief tile loads
                    // (very common while the map keeps rotating with you) don't flash white.
                    overlayManager.tilesOverlay.loadingBackgroundColor = AColor.parseColor("#F5F5F2")
                    overlayManager.tilesOverlay.loadingLineColor = AColor.parseColor("#F5F5F2")
                }
            },
            update = { mapView ->
                mapView.overlays.clear()

                if (navState.isNavigating && navState.routeGeometry.isNotEmpty()) {
                    val routeLine = Polyline().apply {
                        setPoints(navState.routeGeometry.map { GeoPoint(it.lat, it.lng) })
                        outlinePaint.color = AColor.parseColor("#F5A623")
                        outlinePaint.strokeWidth = 7f
                        outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(20f, 14f), 0f)
                    }
                    mapView.overlays.add(routeLine)
                }

                if (state.points.isNotEmpty()) {
                    val geoPoints = state.points.map { GeoPoint(it.lat, it.lng) }
                    val line = Polyline().apply {
                        setPoints(geoPoints)
                        outlinePaint.color = AColor.parseColor("#2B6CB0")
                        outlinePaint.strokeWidth = 9f
                    }
                    mapView.overlays.add(line)

                    val last = geoPoints.last()
                    val marker = Marker(mapView).apply {
                        position = last
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = null
                    }
                    mapView.overlays.add(marker)

                    // Rotate the map so the direction you're currently heading always points
                    // up the screen, like a car GPS in "heading up" mode. Small heading jitter
                    // (a couple degrees from GPS noise) is ignored so the map isn't constantly
                    // re-requesting a new set of edge tiles, which was causing flashing.
                    val bearingDelta = shortestAngleDelta(mapView.mapOrientation, -state.currentBearing)
                    if (kotlin.math.abs(bearingDelta) > 6f) {
                        mapView.mapOrientation = -state.currentBearing
                    }
                    mapView.controller.setCenter(last)
                }
                mapView.invalidate()
            }
        )

        if (navState.isNavigating) {
            Surface(
                color = PanelDark2, shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ElectricBlue),
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (navState.isRerouting) "🧭 Recalculating…"
                            else "🧭 To ${navState.destinationName}",
                            color = ElectricBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = { NavRepository.stop() }) { Text("Cancel", fontSize = 12.sp, color = Danger) }
                    }
                    if (!navState.isRerouting && navState.steps.isNotEmpty()) {
                        val nextIdx = (navState.currentStepIndex + 1).coerceAtMost(navState.steps.size - 1)
                        Spacer(Modifier.height(4.dp))
                        Text(navState.steps[nextIdx].instruction, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${"%.2f".format(metersToMiles(navState.distanceRemainingM))} mi remaining",
                            fontSize = 11.sp, color = TextMuted
                        )
                    }
                    if (navState.errorMessage != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(navState.errorMessage!!, color = Danger, fontSize = 11.sp)
                    }
                }
            }
        }

        StatCard(modifier = Modifier.fillMaxWidth(), hero = true) {
            Text("ELAPSED TIME", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(fmtElapsed(state.elapsedMillis), fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 46.sp, color = Lime)
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(modifier = Modifier.weight(1f)) {
                Text("DISTANCE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${"%.2f".format(metersToMiles(state.distanceM))} mi", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp)
            }
            StatCard(modifier = Modifier.weight(1f)) {
                Text("SPEED", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${"%.1f".format(kmhToMph(state.currentSpeedKmh))} mph", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(modifier = Modifier.weight(1f)) {
                Text("AVG SPEED", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${"%.1f".format(kmhToMph(state.avgSpeedKmh))} mph", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = ElectricBlue)
            }
            StatCard(modifier = Modifier.weight(1f)) {
                Text("ELEV GAIN", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${metersToFeet(state.elevGainM).toInt()} ft", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = ElectricBlue)
            }
        }

        if (state.isTracking) {
            Spacer(Modifier.height(10.dp))
            StatCard(modifier = Modifier.fillMaxWidth()) {
                Text("🔥 CALORIES BURNED", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${state.caloriesBurned.toInt()} cal", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Lime)
            }
        }

        if (sensorState.heartRateBpm != null || sensorState.cadenceRpm != null || sensorState.powerWatts != null) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                sensorState.heartRateBpm?.let { bpm ->
                    StatCard(modifier = Modifier.weight(1f)) {
                        Text("♥ HEART RATE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text("$bpm bpm", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Danger)
                    }
                }
                sensorState.cadenceRpm?.let { rpm ->
                    StatCard(modifier = Modifier.weight(1f)) {
                        Text("CADENCE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text("$rpm rpm", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    }
                }
                sensorState.powerWatts?.let { watts ->
                    StatCard(modifier = Modifier.weight(1f)) {
                        Text("POWER", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text("$watts W", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        if (!state.isTracking) {
            Button(
                onClick = { showActivityDialog = true },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = BgDark)
            ) { Text("▶  Start", fontWeight = FontWeight.Bold) }
        } else {
            Column {
                Text(
                    "${ActivityType.fromLabel(state.activityType).emoji} ${state.activityType}",
                    color = TextMuted, fontSize = 12.sp, fontFamily = MonoFamily,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { sendAction(if (state.isPaused) LocationTrackingService.ACTION_RESUME else LocationTrackingService.ACTION_PAUSE) },
                        modifier = Modifier.weight(1f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PanelDark2, contentColor = TextPrimary)
                    ) { Text(if (state.isPaused) "▶ Resume" else "⏸ Pause") }

                    Button(
                        onClick = {
                            rideName = rideDefaultName(state.activityType)
                            showSaveDialog = true
                        },
                        modifier = Modifier.weight(1f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Danger, contentColor = androidx.compose.ui.graphics.Color(0xFF1A0505))
                    ) { Text("■ Finish") }
                }

                if (state.isAutoPaused) {
                    Text(
                        "⏸ Auto-paused — you've stopped moving. Recording will resume automatically once you're going again.",
                        color = ElectricBlue, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                    )
                }

                if (!state.isPaused) {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { segMarkStart = state.points.lastOrNull() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (segMarkStart != null) ElectricBlue else TextMuted
                            )
                        ) { Text(if (segMarkStart != null) "📍 Start Marked" else "📍 Mark Segment Start", fontSize = 12.sp) }

                        OutlinedButton(
                            onClick = {
                                if (segMarkStart != null && state.points.isNotEmpty()) {
                                    segmentName = ""
                                    showSegmentNameDialog = true
                                }
                            },
                            enabled = segMarkStart != null,
                            modifier = Modifier.weight(1f)
                        ) { Text("🏁 Mark Segment End", fontSize = 12.sp) }
                    }

                    if (!navState.isNavigating) {
                        OutlinedButton(
                            onClick = { showNavigateDialog = true },
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricBlue)
                        ) { Text("🧭 Navigate to...", fontSize = 12.sp) }
                    }
                }
            }
        }
    }

    if (showActivityDialog) {
        AlertDialog(
            onDismissRequest = { showActivityDialog = false },
            title = { Text("What are you doing?") },
            text = {
                Column {
                    ActivityType.values().forEach { activity ->
                        TextButton(
                            onClick = {
                                showActivityDialog = false
                                sendAction(LocationTrackingService.ACTION_START, activity.label)
                                showStartFlag = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(activity.emoji, fontSize = 20.sp)
                                Spacer(Modifier.width(12.dp))
                                Text(activity.label)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showActivityDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSegmentNameDialog) {
        AlertDialog(
            onDismissRequest = { showSegmentNameDialog = false },
            title = { Text("Name this segment") },
            text = {
                Column {
                    Text(
                        "You'll be timed automatically next time you pass through it.",
                        color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp)
                    )
                    OutlinedTextField(
                        value = segmentName,
                        onValueChange = { segmentName = it },
                        label = { Text("Segment name") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val start = segMarkStart
                    val end = state.points.lastOrNull()
                    if (start != null && end != null) {
                        viewModel.saveSegment(
                            name = segmentName.ifBlank { "Unnamed Segment" },
                            startLat = start.lat, startLng = start.lng,
                            endLat = end.lat, endLng = end.lng
                        )
                    }
                    segMarkStart = null
                    showSegmentNameDialog = false
                }) { Text("Save Segment") }
            },
            dismissButton = {
                TextButton(onClick = {
                    segMarkStart = null
                    showSegmentNameDialog = false
                }) { Text("Cancel") }
            }
        )
    }

    if (showNavigateDialog) {
        var apiKey by remember { mutableStateOf(AppPrefs.getOrsApiKey(context) ?: "") }
        var destinationInput by remember { mutableStateOf("") }
        var isLoading by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf<String?>(null) }
        val hasKey = AppPrefs.getOrsApiKey(context) != null

        AlertDialog(
            onDismissRequest = { if (!isLoading) showNavigateDialog = false },
            title = { Text(if (hasKey) "Navigate to..." else "Set up navigation") },
            text = {
                Column {
                    if (!hasKey) {
                        Text(
                            "Paste your free OpenRouteService API key (from openrouteservice.org/dev) to enable turn-by-turn directions.",
                            color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp)
                        )
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it.trim() },
                            label = { Text("ORS API key") },
                            singleLine = true,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                    OutlinedTextField(
                        value = destinationInput,
                        onValueChange = { destinationInput = it },
                        label = { Text("Destination address") },
                        singleLine = true
                    )
                    if (isLoading) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ElectricBlue)
                            Spacer(Modifier.width(8.dp))
                            Text("Finding route…", fontSize = 12.sp, color = TextMuted)
                        }
                    }
                    if (errorText != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(errorText!!, color = Danger, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isLoading && destinationInput.isNotBlank() && (hasKey || apiKey.isNotBlank()),
                    onClick = {
                        if (!hasKey) AppPrefs.setOrsApiKey(context, apiKey)
                        val keyToUse = AppPrefs.getOrsApiKey(context)!!
                        val origin = state.points.lastOrNull()
                        if (origin == null) {
                            errorText = "No GPS fix yet — wait for a location fix before navigating."
                            return@TextButton
                        }
                        isLoading = true
                        errorText = null
                        coroutineScope.launch {
                            val dest = GeocodeHelper.geocode(context, destinationInput)
                            if (dest == null) {
                                isLoading = false
                                errorText = "Couldn't find that address. Try being more specific."
                                return@launch
                            }
                            val profile = when (state.activityType) {
                                ActivityType.WALKING.label, ActivityType.RUNNING.label -> "foot-walking"
                                ActivityType.BOATING.label -> "driving-car"
                                else -> "cycling-regular"
                            }
                            val result = OrsClient.getRoute(
                                keyToUse, profile,
                                LatLng(origin.lat, origin.lng), dest
                            )
                            isLoading = false
                            when (result) {
                                is RouteResult.Success -> {
                                    NavRepository.start(destinationInput, dest, result.route)
                                    showNavigateDialog = false
                                }
                                is RouteResult.Error -> errorText = result.message
                            }
                        }
                    }
                ) { Text("Get Route") }
            },
            dismissButton = {
                TextButton(enabled = !isLoading, onClick = { showNavigateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Save your ride") },
            text = {
                OutlinedTextField(
                    value = rideName,
                    onValueChange = { rideName = it },
                    label = { Text("Ride name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSaveDialog = false
                    viewModel.finishAndSave(rideName.ifBlank { rideDefaultName(state.activityType) })
                    sendAction(LocationTrackingService.ACTION_STOP)
                    showWrapOverlay = true
                }) { Text("Save Ride") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSaveDialog = false
                    viewModel.discard()
                    sendAction(LocationTrackingService.ACTION_STOP)
                }) { Text("Discard") }
            }
        )
    }

    if (showStartFlag) {
        StartFlagOverlay(onFinished = { showStartFlag = false })
    }

    if (showWrapOverlay) {
        RideEndWrapOverlay(onFinished = { showWrapOverlay = false })
    }

    } // closes the Box wrapping the whole screen
}

@Composable
fun StatCard(modifier: Modifier = Modifier, hero: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier,
        color = PanelDark,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LineDark)
    ) {
        Column(
            modifier = Modifier.padding(if (hero) 22.dp else 14.dp),
            horizontalAlignment = if (hero) Alignment.CenterHorizontally else Alignment.Start
        ) { content() }
    }
}

private fun recordLightTileSource() = XYTileSource(
    "OsmStandardRecord", 0, 19, 256, ".png",
    arrayOf("https://tile.openstreetmap.org/")
)

/** Smallest signed difference between two compass angles (handles the 0/360 wraparound). */
private fun shortestAngleDelta(a: Float, b: Float): Float {
    var diff = (b - a) % 360f
    if (diff < -180f) diff += 360f
    if (diff > 180f) diff -= 360f
    return diff
}
