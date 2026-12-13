package com.ridehead.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import com.ridehead.app.data.ActivityType
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.RideEntity
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.fmtDate
import com.ridehead.app.util.fmtElapsed
import com.ridehead.app.util.kmhToMph
import com.ridehead.app.util.metersToMiles
import com.ridehead.app.viewmodel.HistoryViewModel

@Composable
fun HistoryScreen(navController: NavController, viewModel: HistoryViewModel = viewModel()) {
    val rides by viewModel.rides.collectAsState(initial = emptyList())
    var selectedFilter by remember { mutableStateOf<ActivityType?>(null) } // null = All

    val filteredRides = remember(rides, selectedFilter) {
        if (selectedFilter == null) rides
        else rides.filter { ActivityType.fromLabel(it.activityType) == selectedFilter }
    }

    val headerLabel = when (selectedFilter) {
        null -> "ALL HISTORY"
        ActivityType.BIKING -> "RIDE HISTORY"
        ActivityType.RUNNING -> "RUN HISTORY"
        ActivityType.WALKING -> "WALK HISTORY"
        ActivityType.BOATING -> "BOAT HISTORY"
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(headerLabel, fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(label = "All", emoji = null, selected = selectedFilter == null) { selectedFilter = null } }
            items(ActivityType.values().toList()) { type ->
                FilterChip(label = type.label, emoji = type.emoji, selected = selectedFilter == type) { selectedFilter = type }
            }
        }
        Spacer(Modifier.height(14.dp))

        if (filteredRides.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val message = if (rides.isEmpty()) "No activity yet.\nStart recording to see your history here."
                else "No ${(selectedFilter?.label ?: "").lowercase()} activity yet."
                Text("🚴  $message", color = TextMuted, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filteredRides, key = { it.id }) { ride ->
                    RideRow(ride) { navController.navigate("historyDetail/${ride.id}") }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, emoji: String?, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) Lime else PanelDark2,
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            (emoji?.let { "$it " } ?: "") + label,
            color = if (selected) BgDark else TextMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
fun RideRow(ride: RideEntity, onClick: () -> Unit) {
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
                Text(
                    "${ActivityType.fromLabel(ride.activityType).emoji} ${ride.name}",
                    fontWeight = FontWeight.Bold, fontSize = 15.sp
                )
                Text(fmtDate(ride.dateIso), fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${"%.2f".format(metersToMiles(ride.distanceM))} mi", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Lime)
                Text(
                    "${fmtElapsed((ride.durationS * 1000).toLong())} · ${"%.1f".format(kmhToMph(ride.avgSpeedKmh))} mph avg",
                    fontFamily = MonoFamily, fontSize = 11.sp, color = TextMuted
                )
            }
        }
    }
}
