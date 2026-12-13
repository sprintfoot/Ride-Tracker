package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ridehead.app.steps.ChallengeSync
import com.ridehead.app.steps.StepBaselineStore
import com.ridehead.app.steps.StepReader
import com.ridehead.app.util.AppPrefs
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

enum class ChallengePeriod(val label: String) { DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly") }

data class PersonTotal(val deviceId: String, val displayName: String, val steps: Long)

data class ChallengeUiState(
    val isFirebaseConfigured: Boolean = false,
    val pairCode: String? = null,
    val myDeviceId: String = "",
    val myDisplayName: String = "",
    val myStepsToday: Long = 0L,
    val period: ChallengePeriod = ChallengePeriod.DAILY,
    val totals: List<PersonTotal> = emptyList()
)

private data class PeriodAndCode(val period: ChallengePeriod, val pairCode: String?)

class ChallengeViewModel(app: Application) : AndroidViewModel(app) {
    private val context = app.applicationContext

    private val periodFlow = MutableStateFlow(ChallengePeriod.DAILY)
    private val pairCodeFlow = MutableStateFlow(AppPrefs.getPairCode(context))
    private val myStepsFlow = MutableStateFlow(StepBaselineStore.getCachedTodaySteps(context))

    private val entriesFlow = combine(periodFlow, pairCodeFlow) { period, code -> PeriodAndCode(period, code) }
        .flatMapLatest { pc ->
            val code = pc.pairCode
            if (code == null) {
                flowOf(emptyList())
            } else {
                val (start, end) = rangeFor(pc.period)
                ChallengeSync.observeRange(context, code, start, end)
            }
        }

    val state: StateFlow<ChallengeUiState> = combine(
        periodFlow, pairCodeFlow, myStepsFlow, entriesFlow
    ) { period, pairCode, myStepsToday, entries ->
        val grouped = entries.groupBy { it.deviceId }
            .map { (deviceId, list) -> PersonTotal(deviceId, list.first().displayName, list.sumOf { it.steps }) }
            .sortedByDescending { it.steps }
        ChallengeUiState(
            isFirebaseConfigured = ChallengeSync.isFirebaseConfigured(context),
            pairCode = pairCode,
            myDeviceId = AppPrefs.getDeviceId(context),
            myDisplayName = AppPrefs.getDisplayName(context),
            myStepsToday = myStepsToday,
            period = period,
            totals = grouped
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChallengeUiState())

    init {
        refreshMySteps()
    }

    fun setPeriod(period: ChallengePeriod) {
        periodFlow.value = period
    }

    fun refreshMySteps() {
        viewModelScope.launch {
            val raw = StepReader.readRawCumulativeSteps(context) ?: return@launch
            val today = StepBaselineStore.applyReading(context, raw)
            myStepsFlow.value = today
            val code = pairCodeFlow.value
            if (code != null) {
                ChallengeSync.pushDailySteps(context, code, AppPrefs.getDeviceId(context), AppPrefs.getDisplayName(context), today)
            }
        }
    }

    fun createChallenge(): String {
        val code = (100000..999999).random().toString()
        AppPrefs.setPairCode(context, code)
        pairCodeFlow.value = code
        refreshMySteps()
        return code
    }

    fun joinChallenge(code: String) {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return
        AppPrefs.setPairCode(context, trimmed)
        pairCodeFlow.value = trimmed
        refreshMySteps()
    }

    fun leaveChallenge() {
        AppPrefs.setPairCode(context, null)
        pairCodeFlow.value = null
    }

    fun setDisplayName(name: String) {
        AppPrefs.setDisplayName(context, name)
        refreshMySteps()
    }

    private fun rangeFor(period: ChallengePeriod): Pair<String, String> {
        val today = LocalDate.now()
        val start = when (period) {
            ChallengePeriod.DAILY -> today
            ChallengePeriod.WEEKLY -> today.with(WeekFields.of(Locale.getDefault()).dayOfWeek(), 1)
            ChallengePeriod.MONTHLY -> today.withDayOfMonth(1)
        }
        return start.toString() to today.toString()
    }
}
