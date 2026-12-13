package com.ridehead.app.util

/**
 * Two estimation methods, used depending on what data is available:
 *
 * 1. Heart-rate based (Keytel et al., 2005) — the same formula most fitness
 *    wearables use. Needs heart rate, weight, age, and (this particular formula's
 *    limitation) a binary male/female input. Meaningfully more accurate since it
 *    reflects actual physiological effort, not just speed.
 *
 * 2. MET-based fallback — uses activity type + current speed to look up a
 *    standard "metabolic equivalent" value from published exercise research,
 *    combined with body weight. Used whenever a heart rate sensor isn't
 *    connected, or personal profile info hasn't been entered.
 */
object CalorieCalculator {

    /** Calories burned per minute, given current heart rate and personal stats. */
    fun caloriesPerMinuteFromHeartRate(hrBpm: Int, weightKg: Double, ageYears: Int, isMale: Boolean): Double {
        val raw = if (isMale) {
            (-55.0969 + (0.6309 * hrBpm) + (0.1988 * weightKg) + (0.2017 * ageYears)) / 4.184
        } else {
            (-20.4022 + (0.4472 * hrBpm) - (0.1263 * weightKg) + (0.074 * ageYears)) / 4.184
        }
        return raw.coerceAtLeast(0.0) // the formula can dip negative at very low effort; floor it
    }

    /** Approximate MET (metabolic equivalent) value for an activity at a given speed,
     *  based on the Compendium of Physical Activities — the standard reference table
     *  used across exercise science and most fitness apps. */
    fun metForActivity(activityType: String, speedKmh: Double): Double {
        val mph = speedKmh * 0.621371
        return when (activityType) {
            "Running" -> when {
                mph < 5.0 -> 8.3
                mph < 6.0 -> 9.8
                mph < 7.0 -> 11.0
                mph < 8.0 -> 11.8
                mph < 9.0 -> 12.8
                mph < 10.0 -> 14.5
                else -> 16.0
            }
            "Walking" -> when {
                mph < 2.0 -> 2.0
                mph < 3.0 -> 2.8
                mph < 3.5 -> 3.5
                mph < 4.0 -> 4.3
                mph < 4.5 -> 5.0
                else -> 6.0
            }
            "Boating" -> 3.0 // rough general estimate — varies a lot by motorized vs. paddling
            else -> when { // Biking
                mph < 10.0 -> 4.0
                mph < 12.0 -> 6.0
                mph < 14.0 -> 8.0
                mph < 16.0 -> 10.0
                mph < 20.0 -> 12.0
                else -> 15.8
            }
        }
    }

    /** Calories burned for a MET-based estimate over [deltaTimeHours] of activity. */
    fun caloriesFromMet(met: Double, weightKg: Double, deltaTimeHours: Double): Double =
        met * weightKg * deltaTimeHours
}
