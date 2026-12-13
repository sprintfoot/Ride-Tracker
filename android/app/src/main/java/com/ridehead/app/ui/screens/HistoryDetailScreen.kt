package com.ridehead.app.ui.screens

import android.graphics.Color as AColor
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.ridehead.app.data.RidePointEntity
import com.ridehead.app.data.haversine
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.*
import com.ridehead.app.viewmodel.HistoryDetailViewModel
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.Marker

@Composable
fun HistoryDetailScreen(rideId: String, onBack: () -> Unit, viewModel: HistoryDetailViewModel = viewModel()) {
    LaunchedEffect(rideId) { viewModel.load(rideId) }
    val ride by viewModel.ride.collectAsState()
    val points by viewModel.points.collectAsState()
    val zones by viewModel.zones.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextMuted) }
            Text("Back to history", color = TextMuted, fontSize = 13.sp)
        }

        if (points.isNotEmpty()) {
            var hasZoomedOnce by remember(rideId) { mutableStateOf(false) }
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(220.dp),
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(lightTileSource())
                        setMultiTouchControls(true)
                        overlayManager.tilesOverlay.loadingBackgroundColor = AColor.parseColor("#F5F5F2")
                        overlayManager.tilesOverlay.loadingLineColor = AColor.parseColor("#F5F5F2")
                    }
                },
                update = { mapView ->
                    mapView.overlays.clear()
                    val geoPoints = points.map { GeoPoint(it.lat, it.lng) }
                    val line = Polyline().apply {
                        setPoints(geoPoints)
                        outlinePaint.color = AColor.parseColor("#2B6CB0")
                        outlinePaint.strokeWidth = 9f
                    }
                    mapView.overlays.add(line)
                    mapView.overlays.add(Marker(mapView).apply {
                        position = geoPoints.first()
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    })
                    mapView.overlays.add(Marker(mapView).apply {
                        position = geoPoints.last()
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    })

                    // IMPORTANT: zoomToBoundingBox must run after the view has been laid out
                    // (post{}) and only once — calling it synchronously before layout, or on
                    // every recomposition, is what was freezing the screen when opening a ride.
                    if (!hasZoomedOnce && geoPoints.size >= 2) {
                        mapView.post {
                            try {
                                mapView.zoomToBoundingBox(
                                    org.osmdroid.util.BoundingBox.fromGeoPoints(geoPoints).increaseByScale(1.3f),
                                    false
                                )
                            } catch (e: Exception) {
                                mapView.controller.setZoom(15.0)
                                mapView.controller.setCenter(geoPoints.first())
                            }
                        }
                        hasZoomedOnce = true
                    } else if (!hasZoomedOnce) {
                        mapView.controller.setZoom(16.0)
                        mapView.controller.setCenter(geoPoints.first())
                        hasZoomedOnce = true
                    }
                    mapView.invalidate()
                }
            )
        }

        Spacer(Modifier.height(12.dp))

        ride?.let { r ->
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.heightIn(max = 400.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item { DetailStat("Distance (mi)", "%.2f".format(metersToMiles(r.distanceM))) }
                item { DetailStat("Duration", fmtElapsed((r.durationS * 1000).toLong())) }
                item { DetailStat("Avg Speed (mph)", "%.1f".format(kmhToMph(r.avgSpeedKmh))) }
                item { DetailStat("Max Speed (mph)", "%.1f".format(kmhToMph(r.maxSpeedKmh))) }
                item { DetailStat("Elev Gain (ft)", metersToFeet(r.elevGainM).toInt().toString()) }
                item { DetailStat("Date", fmtDate(r.dateIso).substringBefore("·")) }
                r.avgHeartRateBpm?.let { item { DetailStat("Avg Heart Rate", "$it bpm") } }
                r.maxHeartRateBpm?.let { item { DetailStat("Max Heart Rate", "$it bpm") } }
                r.avgCadenceRpm?.let { item { DetailStat("Avg Cadence", "$it rpm") } }
                r.avgPowerWatts?.let { item { DetailStat("Avg Power", "$it W") } }
                r.caloriesBurned?.let { item { DetailStat("Calories", "$it kcal") } }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (points.any { it.ele != null }) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(180.dp),
                factory = { ctx -> LineChart(ctx) },
                update = { chart ->
                    var cumMiles = 0.0
                    val entries = mutableListOf<Entry>()
                    for (i in points.indices) {
                        if (i > 0) {
                            val d = haversine(points[i - 1].lat, points[i - 1].lng, points[i].lat, points[i].lng)
                            cumMiles += d / 1609.344
                        }
                        val ele = points[i].ele
                        if (ele != null) entries.add(Entry(cumMiles.toFloat(), metersToFeet(ele).toFloat()))
                    }
                    val dataSet = LineDataSet(entries, "Elevation (ft)").apply {
                        color = AColor.parseColor("#3FD0FF")
                        setDrawCircles(false)
                        lineWidth = 2f
                        setDrawFilled(true)
                        fillColor = AColor.parseColor("#3FD0FF")
                        fillAlpha = 30
                        setDrawValues(false)
                    }
                    chart.data = LineData(dataSet)
                    chart.description.isEnabled = false
                    chart.xAxis.position = XAxis.XAxisPosition.BOTTOM
                    chart.invalidate()
                }
            )
        } else {
            Text("No elevation data available for this ride.", color = TextMuted, fontSize = 12.sp)
        }

        if (zones.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("AREAS PASSED THROUGH", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, LineDark)) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    zones.forEach { zone ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(zone.zoneName, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 13.sp)
                                Text("${"%.2f".format(metersToMiles(zone.distanceM))} mi", fontFamily = MonoFamily, fontSize = 11.sp, color = TextMuted)
                            }
                            Text("${"%.1f".format(zone.avgSpeedMph)} mph", fontFamily = MonoFamily, fontSize = 13.sp, color = ElectricBlue)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { viewModel.delete { onBack() } },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger)
        ) {
            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Delete this ride")
        }
    }
}

@Composable
fun DetailStat(label: String, value: String) {
    Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, LineDark)) {
        Column(Modifier.padding(14.dp)) {
            Text(value, fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Lime)
            Text(label, fontSize = 11.sp, color = TextMuted)
        }
    }
}

private fun lightTileSource() = XYTileSource(
    "OsmStandardHistory", 0, 19, 256, ".png",
    arrayOf("https://tile.openstreetmap.org/")
)

