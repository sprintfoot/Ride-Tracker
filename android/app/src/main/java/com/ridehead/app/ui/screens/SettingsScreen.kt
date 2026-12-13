package com.ridehead.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.AppPrefs
import com.ridehead.app.util.BackupManager
import com.ridehead.app.util.VoiceCategory
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenSensors: () -> Unit = {}) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var voiceMaster by remember { mutableStateOf(AppPrefs.isVoiceMasterEnabled(context)) }
    val categoryStates = remember {
        mutableStateMapOf<VoiceCategory, Boolean>().apply {
            VoiceCategory.values().forEach { put(it, AppPrefs.isVoiceCategoryEnabled(context, it)) }
        }
    }
    var backupStatus by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                backupStatus = "Saving backup…"
                val ok = BackupManager.exportBackup(context, uri)
                backupStatus = if (ok) "✅ Backup saved successfully." else "❌ Backup failed — try again."
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                backupStatus = "Restoring backup…"
                val ok = BackupManager.importBackup(context, uri)
                backupStatus = if (ok) "✅ Restored. Fully close and reopen Ridehead now to see it." else "❌ Restore failed — make sure you picked a valid Ridehead backup file."
            }
        }
    }

    var showGoalDialog by remember { mutableStateOf(false) }
    var goalMiles by remember { mutableStateOf(AppPrefs.getWeeklyGoalMiles(context)) }
    var goalInput by remember { mutableStateOf("") }

    var showNameDialog by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf(AppPrefs.getDisplayName(context)) }
    var nameInput by remember { mutableStateOf("") }

    var showOrsDialog by remember { mutableStateOf(false) }
    var orsKey by remember { mutableStateOf(AppPrefs.getOrsApiKey(context)) }
    var orsInput by remember { mutableStateOf("") }

    var showWeightDialog by remember { mutableStateOf(false) }
    var weightLb by remember { mutableStateOf(AppPrefs.getWeightLb(context)) }
    var weightInput by remember { mutableStateOf("") }

    var showAgeDialog by remember { mutableStateOf(false) }
    var ageYears by remember { mutableStateOf(AppPrefs.getAgeYears(context)) }
    var ageInput by remember { mutableStateOf("") }

    var showGenderDialog by remember { mutableStateOf(false) }
    var gender by remember { mutableStateOf(AppPrefs.getGender(context)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = TextMuted) }
            Text("Settings", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }

        Spacer(Modifier.height(14.dp))
        Text("BACKUP & RESTORE", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Save everything (rides, segments, known areas, personal records) to a file you control — " +
                "do this before updating the app, and restore it after if anything ever gets reset.",
            color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 10.dp)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    val filename = "ridehead_backup_${System.currentTimeMillis()}.db"
                    exportLauncher.launch(filename)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = BgDark)
            ) { Text("Export Backup", fontSize = 13.sp) }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f)
            ) { Text("Restore Backup", fontSize = 13.sp) }
        }
        backupStatus?.let {
            Text(it, color = if (it.startsWith("❌")) Danger else ElectricBlue, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(20.dp))
        Text("VOICE ANNOUNCEMENTS", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Lime)) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("All voice announcements", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Master switch — turns everything below on or off at once", color = TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = voiceMaster,
                    onCheckedChange = {
                        voiceMaster = it
                        AppPrefs.setVoiceMasterEnabled(context, it)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = Lime, checkedThumbColor = BgDark)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        VoiceCategory.values().forEach { category ->
            Surface(
                color = PanelDark, shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, LineDark),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(category.label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(category.description, color = TextMuted, fontSize = 11.sp)
                    }
                    Switch(
                        checked = categoryStates[category] ?: true,
                        enabled = voiceMaster,
                        onCheckedChange = {
                            categoryStates[category] = it
                            AppPrefs.setVoiceCategoryEnabled(context, category, it)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricBlue, checkedThumbColor = BgDark)
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("PERSONAL PROFILE", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Used only to estimate calories burned during a ride — stays on your phone, never sent anywhere. All optional.",
            color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 10.dp)
        )

        SettingsRow(
            title = "Weight",
            value = weightLb?.let { "${it.toInt()} lb" } ?: "Not set",
            onClick = { weightInput = weightLb?.toInt()?.toString() ?: ""; showWeightDialog = true }
        )
        SettingsRow(
            title = "Age",
            value = ageYears?.let { "$it years" } ?: "Not set",
            onClick = { ageInput = ageYears?.toString() ?: ""; showAgeDialog = true }
        )
        SettingsRow(
            title = "Gender",
            value = gender ?: "Not set",
            subtitle = "Needed (with weight + age) for heart-rate-based calorie accuracy",
            onClick = { showGenderDialog = true }
        )

        Spacer(Modifier.height(20.dp))
        Text("OTHER SETTINGS", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        SettingsRow(
            title = "Weekly distance goal",
            value = "${goalMiles.toInt()} mi / week",
            onClick = { goalInput = goalMiles.toInt().toString(); showGoalDialog = true }
        )
        SettingsRow(
            title = "Display name",
            value = displayName,
            subtitle = "Shown to your partner in the step Challenge",
            onClick = { nameInput = displayName; showNameDialog = true }
        )
        SettingsRow(
            title = "OpenRouteService API key",
            value = if (orsKey.isNullOrBlank()) "Not set" else "•••• ${orsKey!!.takeLast(4)}",
            subtitle = "Used for turn-by-turn navigation and known-area detection",
            onClick = { orsInput = orsKey ?: ""; showOrsDialog = true }
        )
        SettingsRow(
            title = "Bluetooth sensors",
            value = "Heart rate, cadence, power",
            subtitle = "Pair a chest strap, speed/cadence sensor, or power meter",
            onClick = onOpenSensors
        )

        Spacer(Modifier.height(20.dp))
        Text(
            "Background tracking, GPS accuracy, and Firebase (step challenge sync) don't have in-app settings — " +
                "those are controlled by your phone's system permissions and the google-services.json setup respectively. " +
                "Calories use a heart-rate-based formula when a heart rate sensor is connected and your profile is filled in; " +
                "otherwise a speed-based estimate is used instead.",
            color = TextMuted, fontSize = 11.sp
        )
    }

    if (showGoalDialog) {
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Weekly distance goal") },
            text = {
                OutlinedTextField(
                    value = goalInput,
                    onValueChange = { goalInput = it.filter { c -> c.isDigit() } },
                    label = { Text("Miles per week") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = goalInput.toFloatOrNull()
                    if (value != null && value > 0) {
                        AppPrefs.setWeeklyGoalMiles(context, value)
                        goalMiles = value
                    }
                    showGoalDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("Your display name") },
            text = { OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (nameInput.isNotBlank()) {
                        AppPrefs.setDisplayName(context, nameInput.trim())
                        displayName = nameInput.trim()
                    }
                    showNameDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNameDialog = false }) { Text("Cancel") } }
        )
    }

    if (showOrsDialog) {
        AlertDialog(
            onDismissRequest = { showOrsDialog = false },
            title = { Text("OpenRouteService API key") },
            text = {
                Column {
                    Text(
                        "Free key from openrouteservice.org/dev. Used for navigation directions and detecting known trails/neighborhoods.",
                        color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp)
                    )
                    OutlinedTextField(value = orsInput, onValueChange = { orsInput = it.trim() }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (orsInput.isNotBlank()) {
                        AppPrefs.setOrsApiKey(context, orsInput)
                        orsKey = orsInput
                    }
                    showOrsDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showOrsDialog = false }) { Text("Cancel") } }
        )
    }

    if (showWeightDialog) {
        AlertDialog(
            onDismissRequest = { showWeightDialog = false },
            title = { Text("Your weight") },
            text = {
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { weightInput = it.filter { c -> c.isDigit() } },
                    label = { Text("Pounds") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = weightInput.toFloatOrNull()
                    if (value != null && value > 0) {
                        AppPrefs.setWeightLb(context, value)
                        weightLb = value
                    }
                    showWeightDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showWeightDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAgeDialog) {
        AlertDialog(
            onDismissRequest = { showAgeDialog = false },
            title = { Text("Your age") },
            text = {
                OutlinedTextField(
                    value = ageInput,
                    onValueChange = { ageInput = it.filter { c -> c.isDigit() } },
                    label = { Text("Years") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = ageInput.toIntOrNull()
                    if (value != null && value > 0) {
                        AppPrefs.setAgeYears(context, value)
                        ageYears = value
                    }
                    showAgeDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAgeDialog = false }) { Text("Cancel") } }
        )
    }

    if (showGenderDialog) {
        AlertDialog(
            onDismissRequest = { showGenderDialog = false },
            title = { Text("Gender") },
            text = {
                Column {
                    Text(
                        "Used for the heart-rate-based calorie formula, which is more accurate than the speed-based fallback.",
                        color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp)
                    )
                    listOf("Male", "Female").forEach { option ->
                        TextButton(
                            onClick = {
                                AppPrefs.setGender(context, option)
                                gender = option
                                showGenderDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(option, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showGenderDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SettingsRow(title: String, value: String, subtitle: String? = null, onClick: () -> Unit) {
    Surface(
        color = PanelDark, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LineDark),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { onClick() }.padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                if (subtitle != null) Text(subtitle, color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Text(value, color = ElectricBlue, fontFamily = MonoFamily, fontSize = 13.sp)
        }
    }
}
