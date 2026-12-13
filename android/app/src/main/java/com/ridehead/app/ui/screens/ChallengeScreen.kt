package com.ridehead.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ridehead.app.ui.theme.*
import com.ridehead.app.viewmodel.ChallengePeriod
import com.ridehead.app.viewmodel.ChallengeViewModel
import com.ridehead.app.viewmodel.PersonTotal

@Composable
fun ChallengeScreen(viewModel: ChallengeViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("STEP CHALLENGE", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        if (!state.isFirebaseConfigured) {
            NotConfiguredCard()
            Spacer(Modifier.height(14.dp))
        }

        if (state.pairCode == null) {
            OnboardingSection(viewModel, enabled = state.isFirebaseConfigured)
        } else {
            ChallengeContent(state, viewModel)
        }
    }
}

@Composable
private fun NotConfiguredCard() {
    Surface(color = PanelDark2, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, LineDark)) {
        Text(
            "⚠️ Firebase isn't set up yet, so challenges can't sync between phones. " +
                "You can still see your own step count below. Add google-services.json to the project and rebuild to enable syncing.",
            color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun OnboardingSection(viewModel: ChallengeViewModel, enabled: Boolean) {
    var showJoinDialog by remember { mutableStateOf(false) }
    var joinCode by remember { mutableStateOf("") }
    var createdCode by remember { mutableStateOf<String?>(null) }

    Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, LineDark)) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🏆", fontSize = 40.sp)
            Spacer(Modifier.height(10.dp))
            Text("No challenge yet", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "Start one and share the code with your partner, or enter the code they send you.",
                color = TextMuted, fontSize = 12.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))

            if (createdCode == null) {
                Button(
                    onClick = { createdCode = viewModel.createChallenge() },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = BgDark)
                ) { Text("Start a New Challenge") }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { showJoinDialog = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text("Join with a Code")
                }
            } else {
                Text("Share this code:", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    createdCode!!, fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Lime,
                    modifier = Modifier
                        .background(PanelDark2, RoundedCornerShape(10.dp))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join a challenge") },
            text = {
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it.filter { c -> c.isDigit() } },
                    label = { Text("6-digit code") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.joinChallenge(joinCode)
                    showJoinDialog = false
                }) { Text("Join") }
            },
            dismissButton = { TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ChallengeContent(state: com.ridehead.app.viewmodel.ChallengeUiState, viewModel: ChallengeViewModel) {
    var showNameDialog by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf(state.myDisplayName) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Code: ${state.pairCode}", fontFamily = MonoFamily, fontSize = 13.sp, color = TextMuted)
        TextButton(onClick = { showLeaveConfirm = true }) { Text("Leave", fontSize = 12.sp, color = Danger) }
    }
    Spacer(Modifier.height(10.dp))

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChallengePeriod.values().forEach { p ->
            val selected = state.period == p
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) Lime else PanelDark2,
                modifier = Modifier.weight(1f).clickable { viewModel.setPeriod(p) }
            ) {
                Text(
                    p.label, textAlign = TextAlign.Center, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = if (selected) BgDark else TextMuted,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                )
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    if (state.totals.isEmpty()) {
        Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, LineDark)) {
            Text(
                "No steps logged yet for this period. It can take up to 15 minutes for a fresh reading to sync.",
                color = TextMuted, fontSize = 13.sp, modifier = Modifier.padding(20.dp), textAlign = TextAlign.Center
            )
        }
    } else {
        val leader = state.totals.maxByOrNull { it.steps }
        state.totals.forEach { person ->
            PersonStepCard(person, isMe = person.deviceId == state.myDeviceId, isLeader = person.deviceId == leader?.deviceId && state.totals.size > 1)
            Spacer(Modifier.height(10.dp))
        }
    }

    Spacer(Modifier.height(10.dp))
    TextButton(onClick = {
        nameInput = state.myDisplayName
        showNameDialog = true
    }) { Text("Change my name (\"${state.myDisplayName}\")", fontSize = 12.sp, color = TextMuted) }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("Your name") },
            text = {
                OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (nameInput.isNotBlank()) viewModel.setDisplayName(nameInput.trim())
                    showNameDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNameDialog = false }) { Text("Cancel") } }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Leave this challenge?") },
            text = { Text("You can rejoin later with the same code, or start a new one.") },
            confirmButton = {
                TextButton(onClick = { viewModel.leaveChallenge(); showLeaveConfirm = false }) { Text("Leave", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { showLeaveConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PersonStepCard(person: PersonTotal, isMe: Boolean, isLeader: Boolean) {
    Surface(
        color = PanelDark, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (isLeader) Lime else LineDark)
    ) {
        Row(
            Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                (if (isLeader) "👑 " else "") + person.displayName + if (isMe) " (you)" else "",
                fontWeight = FontWeight.Bold, fontSize = 15.sp
            )
            Text(
                "${person.steps}", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                color = if (isLeader) Lime else TextPrimary
            )
        }
    }
}
