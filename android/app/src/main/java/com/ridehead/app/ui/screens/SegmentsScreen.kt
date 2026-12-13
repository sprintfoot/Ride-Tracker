package com.ridehead.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ridehead.app.data.SegmentWithStats
import com.ridehead.app.data.haversine
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.fmtElapsed
import com.ridehead.app.util.metersToMiles
import com.ridehead.app.viewmodel.SegmentsViewModel

@Composable
fun SegmentsScreen(navController: NavController, viewModel: SegmentsViewModel = viewModel()) {
    val segments by viewModel.segments.collectAsState(initial = emptyList())

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("SEGMENTS", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        if (segments.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "🏁  No segments yet.\nDuring a ride, tap \"Mark Segment Start\" and \"Mark Segment End\" to create one.",
                    color = TextMuted, textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(segments, key = { it.segment.id }) { s ->
                    SegmentRow(s) { navController.navigate("segmentDetail/${s.segment.id}") }
                }
            }
        }
    }
}

@Composable
fun SegmentRow(s: SegmentWithStats, onClick: () -> Unit) {
    val distMiles = metersToMiles(
        haversine(s.segment.startLat, s.segment.startLng, s.segment.endLat, s.segment.endLng)
    )
    Surface(
        color = PanelDark,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LineDark),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            Modifier.padding(14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(s.segment.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "${"%.2f".format(distMiles)} mi · ${s.effortCount} attempt${if (s.effortCount == 1) "" else "s"}",
                    fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    s.bestDurationMs?.let { fmtElapsed(it) } ?: "—",
                    fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = ElectricBlue
                )
                Text("best", fontSize = 11.sp, color = TextMuted)
            }
        }
    }
}
