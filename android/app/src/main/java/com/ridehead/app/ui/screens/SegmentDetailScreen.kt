package com.ridehead.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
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
import com.ridehead.app.util.fmtElapsed
import com.ridehead.app.viewmodel.SegmentDetailViewModel

@Composable
fun SegmentDetailScreen(segmentId: String, onBack: () -> Unit, viewModel: SegmentDetailViewModel = viewModel()) {
    LaunchedEffect(segmentId) { viewModel.load(segmentId) }
    val segment by viewModel.segment.collectAsState()
    val efforts by viewModel.efforts.collectAsState(initial = emptyList())
    val bestMs = efforts.minOfOrNull { it.durationMs }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextMuted) }
            Text("Back to segments", color = TextMuted, fontSize = 13.sp)
        }

        Spacer(Modifier.height(4.dp))
        segment?.let { Text(it.name, fontWeight = FontWeight.Bold, fontSize = 20.sp) }
        Text(
            "Distance is straight-line between start and end markers, not the ridden path.",
            color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
        )

        Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, LineDark)) {
            if (efforts.isEmpty()) {
                Text("No attempts recorded yet.", color = TextMuted, modifier = Modifier.padding(20.dp))
            } else {
                Column(Modifier.padding(vertical = 4.dp)) {
                    efforts.forEach { effort ->
                        val isPr = effort.durationMs == bestMs
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(fmtDate(effort.dateIso), fontFamily = MonoFamily, fontSize = 13.sp, color = if (isPr) Lime else TextPrimary)
                            Text(
                                fmtElapsed(effort.durationMs) + if (isPr) " 🏆" else "",
                                fontFamily = MonoFamily, fontSize = 13.sp, fontWeight = if (isPr) FontWeight.Bold else FontWeight.Normal,
                                color = if (isPr) Lime else TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
