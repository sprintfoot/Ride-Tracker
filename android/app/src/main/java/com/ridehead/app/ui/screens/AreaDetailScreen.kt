package com.ridehead.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.fmtDate
import com.ridehead.app.util.metersToMiles
import com.ridehead.app.viewmodel.AreaDetailViewModel
import java.net.URLDecoder

@Composable
fun AreaDetailScreen(encodedZoneName: String, onBack: () -> Unit, viewModel: AreaDetailViewModel = viewModel()) {
    val zoneName = remember(encodedZoneName) { URLDecoder.decode(encodedZoneName, "UTF-8") }
    val visits by remember(zoneName) { viewModel.visitsFor(zoneName) }.collectAsState(initial = emptyList())
    val bestMph = visits.maxOfOrNull { it.avgSpeedMph }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextMuted) }
            Text("Back to known areas", color = TextMuted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(zoneName, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(
            "Best pace and visit history through this area, across all your rides.",
            color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
        )

        Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, LineDark)) {
            if (visits.isEmpty()) {
                Text("No visits recorded yet.", color = TextMuted, modifier = Modifier.padding(20.dp))
            } else {
                Column(Modifier.padding(vertical = 4.dp)) {
                    visits.forEach { visit ->
                        val isPr = visit.avgSpeedMph == bestMph
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(fmtDate(visit.dateIso), fontFamily = MonoFamily, fontSize = 13.sp, color = if (isPr) Lime else TextPrimary)
                                Text(
                                    "${"%.2f".format(metersToMiles(visit.distanceM))} mi",
                                    fontFamily = MonoFamily, fontSize = 11.sp, color = TextMuted
                                )
                            }
                            Text(
                                "${"%.1f".format(visit.avgSpeedMph)} mph" + if (isPr) " 🏆" else "",
                                fontFamily = MonoFamily, fontSize = 13.sp,
                                fontWeight = if (isPr) FontWeight.Bold else FontWeight.Normal,
                                color = if (isPr) Lime else TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
