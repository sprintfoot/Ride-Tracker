package com.ridehead.app.util

import android.content.Context

object AppPrefs {
    private const val PREFS_NAME = "ridehead_prefs"
    private const val KEY_WEEKLY_GOAL_MILES = "weekly_goal_miles"
    private const val DEFAULT_GOAL_MILES = 20f
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_PAIR_CODE = "pair_code"
    private const val KEY_ORS_API_KEY = "ors_api_key"

    fun getWeeklyGoalMiles(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getFloat(KEY_WEEKLY_GOAL_MILES, DEFAULT_GOAL_MILES)
    }

    fun setWeeklyGoalMiles(context: Context, miles: Float) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_WEEKLY_GOAL_MILES, miles).apply()
    }

    /** A stable random ID for this phone, generated once, used to tell the two
     *  participants' step data apart in the shared challenge. */
    fun getDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (existing != null) return existing
        val fresh = java.util.UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, fresh).apply()
        return fresh
    }

    fun getDisplayName(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_DISPLAY_NAME, null) ?: android.os.Build.MODEL ?: "Player"
    }

    fun setDisplayName(context: Context, name: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_DISPLAY_NAME, name).apply()
    }

    fun getPairCode(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_PAIR_CODE, null)
    }

    fun setPairCode(context: Context, code: String?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PAIR_CODE, code).apply()
    }

    fun getOrsApiKey(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ORS_API_KEY, null)
    }

    fun setOrsApiKey(context: Context, key: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ORS_API_KEY, key).apply()
    }

    private const val KEY_VOICE_MASTER = "voice_master_enabled"

    /** The single top-level "voice announcements" switch — off means silent
     *  regardless of what the individual category toggles say. */
    fun isVoiceMasterEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_VOICE_MASTER, true)
    }

    fun setVoiceMasterEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_VOICE_MASTER, enabled).apply()
    }

    fun isVoiceCategoryEnabled(context: Context, category: VoiceCategory): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(category.prefKey, true)
    }

    fun setVoiceCategoryEnabled(context: Context, category: VoiceCategory, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(category.prefKey, enabled).apply()
    }

    /** What the service actually checks before speaking anything: both the
     *  master switch AND that specific category must be on. */
    fun isVoiceEnabled(context: Context, category: VoiceCategory): Boolean =
        isVoiceMasterEnabled(context) && isVoiceCategoryEnabled(context, category)

    private const val KEY_WHEEL_CIRCUMFERENCE_MM = "wheel_circumference_mm"
    private const val DEFAULT_WHEEL_CIRCUMFERENCE_MM = 2105.0 // typical 700x25c road bike wheel

    fun getWheelCircumferenceMm(context: Context): Double {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getFloat(KEY_WHEEL_CIRCUMFERENCE_MM, DEFAULT_WHEEL_CIRCUMFERENCE_MM.toFloat()).toDouble()
    }

    fun setWheelCircumferenceMm(context: Context, mm: Double) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_WHEEL_CIRCUMFERENCE_MM, mm.toFloat()).apply()
    }

    private fun sensorKey(type: com.ridehead.app.sensors.SensorType) = "sensor_address_${type.name}"

    fun getSensorAddress(context: Context, type: com.ridehead.app.sensors.SensorType): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(sensorKey(type), null)
    }

    fun setSensorAddress(context: Context, type: com.ridehead.app.sensors.SensorType, address: String?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(sensorKey(type), address).apply()
    }

    fun getSensorName(context: Context, type: com.ridehead.app.sensors.SensorType): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("${sensorKey(type)}_name", null)
    }

    fun setSensorName(context: Context, type: com.ridehead.app.sensors.SensorType, name: String?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("${sensorKey(type)}_name", name).apply()
    }

    // --- Personal profile (used only for calorie estimation, kept purely local) ---
    private const val KEY_WEIGHT_LB = "profile_weight_lb"
    private const val KEY_AGE_YEARS = "profile_age_years"
    private const val KEY_GENDER = "profile_gender"

    fun getWeightLb(context: Context): Float? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val v = prefs.getFloat(KEY_WEIGHT_LB, -1f)
        return if (v < 0) null else v
    }

    fun setWeightLb(context: Context, lb: Float) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putFloat(KEY_WEIGHT_LB, lb).apply()
    }

    fun getAgeYears(context: Context): Int? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val v = prefs.getInt(KEY_AGE_YEARS, -1)
        return if (v < 0) null else v
    }

    fun setAgeYears(context: Context, age: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_AGE_YEARS, age).apply()
    }

    /** "Male", "Female", or null (not set / prefer not to say). The more precise
     *  heart-rate-based calorie formula requires one of the two binary values —
     *  leaving this unset just means the MET-based estimate is used instead,
     *  which needs no gender at all. */
    fun getGender(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_GENDER, null)
    }

    fun setGender(context: Context, gender: String?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_GENDER, gender).apply()
    }

    // --- Milestone recap notifications: tracks which periods have already been sent
    // so a monthly/quarterly/half-year/yearly recap never fires twice for the same period. ---
    fun isMilestoneSent(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("milestone_sent_$key", false)
    }

    fun markMilestoneSent(context: Context, key: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("milestone_sent_$key", true).apply()
    }
}
