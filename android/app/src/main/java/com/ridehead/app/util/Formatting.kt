package com.ridehead.app.util

import java.text.SimpleDateFormat
import java.util.*

fun fmtElapsed(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return "%02d:%02d:%02d".format(h, m, s)
}

fun fmtDate(iso: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(iso) ?: return iso
        SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(date)
    } catch (e: Exception) { iso }
}

fun nowIso(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date())
}

fun rideDefaultName(activityType: String = "Biking"): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val period = when {
        hour < 11 -> "Morning"
        hour < 17 -> "Afternoon"
        else -> "Evening"
    }
    val noun = when (activityType) {
        "Running" -> "Run"
        "Walking" -> "Walk"
        "Boating" -> "Boat Ride"
        else -> "Ride"
    }
    return "$period $noun"
}

fun kmToMiles(km: Double) = km * 0.621371
fun metersToMiles(m: Double) = m / 1609.344
fun kmhToMph(kmh: Double) = kmh * 0.621371
fun metersToFeet(m: Double) = m * 3.28084
