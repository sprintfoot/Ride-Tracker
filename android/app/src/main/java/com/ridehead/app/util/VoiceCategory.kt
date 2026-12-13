package com.ridehead.app.util

enum class VoiceCategory(val prefKey: String, val label: String, val description: String) {
    RIDE_START_END(
        "voice_ride_start_end", "Ride start & end",
        "\"Begin biking\" / \"Ride ending\" with your final stats"
    ),
    MILE(
        "voice_mile", "Mile splits & records",
        "Distance, time, and pace at each mile — plus \"fastest mile ever\" callouts"
    ),
    PAUSE_RESUME(
        "voice_pause_resume", "Pause & resume",
        "\"Ride paused\" / \"Ride resumed\", including automatic pausing at stops"
    ),
    SEGMENT(
        "voice_segment", "Segments",
        "Announcements when you start or finish a marked segment"
    ),
    ZONE(
        "voice_zone", "Trails, parks & neighborhoods",
        "\"Entering [trail/park/neighborhood name]\" and your pace through it"
    ),
    STREET(
        "voice_street", "Streets & roads",
        "\"Entering [street/avenue/drive name]\" as you pass from one road onto another"
    ),
    NAVIGATION(
        "voice_navigation", "Turn-by-turn directions",
        "Upcoming turns and \"recalculating route\" while navigating"
    )
}
