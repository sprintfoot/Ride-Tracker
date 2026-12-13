package com.ridehead.app.steps

import android.content.Context
import java.time.LocalDate

/**
 * The phone's step sensor reports a raw count of steps since the device last rebooted —
 * not "steps today." To get a daily total we track our own baseline and handle two edge
 * cases: (1) a new calendar day starting, and (2) the phone rebooting mid-day, which resets
 * the raw sensor back toward zero and would otherwise make steps look negative.
 */
object StepBaselineStore {
    private const val PREFS = "ridehead_steps"
    private const val KEY_BASELINE_RAW = "baseline_raw"
    private const val KEY_BASELINE_DATE = "baseline_date"
    private const val KEY_STEPS_BEFORE_REBOOT_TODAY = "steps_before_reboot_today"
    private const val KEY_LAST_RAW = "last_raw"
    private const val KEY_TODAY_STEPS_CACHE = "today_steps_cache"

    /** Feed a fresh raw sensor reading in; returns today's step count so far. */
    fun applyReading(context: Context, rawCumulative: Long): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        val baselineDate = prefs.getString(KEY_BASELINE_DATE, null)

        var baselineRaw = prefs.getLong(KEY_BASELINE_RAW, rawCumulative)
        var stepsBeforeReboot = prefs.getLong(KEY_STEPS_BEFORE_REBOOT_TODAY, 0L)
        val lastRaw = prefs.getLong(KEY_LAST_RAW, rawCumulative)

        if (baselineDate != today) {
            // A new day started: today's count restarts from whatever the sensor reads right now.
            baselineRaw = rawCumulative
            stepsBeforeReboot = 0L
        } else if (rawCumulative < lastRaw) {
            // The raw value went backwards since our last reading — the phone rebooted.
            // Preserve whatever we'd already counted today, then restart the baseline from here.
            stepsBeforeReboot += (lastRaw - baselineRaw).coerceAtLeast(0L)
            baselineRaw = rawCumulative
        }

        val todaySteps = stepsBeforeReboot + (rawCumulative - baselineRaw).coerceAtLeast(0L)

        prefs.edit()
            .putLong(KEY_BASELINE_RAW, baselineRaw)
            .putString(KEY_BASELINE_DATE, today)
            .putLong(KEY_STEPS_BEFORE_REBOOT_TODAY, stepsBeforeReboot)
            .putLong(KEY_LAST_RAW, rawCumulative)
            .putLong(KEY_TODAY_STEPS_CACHE, todaySteps)
            .apply()

        return todaySteps
    }

    /** Last computed value without needing a fresh sensor reading (for instant UI display). */
    fun getCachedTodaySteps(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        val baselineDate = prefs.getString(KEY_BASELINE_DATE, null)
        return if (baselineDate == today) prefs.getLong(KEY_TODAY_STEPS_CACHE, 0L) else 0L
    }
}
