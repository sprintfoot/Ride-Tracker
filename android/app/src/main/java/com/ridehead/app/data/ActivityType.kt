package com.ridehead.app.data

enum class ActivityType(val label: String, val emoji: String) {
    BIKING("Biking", "🚴"),
    RUNNING("Running", "🏃"),
    WALKING("Walking", "🚶"),
    BOATING("Boating", "🚤");

    companion object {
        fun fromLabel(label: String?): ActivityType =
            values().find { it.label == label } ?: BIKING
    }
}
