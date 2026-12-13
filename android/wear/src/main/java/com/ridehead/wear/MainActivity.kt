package com.ridehead.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                RideheadWatchScreen()
            }
        }
    }
}

@Composable
fun RideheadWatchScreen() {
    val context = LocalContext.current
    val state by WearStateHolder.state.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            if (!state.connected) {
                Text("Open Ridehead\non your phone", textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Text("first", fontSize = 11.sp, color = androidx.compose.ui.graphics.Color.Gray)
                return@Column
            }

            Text(
                fmtElapsedWatch(state.elapsedMillis),
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${"%.2f".format(state.distanceMiles)} mi",
                fontSize = 15.sp
            )
            Text(
                "${"%.1f".format(state.speedMph)} mph now",
                fontSize = 11.sp,
                color = androidx.compose.ui.graphics.Color.Gray
            )
            Text(
                "${"%.1f".format(state.avgSpeedMph)} mph avg",
                fontSize = 11.sp,
                color = androidx.compose.ui.graphics.Color.Gray
            )

            Spacer(Modifier.height(10.dp))

            if (!state.isTracking) {
                Button(onClick = { PhoneMessageSender.start(context, "Biking") }) {
                    Text("Start", fontSize = 13.sp)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (state.isPaused) PhoneMessageSender.resume(context)
                            else PhoneMessageSender.pause(context)
                        },
                        colors = ButtonDefaults.secondaryButtonColors()
                    ) {
                        Text(if (state.isPaused) "▶" else "⏸", fontSize = 14.sp)
                    }
                    Button(onClick = { PhoneMessageSender.stop(context) }) {
                        Text("■", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

private fun fmtElapsedWatch(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
