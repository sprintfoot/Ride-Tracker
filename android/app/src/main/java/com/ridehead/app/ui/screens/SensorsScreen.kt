package com.ridehead.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ridehead.app.sensors.BleSensorManager
import com.ridehead.app.sensors.DiscoveredSensor
import com.ridehead.app.sensors.SensorType
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.AppPrefs

@Composable
fun SensorsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var wheelMm by remember { mutableStateOf(AppPrefs.getWheelCircumferenceMm(context).toInt().toString()) }
    var showWheelDialog by remember { mutableStateOf(false) }
    var wheelInput by remember { mutableStateOf("") }
    var scanningType by remember { mutableStateOf<SensorType?>(null) }
    val foundDevices = remember { mutableStateListOf<DiscoveredSensor>() }

    // Force recomposition of "paired device" rows after a pairing change.
    var refreshTick by remember { mutableStateOf(0) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextMuted) }
            Text("Sensors", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Pair a standard Bluetooth fitness sensor once — Ridehead reconnects automatically every time you start a ride.",
            color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 16.dp)
        )

        key(refreshTick) {
            SensorType.values().forEach { type ->
                val pairedAddress = AppPrefs.getSensorAddress(context, type)
                val pairedName = AppPrefs.getSensorName(context, type)
                SensorPairRow(
                    type = type,
                    pairedName = pairedName,
                    isScanning = scanningType == type,
                    onScanClick = {
                        foundDevices.clear()
                        scanningType = type
                        BleSensorManager.startScan(context, type) { found ->
                            if (foundDevices.none { it.address == found.address }) foundDevices.add(found)
                        }
                    },
                    onUnpairClick = {
                        AppPrefs.setSensorAddress(context, type, null)
                        AppPrefs.setSensorName(context, type, null)
                        BleSensorManager.disconnect(type)
                        refreshTick++
                    }
                )
                if (scanningType == type) {
                    Surface(
                        color = PanelDark2, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ElectricBlue)
                                Spacer(Modifier.width(8.dp))
                                Text("Scanning for ${type.label.lowercase()}s…", fontSize = 12.sp, color = TextMuted)
                            }
                            if (foundDevices.isEmpty()) {
                                Text("Make sure the sensor is powered on and nearby.", fontSize = 11.sp, color = TextMuted, modifier = Modifier.padding(top = 6.dp))
                            }
                            foundDevices.forEach { device ->
                                Text(
                                    device.name,
                                    color = Lime, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            AppPrefs.setSensorAddress(context, type, device.address)
                                            AppPrefs.setSensorName(context, type, device.name)
                                            BleSensorManager.stopScan(context)
                                            scanningType = null
                                            refreshTick++
                                        }
                                        .padding(vertical = 8.dp)
                                )
                            }
                            TextButton(onClick = {
                                BleSensorManager.stopScan(context)
                                scanningType = null
                            }) { Text("Cancel scan", fontSize = 12.sp, color = TextMuted) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Surface(
            color = PanelDark, shape = RoundedCornerShape(14.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, LineDark),
            modifier = Modifier.fillMaxWidth().clickable {
                wheelInput = wheelMm
                showWheelDialog = true
            }
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Wheel circumference", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Only affects speed from a speed sensor, not GPS", color = TextMuted, fontSize = 11.sp)
                }
                Text("$wheelMm mm", color = ElectricBlue, fontFamily = MonoFamily, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "GPS remains the source of truth for distance, speed, and mile records. Sensor readings are shown live " +
                "during a ride and saved as ride averages, but never replace GPS-based stats.",
            color = TextMuted, fontSize = 11.sp
        )
    }

    if (showWheelDialog) {
        AlertDialog(
            onDismissRequest = { showWheelDialog = false },
            title = { Text("Wheel circumference") },
            text = {
                Column {
                    Text(
                        "Common sizes: 700x23c ≈ 2096mm, 700x25c ≈ 2105mm, 26\" MTB ≈ 2050mm.",
                        color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp)
                    )
                    OutlinedTextField(
                        value = wheelInput,
                        onValueChange = { wheelInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Millimeters") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = wheelInput.toIntOrNull()
                    if (value != null && value > 0) {
                        AppPrefs.setWheelCircumferenceMm(context, value.toDouble())
                        wheelMm = value.toString()
                    }
                    showWheelDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showWheelDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SensorPairRow(
    type: SensorType,
    pairedName: String?,
    isScanning: Boolean,
    onScanClick: () -> Unit,
    onUnpairClick: () -> Unit
) {
    Surface(
        color = PanelDark, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (pairedName != null) Lime else LineDark),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(type.label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(pairedName ?: "Not paired", color = if (pairedName != null) Lime else TextMuted, fontSize = 12.sp)
            }
            if (pairedName != null) {
                TextButton(onClick = onUnpairClick) { Text("Unpair", fontSize = 12.sp, color = Danger) }
            } else {
                TextButton(onClick = onScanClick, enabled = !isScanning) { Text("Scan", fontSize = 12.sp, color = ElectricBlue) }
            }
        }
    }
}
