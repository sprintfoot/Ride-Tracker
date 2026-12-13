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
import com.ridehead.app.data.ZoneWithStats
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.metersToMiles
import com.ridehead.app.viewmodel.AreasViewModel
import java.net.URLEncoder

@Composable
fun AreasScreen(navController: NavController, viewModel: AreasViewModel = viewModel()) {
    val zones by viewModel.zones.collectAsState(initial = emptyList())

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("KNOWN AREAS", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Auto-detected trails, neighborhoods, and named places you've ridden through.",
            color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp)
        )

        if (zones.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "🗺️  No known areas yet.\nRide somewhere with a named trail, park, or neighborhood — Ridehead will notice automatically and start tracking your best pace through it.",
                    color = TextMuted, textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(zones, key = { it.zoneName }) { zone ->
                    AreaRow(zone) {
                        val encoded = URLEncoder.encode(zone.zoneName, "UTF-8")
                        navController.navigate("areaDetail/$encoded")
                    }
                }
            }
        }
    }
}

@Composable
fun AreaRow(zone: ZoneWithStats, onClick: () -> Unit) {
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
                Text(zone.zoneName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "${zone.visitCount} visit${if (zone.visitCount == 1) "" else "s"} · ${"%.1f".format(metersToMiles(zone.totalDistanceM))} mi total",
                    fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${"%.1f".format(zone.bestAvgSpeedMph)} mph",
                    fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = ElectricBlue
                )
                Text("best pace", fontSize = 11.sp, color = TextMuted)
            }
        }
    }
}
