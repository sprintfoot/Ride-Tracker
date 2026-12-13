package com.ridehead.app.ui.screens

import android.graphics.Color as AColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.ridehead.app.data.ActivityType
import com.ridehead.app.data.RideEntity
import com.ridehead.app.ui.theme.*
import com.ridehead.app.util.AppPrefs
import com.ridehead.app.util.fmtElapsed
import com.ridehead.app.util.metersToFeet
import com.ridehead.app.util.metersToMiles
import com.ridehead.app.viewmodel.StatsViewModel
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.*

enum class StatsPeriod(val label: String) {
    DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly"), YEARLY("Yearly"), CUSTOM("Custom")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(viewModel: StatsViewModel = viewModel()) {
    val context = LocalContext.current
    val rides by viewModel.rides.collectAsState(initial = emptyList())

    var goalMiles by remember { mutableStateOf(AppPrefs.getWeeklyGoalMiles(context)) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var goalInput by remember { mutableStateOf("") }
    var statsPeriod by remember { mutableStateOf(StatsPeriod.WEEKLY) }

    var customStartMillis by remember { mutableStateOf<Long?>(null) }
    var customEndMillis by remember { mutableStateOf<Long?>(null) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    // Parse each ride's UTC ISO timestamp down to a local calendar date, once.
    val rideLocalDates = remember(rides) {
        rides.mapNotNull { ride ->
            try { Instant.parse(ride.dateIso).atZone(ZoneId.systemDefault()).toLocalDate() to ride }
            catch (e: Exception) { null }
        }
    }

    val today = LocalDate.now()
    val weekStart = today.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1)
    val currentWeekMiles = rideLocalDates
        .filter { (date, _) -> !date.isBefore(weekStart) && !date.isAfter(today) }
        .sumOf { (_, ride) -> metersToMiles(ride.distanceM) }

    val daysWithRide = rideLocalDates.map { it.first }.toSet()
    val streakDays = remember(daysWithRide) {
        var day = if (daysWithRide.contains(today)) today else today.minusDays(1)
        var streak = 0
        while (daysWithRide.contains(day)) {
            streak++
            day = day.minusDays(1)
        }
        streak
    }

    val periodRides = remember(rideLocalDates, statsPeriod, customStartMillis, customEndMillis) {
        val (start, end) = when (statsPeriod) {
            StatsPeriod.DAILY -> today to today
            StatsPeriod.WEEKLY -> today.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1) to today
            StatsPeriod.MONTHLY -> today.withDayOfMonth(1) to today
            StatsPeriod.YEARLY -> today.withDayOfYear(1) to today
            StatsPeriod.CUSTOM -> {
                val s = customStartMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: today
                val e = customEndMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: today
                s to e
            }
        }
        rideLocalDates.filter { (date, _) -> !date.isBefore(start) && !date.isAfter(end) }.map { it.second }
    }
    val periodMiles = periodRides.sumOf { metersToMiles(it.distanceM) }
    val periodDurationMs = periodRides.sumOf { (it.durationS * 1000).toLong() }
    val periodClimbFt = periodRides.sumOf { metersToFeet(it.elevGainM) }

    val byActivity = remember(periodRides) {
        periodRides.groupBy { ActivityType.fromLabel(it.activityType) }
            .mapValues { (_, list) ->
                Triple(list.size, list.sumOf { metersToMiles(it.distanceM) }, list.sumOf { (it.durationS * 1000).toLong() })
            }
            .toList()
            .sortedByDescending { it.second.second } // most miles first
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("THIS WEEK", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Surface(
            color = PanelDark, shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, LineDark)
        ) {
            Column(Modifier.padding(16.dp).fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${"%.1f".format(currentWeekMiles)} / ${"%.0f".format(goalMiles)} mi",
                        fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                        color = if (currentWeekMiles >= goalMiles) Lime else TextPrimary
                    )
                    TextButton(onClick = {
                        goalInput = goalMiles.toInt().toString()
                        showGoalDialog = true
                    }) { Text("Edit goal", fontSize = 12.sp) }
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = (currentWeekMiles / goalMiles).toFloat().coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = Lime,
                    trackColor = PanelDark2
                )
                if (currentWeekMiles >= goalMiles) {
                    Spacer(Modifier.height(8.dp))
                    Text("🎉 Goal hit for this week!", color = Lime, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Surface(
            color = PanelDark, shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, LineDark)
        ) {
            Row(
                Modifier.padding(16.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("🔥 Streak", color = TextMuted, fontSize = 12.sp)
                    Text(
                        if (streakDays == 1) "1 day" else "$streakDays days",
                        fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = ElectricBlue
                    )
                }
                if (streakDays > 0 && !daysWithRide.contains(today)) {
                    Text("Ride today to keep it going", color = TextMuted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("TOTALS", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(StatsPeriod.values().toList()) { p ->
                val selected = statsPeriod == p
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) Lime else PanelDark2,
                    modifier = Modifier.clickable {
                        statsPeriod = p
                        if (p == StatsPeriod.CUSTOM && customStartMillis == null) showStartPicker = true
                    }
                ) {
                    Text(
                        p.label, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = if (selected) BgDark else TextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }
        }

        if (statsPeriod == StatsPeriod.CUSTOM) {
            Spacer(Modifier.height(10.dp))
            val fmt = DateTimeFormatter.ofPattern("MMM d, yyyy")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = PanelDark2, shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).clickable { showStartPicker = true }
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("From", color = TextMuted, fontSize = 10.sp)
                        Text(
                            customStartMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().format(fmt) } ?: "Pick date",
                            color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(
                    color = PanelDark2, shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).clickable { showEndPicker = true }
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("To", color = TextMuted, fontSize = 10.sp)
                        Text(
                            customEndMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().format(fmt) } ?: "Pick date",
                            color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.heightIn(max = 220.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { DetailStat("Total mi", "%.1f".format(periodMiles)) }
            item { DetailStat("Activities", periodRides.size.toString()) }
            item { DetailStat("Total Time", fmtElapsed(periodDurationMs)) }
            item { DetailStat("Total Climb (ft)", periodClimbFt.toInt().toString()) }
        }

        if (byActivity.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("BY ACTIVITY", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, LineDark)) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    byActivity.forEach { (type, stats) ->
                        val (count, miles, durationMs) = stats
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${type.emoji} ${type.label}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("$count activit${if (count == 1) "y" else "ies"} · ${fmtElapsed(durationMs)}", color = TextMuted, fontSize = 11.sp)
                            }
                            Text("${"%.1f".format(miles)} mi", fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Lime)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("WEEKLY DISTANCE", fontFamily = MonoFamily, fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        Surface(color = PanelDark, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, LineDark)) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(200.dp).padding(8.dp),
                factory = { ctx -> BarChart(ctx) },
                update = { chart ->
                    val cal = Calendar.getInstance()
                    val weeks = (7 downTo 0).map { i ->
                        val c = cal.clone() as Calendar
                        c.add(Calendar.DAY_OF_YEAR, -i * 7)
                        c.set(Calendar.DAY_OF_WEEK, c.firstDayOfWeek)
                        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0)
                        c
                    }
                    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                    val labelFmt = SimpleDateFormat("MMM d", Locale.getDefault())

                    val entries = weeks.mapIndexed { idx, weekStart2 ->
                        val weekEnd = (weekStart2.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 7) }
                        val km = rides.filter {
                            try {
                                val d = fmt.parse(it.dateIso)
                                d != null && d.time >= weekStart2.timeInMillis && d.time < weekEnd.timeInMillis
                            } catch (e: Exception) { false }
                        }.sumOf { metersToMiles(it.distanceM) }
                        BarEntry(idx.toFloat(), km.toFloat())
                    }
                    val dataSet = BarDataSet(entries, "Miles").apply {
                        color = AColor.parseColor("#C6FF3D")
                        setDrawValues(false)
                    }
                    chart.data = BarData(dataSet)
                    chart.description.isEnabled = false
                    chart.legend.isEnabled = false
                    chart.xAxis.position = XAxis.XAxisPosition.BOTTOM
                    chart.xAxis.valueFormatter = com.github.mikephil.charting.formatter.IndexAxisValueFormatter(
                        weeks.map { labelFmt.format(it.time) }
                    )
                    chart.invalidate()
                }
            )
        }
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

    if (showStartPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = customStartMillis)
        DatePickerDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    customStartMillis = state.selectedDateMillis
                    showStartPicker = false
                    if (customEndMillis == null) showEndPicker = true
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }

    if (showEndPicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = customEndMillis)
        DatePickerDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    customEndMillis = state.selectedDateMillis
                    showEndPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showEndPicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }
}
