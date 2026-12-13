package com.ridehead.app.service

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.google.android.gms.location.*
import com.ridehead.app.MainActivity
import com.ridehead.app.R
import com.ridehead.app.data.*
import com.ridehead.app.navigation.LatLng
import com.ridehead.app.navigation.NavRepository
import com.ridehead.app.navigation.OrsClient
import com.ridehead.app.navigation.OrsGeocodeClient
import com.ridehead.app.navigation.RouteResult
import com.ridehead.app.navigation.distanceToPath
import com.ridehead.app.sensors.BleSensorManager
import com.ridehead.app.sensors.SensorRepository
import com.ridehead.app.util.AppPrefs
import com.ridehead.app.util.CalorieCalculator
import com.ridehead.app.util.VoiceCategory
import com.ridehead.app.util.nowIso
import com.ridehead.app.wear.PhoneWearSync
import kotlinx.coroutines.*
import java.util.Locale
import java.util.UUID

class LocationTrackingService : Service() {

    companion object {
        const val CHANNEL_ID = "ridehead_tracking"
        const val NOTIF_ID = 1001
        const val ACTION_START = "com.ridehead.app.action.START"
        const val ACTION_PAUSE = "com.ridehead.app.action.PAUSE"
        const val ACTION_RESUME = "com.ridehead.app.action.RESUME"
        const val ACTION_STOP = "com.ridehead.app.action.STOP"
        const val EXTRA_ACTIVITY_TYPE = "activityType"
        const val UTTERANCE_RIDE_ENDING = "ride_ending"
        const val AUTO_PAUSE_THRESHOLD_KMH = 1.6   // ~1 mph
        const val AUTO_RESUME_THRESHOLD_KMH = 3.2  // ~2 mph — hysteresis so it doesn't flicker right at the edge
        const val AUTO_PAUSE_STREAK_NEEDED = 4     // consecutive slow fixes (~6s at our update interval) before pausing
        const val SEGMENT_RADIUS_M = 30.0
        const val OFF_ROUTE_THRESHOLD_M = 50.0
        const val OFF_ROUTE_STREAK_NEEDED = 3
        const val MANEUVER_ANNOUNCE_RADIUS_M = 35.0
        const val PRE_ANNOUNCE_DISTANCE_M = 150.0
        const val ZONE_CHECK_INTERVAL_MS = 45000L
        const val ZONE_CHECK_MIN_DISTANCE_M = 100.0
    }

    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var audioManager: AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var locationCallback: LocationCallback? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val pendingSpeech = mutableListOf<String>()
    private var lastAnnouncedMile = 0
    private var lastMileTime = 0L
    private var bestMileSpeedMph: Double? = null
    private var currentActivityType: String = ActivityType.BIKING.label
    private val rideMileSplits = mutableListOf<Pair<Int, Double>>()
    private var pauseStartedAt = 0L
    private var pausedAccumMs = 0L
    private var clockJob: Job? = null
    // A crash inside any background task (a bad DB write, a network hiccup, anything)
    // must never take down the whole recording session — it gets logged and swallowed
    // here instead of killing the app process, which is what happened before this fix.
    private val serviceExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("RideheadService", "Caught background error (recording continues)", throwable)
    }
    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob() + serviceExceptionHandler)
    private val db by lazy { AppDatabase.get(applicationContext) }

    // auto-pause
    private var lowSpeedStreak = 0
    private var isAutoPaused = false

    // segments
    private var activeSegments: List<SegmentEntity> = emptyList()
    private val activeSegmentTimers = mutableMapOf<String, Long>()
    private val finishedSegmentsThisRide = mutableSetOf<String>()

    // navigation
    private var navPreAnnouncedStepIndex = -1
    private var offRouteStreak = 0
    private var isRerouting = false

    // named-place ("zone") auto-detection
    private var currentZoneName: String? = null
    private var currentZoneLayer: String? = null
    private var zoneEntryElapsedMs: Long = 0
    private var zoneEntryDistanceM: Double = 0.0
    private var lastZoneCheckElapsedMs: Long = 0
    private var lastZoneCheckPoint: LatLng? = null
    private var zoneCheckInProgress = false

    // BLE sensor running aggregates for this ride, sampled once per GPS tick.
    private var hrSum: Long = 0; private var hrCount: Int = 0; private var hrMax: Int = 0
    private var cadenceSum: Long = 0; private var cadenceCount: Int = 0
    private var powerSum: Long = 0; private var powerCount: Int = 0

    // Live calorie tracking
    private var totalCalories: Double = 0.0
    private var lastCalorieCalcElapsedMs: Long = 0

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                selectBestAvailableVoice()
                ttsReady = true
                pendingSpeech.forEach { speakInternal(it, null) }
                pendingSpeech.clear()
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                Handler(Looper.getMainLooper()).post {
                    releaseAudioDuck()
                    if (utteranceId == UTTERANCE_RIDE_ENDING) actuallyStopService()
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                Handler(Looper.getMainLooper()).post {
                    releaseAudioDuck()
                    if (utteranceId == UTTERANCE_RIDE_ENDING) actuallyStopService()
                }
            }
        })
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val activity = intent.getStringExtra(EXTRA_ACTIVITY_TYPE) ?: ActivityType.BIKING.label
                startTracking(activity)
            }
            ACTION_PAUSE -> pauseTracking()
            ACTION_RESUME -> resumeTracking()
            ACTION_STOP -> stopTracking()
        }
        return START_STICKY
    }

    private fun startTracking(activityType: String) {
        currentActivityType = activityType
        TrackingRepository.startNewRide(activityType)
        lastAnnouncedMile = 0
        lastMileTime = 0L
        pausedAccumMs = 0L
        bestMileSpeedMph = null
        rideMileSplits.clear()
        serviceStopped = false
        lowSpeedStreak = 0
        isAutoPaused = false
        activeSegmentTimers.clear()
        finishedSegmentsThisRide.clear()
        navPreAnnouncedStepIndex = -1
        offRouteStreak = 0
        isRerouting = false
        currentZoneName = null
        currentZoneLayer = null
        zoneEntryElapsedMs = 0
        zoneEntryDistanceM = 0.0
        lastZoneCheckElapsedMs = 0
        lastZoneCheckPoint = null
        zoneCheckInProgress = false
        hrSum = 0; hrCount = 0; hrMax = 0
        cadenceSum = 0; cadenceCount = 0
        powerSum = 0; powerCount = 0
        totalCalories = 0.0
        lastCalorieCalcElapsedMs = 0
        SensorRepository.reset()
        if (hasBluetoothConnectPermission()) {
            BleSensorManager.connectSavedSensors(applicationContext)
        }

        // Load this activity's all-time fastest-mile record, and all saved segments,
        // before we start comparing against them.
        serviceScope.launch {
            bestMileSpeedMph = db.bestMileDao().get(activityType)?.speedMph
            activeSegments = db.segmentDao().getAllOnce()
        }

        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification("Recording ${activityType.lowercase()}…", "0.00 mi"), foregroundServiceType()
        )
        speak(verbForActivity(activityType) + " starting", VoiceCategory.RIDE_START_END)
        PhoneWearSync.pushState(applicationContext, TrackingRepository.state.value)

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
            .setMinUpdateIntervalMillis(1000L)
            .build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                TrackingRepository.updateGpsStatus(true, loc.accuracy)

                var s = TrackingRepository.state.value
                if (!s.isTracking) return

                val elapsedMsForSpeedCheck = System.currentTimeMillis() - s.startWallClockMillis - pausedAccumMs
                val instantSpeedKmh = if (loc.hasSpeed()) loc.speed * 3.6
                    else estimateSpeed(s, loc, elapsedMsForSpeedCheck)

                handleAutoPause(instantSpeedKmh, s)
                s = TrackingRepository.state.value // re-read: handleAutoPause may have just changed isPaused
                if (s.isPaused) {
                    updateNotification()
                    return
                }

                val elapsedMs = System.currentTimeMillis() - s.startWallClockMillis - pausedAccumMs
                val bearing = when {
                    loc.hasBearing() -> loc.bearing
                    s.points.isNotEmpty() -> bearingBetween(s.points.last().lat, s.points.last().lng, loc.latitude, loc.longitude)
                    else -> 0f
                }

                val point = TrackPoint(
                    lat = loc.latitude,
                    lng = loc.longitude,
                    ele = if (loc.hasAltitude()) loc.altitude else null,
                    tMillis = elapsedMs,
                    speedKmh = instantSpeedKmh.coerceIn(0.0, 120.0),
                    bearing = bearing
                )
                TrackingRepository.addPoint(point)
                sampleSensors()
                updateCalories(elapsedMs, point.speedKmh)
                updateNotification()
                PhoneWearSync.pushState(applicationContext, TrackingRepository.state.value)
                checkMileAnnouncement(TrackingRepository.state.value.distanceM, elapsedMs)
                checkSegments(loc.latitude, loc.longitude, elapsedMs)
                checkNavigation(loc.latitude, loc.longitude)
                checkZoneDetection(loc.latitude, loc.longitude, elapsedMs, TrackingRepository.state.value.distanceM)
            }
        }
        fusedClient.requestLocationUpdates(request, locationCallback!!, mainLooper)

        clockJob?.cancel()
        clockJob = serviceScope.launch {
            while (isActive) {
                delay(1000)
                val s = TrackingRepository.state.value
                if (s.isTracking && !s.isPaused) {
                    val elapsed = System.currentTimeMillis() - s.startWallClockMillis - pausedAccumMs
                    TrackingRepository.tickClockOnly(elapsed)
                }
                updateNotification() // keeps the lock-screen notification's elapsed time live every second
            }
        }
    }

    /** Automatically pauses recording when you coast to a stop (red light, rest break),
     *  and automatically resumes once you start moving again — without ever touching
     *  a manual pause the person made themselves. */
    private fun handleAutoPause(speedKmh: Double, s: TrackingState) {
        if (s.isPaused && !isAutoPaused) return // a manual pause is in effect; leave it to the person to resume
        if (!s.isPaused) {
            if (speedKmh < AUTO_PAUSE_THRESHOLD_KMH) {
                lowSpeedStreak++
                if (lowSpeedStreak >= AUTO_PAUSE_STREAK_NEEDED) {
                    isAutoPaused = true
                    pauseStartedAt = System.currentTimeMillis()
                    TrackingRepository.setPaused(true, auto = true)
                    PhoneWearSync.pushState(applicationContext, TrackingRepository.state.value)
                    speak(verbForActivity(currentActivityType) + " paused", VoiceCategory.PAUSE_RESUME)
                }
            } else {
                lowSpeedStreak = 0
            }
        } else if (isAutoPaused && speedKmh >= AUTO_RESUME_THRESHOLD_KMH) {
            isAutoPaused = false
            lowSpeedStreak = 0
            if (pauseStartedAt > 0) pausedAccumMs += System.currentTimeMillis() - pauseStartedAt
            TrackingRepository.setPaused(false)
            PhoneWearSync.pushState(applicationContext, TrackingRepository.state.value)
            speak(verbForActivity(currentActivityType) + " resumed", VoiceCategory.PAUSE_RESUME)
        }
    }

    private fun checkSegments(lat: Double, lng: Double, elapsedMs: Long) {
        if (activeSegments.isEmpty()) return
        for (seg in activeSegments) {
            if (finishedSegmentsThisRide.contains(seg.id)) continue
            val distToStart = haversine(lat, lng, seg.startLat, seg.startLng)
            val timerStart = activeSegmentTimers[seg.id]

            if (timerStart == null) {
                if (distToStart <= SEGMENT_RADIUS_M) {
                    activeSegmentTimers[seg.id] = elapsedMs
                    speak("${seg.name} segment started", VoiceCategory.SEGMENT)
                }
                continue
            }

            val distToEnd = haversine(lat, lng, seg.endLat, seg.endLng)
            if (distToEnd <= SEGMENT_RADIUS_M) {
                val durationMs = elapsedMs - timerStart
                finishedSegmentsThisRide.add(seg.id)
                activeSegmentTimers.remove(seg.id)
                val rideId = TrackingRepository.state.value.rideId
                serviceScope.launch {
                    val previousBest = db.segmentDao().bestDuration(seg.id)
                    db.segmentDao().insertEffort(
                        SegmentEffortEntity(segmentId = seg.id, rideId = rideId, durationMs = durationMs, dateIso = nowIso())
                    )
                    val isRecord = previousBest == null || durationMs < previousBest
                    val text = "${seg.name} done. ${spokenDuration(durationMs)}." +
                        if (isRecord && previousBest != null) " New record!" else ""
                    withContext(Dispatchers.Main) { speak(text, VoiceCategory.SEGMENT) }
                }
            }
        }
    }

    private fun checkZoneDetection(lat: Double, lng: Double, elapsedMs: Long, cumulativeDistanceM: Double) {
        val apiKey = AppPrefs.getOrsApiKey(applicationContext) ?: return
        if (zoneCheckInProgress) return

        val sinceLastCheck = elapsedMs - lastZoneCheckElapsedMs
        val distSinceLastCheck = lastZoneCheckPoint?.let { haversine(it.lat, it.lng, lat, lng) } ?: Double.MAX_VALUE
        // Throttled by both time AND distance so a stationary or slow-moving rider
        // doesn't hammer the geocoding API — this respects the free-tier request budget.
        if (sinceLastCheck < ZONE_CHECK_INTERVAL_MS && distSinceLastCheck < ZONE_CHECK_MIN_DISTANCE_M) return

        lastZoneCheckElapsedMs = elapsedMs
        lastZoneCheckPoint = LatLng(lat, lng)
        zoneCheckInProgress = true

        serviceScope.launch {
            val result = OrsGeocodeClient.reverseGeocode(apiKey, LatLng(lat, lng))
            withContext(Dispatchers.Main) {
                zoneCheckInProgress = false
                val newZoneName = result?.name
                val newZoneLayer = result?.layer
                if (newZoneName != currentZoneName) {
                    val prevZone = currentZoneName
                    val prevCategory = categoryForLayer(currentZoneLayer)
                    if (prevZone != null) {
                        val durationMs = elapsedMs - zoneEntryElapsedMs
                        val distM = cumulativeDistanceM - zoneEntryDistanceM
                        // Ignore trivial/noisy passes (e.g. briefly clipping a zone's edge).
                        if (durationMs > 5000 && distM > 20) {
                            saveZoneVisit(prevZone, durationMs, distM, category = prevCategory, announceOnDone = true)
                        }
                    }
                    currentZoneName = newZoneName
                    currentZoneLayer = newZoneLayer
                    zoneEntryElapsedMs = elapsedMs
                    zoneEntryDistanceM = cumulativeDistanceM
                    if (newZoneName != null) {
                        speak("Entering $newZoneName", categoryForLayer(newZoneLayer))
                    }
                }
            }
        }
    }

    /** Streets/avenues/drives get their own toggle (VoiceCategory.STREET) separate
     *  from trails, parks, and neighborhoods (VoiceCategory.ZONE) — someone may want
     *  one kind of announcement on and the other off. */
    private fun categoryForLayer(layer: String?): VoiceCategory =
        if (layer == "street") VoiceCategory.STREET else VoiceCategory.ZONE

    private fun saveZoneVisit(zoneName: String, durationMs: Long, distanceM: Double, category: VoiceCategory, announceOnDone: Boolean) {
        val durationH = durationMs / 3_600_000.0
        val avgMph = if (durationH > 0) (distanceM / 1609.344) / durationH else 0.0
        val rideId = TrackingRepository.state.value.rideId
        serviceScope.launch {
            db.zoneDao().insertRideZone(
                RideZoneEntity(rideId = rideId, zoneName = zoneName, durationMs = durationMs, distanceM = distanceM, avgSpeedMph = avgMph, dateIso = nowIso())
            )
            val previousBest = db.zoneDao().getBestZone(zoneName)
            val isRecord = previousBest == null || avgMph > previousBest.avgSpeedMph
            if (isRecord) {
                db.zoneDao().setBestZone(BestZoneEntity(zoneName = zoneName, avgSpeedMph = avgMph, rideId = rideId, dateIso = nowIso()))
            }
            if (announceOnDone) {
                withContext(Dispatchers.Main) {
                    when {
                        isRecord && previousBest != null ->
                            speak("New personal best through $zoneName! ${"%.1f".format(avgMph)} miles per hour.", category)
                        previousBest != null ->
                            speak("Through $zoneName. ${"%.1f".format(avgMph)} miles per hour. Best there is ${"%.1f".format(previousBest.avgSpeedMph)}.", category)
                        // First-ever visit to this zone: no history to compare against,
                        // so skip extra commentary beyond the earlier "Entering" announcement.
                    }
                }
            }
        }
    }

    private fun checkNavigation(lat: Double, lng: Double) {
        val nav = NavRepository.state.value
        if (!nav.isNavigating || nav.isRerouting) return
        val steps = nav.steps
        if (steps.isEmpty()) return

        val current = LatLng(lat, lng)

        // Off-route detection & rerouting
        val distFromRoute = distanceToPath(current, nav.routeGeometry)
        if (distFromRoute > OFF_ROUTE_THRESHOLD_M) {
            offRouteStreak++
            if (offRouteStreak >= OFF_ROUTE_STREAK_NEEDED && !isRerouting) {
                triggerReroute(current, nav)
            }
        } else {
            offRouteStreak = 0
        }
        if (isRerouting) return

        // Step advancement / announcements
        val nextIdx = nav.currentStepIndex + 1
        if (nextIdx >= steps.size) return // already on the final (arrival) step
        val nextStep = steps[nextIdx]
        val distToNext = haversine(lat, lng, nextStep.location.lat, nextStep.location.lng)

        if (navPreAnnouncedStepIndex != nextIdx && distToNext <= PRE_ANNOUNCE_DISTANCE_M && distToNext > MANEUVER_ANNOUNCE_RADIUS_M) {
            navPreAnnouncedStepIndex = nextIdx
            speak("In ${feetPhrase(distToNext)}, ${lowerFirstChar(nextStep.instruction)}", VoiceCategory.NAVIGATION)
        }

        if (distToNext <= MANEUVER_ANNOUNCE_RADIUS_M) {
            val isArrival = nextIdx == steps.size - 1
            speak(if (isArrival) "You have arrived at ${nav.destinationName}" else nextStep.instruction, VoiceCategory.NAVIGATION)
            val remaining = steps.drop(nextIdx + 1).sumOf { it.distanceM }
            NavRepository.advanceStep(nextIdx, remaining)
            navPreAnnouncedStepIndex = -1
            if (isArrival) NavRepository.stop()
        }
    }

    private fun triggerReroute(from: LatLng, nav: com.ridehead.app.navigation.NavUiState) {
        val destination = nav.destination ?: return
        val apiKey = AppPrefs.getOrsApiKey(applicationContext) ?: return
        isRerouting = true
        NavRepository.setRerouting(true)
        offRouteStreak = 0
        speak("Recalculating route", VoiceCategory.NAVIGATION)
        serviceScope.launch {
            val profile = profileForActivity(currentActivityType)
            val result = OrsClient.getRoute(apiKey, profile, from, destination)
            withContext(Dispatchers.Main) {
                isRerouting = false
                when (result) {
                    is RouteResult.Success -> {
                        navPreAnnouncedStepIndex = -1
                        NavRepository.replaceRoute(result.route)
                    }
                    is RouteResult.Error -> {
                        NavRepository.setRerouting(false)
                        NavRepository.setError(result.message)
                    }
                }
            }
        }
    }

    private fun profileForActivity(activityType: String): String = when (activityType) {
        ActivityType.WALKING.label, ActivityType.RUNNING.label -> "foot-walking"
        ActivityType.BOATING.label -> "driving-car" // no marine profile available; closest fallback
        else -> "cycling-regular"
    }

    private fun feetPhrase(meters: Double): String {
        val feet = (meters * 3.28084).toInt()
        return if (feet >= 528) "${"%.1f".format(feet / 5280.0)} miles" else "$feet feet"
    }

    private fun lowerFirstChar(s: String): String = if (s.isEmpty()) s else s[0].lowercaseChar() + s.substring(1)

    /** Samples whatever BLE sensors are currently reporting, once per GPS tick, and
     *  rolls them into running averages for this ride. GPS stays the sole source of
     *  truth for speed/distance/mile records — sensor speed is shown as extra info
     *  only, never blended into those calculations. */
    /** Uses the heart-rate-based formula (more accurate) when a heart rate sensor
     *  is connected and a full profile (weight, age, gender) is set; otherwise
     *  falls back to a speed/activity-based estimate that only needs weight
     *  (using an average adult weight if even that isn't set). */
    private fun updateCalories(elapsedMs: Long, currentSpeedKmh: Double) {
        val deltaMs = elapsedMs - lastCalorieCalcElapsedMs
        if (deltaMs <= 0) return
        lastCalorieCalcElapsedMs = elapsedMs
        val deltaTimeHours = deltaMs / 3_600_000.0

        val weightKg = AppPrefs.getWeightLb(applicationContext)?.let { it * 0.453592 } ?: 70.0 // default average adult weight
        val age = AppPrefs.getAgeYears(applicationContext)
        val gender = AppPrefs.getGender(applicationContext)
        val hr = SensorRepository.state.value.heartRateBpm

        val caloriesThisTick = if (hr != null && age != null && (gender == "Male" || gender == "Female")) {
            val ratePerMinute = CalorieCalculator.caloriesPerMinuteFromHeartRate(hr, weightKg, age, gender == "Male")
            ratePerMinute * (deltaMs / 60000.0)
        } else {
            val met = CalorieCalculator.metForActivity(currentActivityType, currentSpeedKmh)
            CalorieCalculator.caloriesFromMet(met, weightKg, deltaTimeHours)
        }

        totalCalories += caloriesThisTick
        TrackingRepository.updateCalories(totalCalories)
    }

    private fun sampleSensors() {
        val s = SensorRepository.state.value
        s.heartRateBpm?.let { bpm ->
            hrSum += bpm; hrCount++
            if (bpm > hrMax) hrMax = bpm
        }
        s.cadenceRpm?.let { rpm -> cadenceSum += rpm; cadenceCount++ }
        s.powerWatts?.let { w -> powerSum += w; powerCount++ }

        TrackingRepository.updateSensorAverages(
            avgHr = if (hrCount > 0) (hrSum / hrCount).toInt() else null,
            maxHr = if (hrCount > 0) hrMax else null,
            avgCadence = if (cadenceCount > 0) (cadenceSum / cadenceCount).toInt() else null,
            avgPower = if (powerCount > 0) (powerSum / powerCount).toInt() else null
        )
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true // BLUETOOTH/BLUETOOTH_ADMIN are normal (install-time) permissions pre-Android 12
        }
    }

    private fun verbForActivity(activityType: String) = when (activityType) {
        ActivityType.RUNNING.label -> "Run"
        ActivityType.WALKING.label -> "Walk"
        ActivityType.BOATING.label -> "Boat ride"
        else -> "Ride"
    }

    private fun estimateSpeed(s: TrackingState, loc: android.location.Location, elapsedMs: Long): Double {
        val last = s.points.lastOrNull() ?: return 0.0
        val d = haversine(last.lat, last.lng, loc.latitude, loc.longitude)
        val dtS = (elapsedMs - last.tMillis) / 1000.0
        return if (dtS > 0) (d / dtS) * 3.6 else last.speedKmh
    }

    private fun pauseTracking() {
        pauseStartedAt = System.currentTimeMillis()
        isAutoPaused = false
        TrackingRepository.setPaused(true, auto = false)
        updateNotification()
        PhoneWearSync.pushState(applicationContext, TrackingRepository.state.value)
        speak(verbForActivity(currentActivityType) + " paused", VoiceCategory.PAUSE_RESUME)
    }

    private fun resumeTracking() {
        if (pauseStartedAt > 0) pausedAccumMs += System.currentTimeMillis() - pauseStartedAt
        lowSpeedStreak = 0
        isAutoPaused = false
        TrackingRepository.setPaused(false)
        updateNotification()
        PhoneWearSync.pushState(applicationContext, TrackingRepository.state.value)
        speak(verbForActivity(currentActivityType) + " resumed", VoiceCategory.PAUSE_RESUME)
    }

    private fun stopTracking() {
        locationCallback?.let { fusedClient.removeLocationUpdates(it) }
        clockJob?.cancel()
        NavRepository.stop()
        BleSensorManager.disconnectAll()
        val finalState = TrackingRepository.state.value
        PhoneWearSync.pushState(applicationContext, finalState.copy(isTracking = false))

        // Close out whatever named zone the ride ended inside, if any — saved silently
        // (no voice) so it doesn't talk over the "Ride ending" summary below.
        currentZoneName?.let { zone ->
            val durationMs = finalState.elapsedMillis - zoneEntryElapsedMs
            val distM = finalState.distanceM - zoneEntryDistanceM
            if (durationMs > 5000 && distM > 20) {
                saveZoneVisit(zone, durationMs, distM, category = categoryForLayer(currentZoneLayer), announceOnDone = false)
            }
            currentZoneName = null
            currentZoneLayer = null
        }

        if (AppPrefs.isVoiceEnabled(applicationContext, VoiceCategory.RIDE_START_END)) {
            // QUEUE_FLUSH guarantees this plays immediately even if a previous
            // utterance is still (or stuck) in the queue, rather than silently
            // waiting behind it forever. The ride summary is folded into this same
            // utterance (rather than spoken separately) so the app doesn't shut
            // the recording down until the whole thing has actually finished playing.
            speakInternal(buildRideEndSummary(finalState), UTTERANCE_RIDE_ENDING)
            // Safety net in case the utterance-complete callback never fires for any reason.
            Handler(Looper.getMainLooper()).postDelayed({ actuallyStopService() }, 12000)
        } else {
            actuallyStopService()
        }
    }

    private fun buildRideEndSummary(s: TrackingState): String {
        val verb = verbForActivity(currentActivityType)
        if (s.points.size < 2) return "$verb ending."

        val miles = s.distanceM / 1609.344
        val durationS = s.elapsedMillis / 1000.0
        val avgMph = if (durationS > 0) miles / (durationS / 3600.0) else 0.0
        val elevFt = s.elevGainM * 3.28084

        var summary = "$verb ending. You went ${"%.2f".format(miles)} miles in ${spokenDuration(s.elapsedMillis)}, " +
            "averaging ${"%.1f".format(avgMph)} miles per hour"
        summary += if (elevFt >= 10) ", with ${elevFt.toInt()} feet of elevation gain." else "."
        return summary
    }

    private var serviceStopped = false
    private fun actuallyStopService() {
        if (serviceStopped) return
        serviceStopped = true
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun checkMileAnnouncement(distM: Double, elapsedMs: Long) {
        val miles = distM / 1609.344
        val mileMark = miles.toInt()
        if (mileMark >= 1 && mileMark > lastAnnouncedMile) {
            lastAnnouncedMile = mileMark
            val splitMs = elapsedMs - lastMileTime
            lastMileTime = elapsedMs
            val splitSpeedMph = if (splitMs > 0) 1.0 / (splitMs / 3_600_000.0) else 0.0
            rideMileSplits.add(mileMark to splitSpeedMph)

            val elapsedH = (elapsedMs / 1000.0) / 3600.0
            val avgMph = if (elapsedH > 0) miles / elapsedH else 0.0
            val label = if (mileMark == 1) "1 mile" else "$mileMark miles"

            var text = "$label. Total time ${spokenDuration(elapsedMs)}. Average speed ${"%.1f".format(avgMph)} miles per hour. " +
                "This mile's pace: ${"%.1f".format(splitSpeedMph)} miles per hour."
            val prevBest = bestMileSpeedMph
            if (prevBest == null || splitSpeedMph > prevBest) {
                if (prevBest != null) {
                    text += " New fastest mile ever for ${currentActivityType.lowercase()}! Previous best was ${"%.1f".format(prevBest)} miles per hour."
                }
                bestMileSpeedMph = splitSpeedMph
            }
            speak(text, VoiceCategory.MILE)
        }
    }

    private fun spokenDuration(ms: Long): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        val parts = mutableListOf<String>()
        if (h > 0) parts.add("$h ${if (h == 1L) "hour" else "hours"}")
        if (m > 0 || h > 0) parts.add("$m ${if (m == 1L) "minute" else "minutes"}")
        parts.add("$s ${if (s == 1L) "second" else "seconds"}")
        return parts.joinToString(" ")
    }

    // --- speech + audio ducking ---
    /** Android's TTS engine (usually Google's) can have several installed voices per
     *  language of very different quality — everything from the old robotic default
     *  up to natural-sounding network-trained voices. This picks the best one available
     *  instead of leaving it on whatever the system default happens to be. */
    private fun selectBestAvailableVoice() {
        val engine = tts ?: return
        try {
            val candidates = engine.voices
                ?.filter { it.locale.language == "en" && !it.isNetworkConnectionRequired }
                ?: return
            val best = candidates.maxByOrNull { it.quality }
            if (best != null && best.quality > (engine.voice?.quality ?: 0)) {
                engine.voice = best
            }
        } catch (e: Exception) {
            // If voice enumeration isn't supported on this device/engine, just keep the default.
        }
    }

    private fun speak(text: String, category: VoiceCategory) {
        if (!AppPrefs.isVoiceEnabled(applicationContext, category)) return
        if (!ttsReady) {
            pendingSpeech.add(text)
            return
        }
        speakInternal(text, null)
    }

    private fun speakInternal(text: String, utteranceId: String?) {
        requestAudioDuck()
        val id = utteranceId ?: "u_${UUID.randomUUID()}"
        val bundle = Bundle().apply { putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC) }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, bundle, id)
    }

    /** Temporarily lowers other apps' audio (podcasts, music) and makes sure our own
     *  announcement plays loudly, then restores everything once speech finishes. */
    private fun requestAudioDuck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest == null) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .build()
            }
            audioFocusRequest?.let { audioManager.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
    }

    private fun releaseAudioDuck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }

    // --- notification plumbing ---
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Ride tracking", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live stats while a ride is being recorded"
                // Ensures the full notification content (not a "hidden — swipe to see" placeholder)
                // shows on the lock screen, even with a secure lock screen enabled.
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, bigText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(bigText.substringBefore("\n")) // collapsed one-line summary
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText)) // full stats when expanded / on lock screen
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun updateNotification() {
        val s = TrackingRepository.state.value
        val miles = s.distanceM / 1609.344
        val status = when {
            s.isAutoPaused -> "Auto-paused"
            s.isPaused -> "Paused"
            else -> "Recording"
        }
        val title = "$status ${currentActivityType.lowercase()}"
        val bigText = buildString {
            append("⏱ ${fmtElapsedForNotification(s.elapsedMillis)}\n")
            append("📍 ${"%.2f".format(miles)} mi\n")
            append("⚡ ${"%.1f".format(s.currentSpeedKmh * 0.621371)} mph now · ${"%.1f".format(s.avgSpeedKmh * 0.621371)} mph avg")
            if (NavRepository.state.value.isNavigating) {
                append("\n🧭 ${NavRepository.state.value.destinationName}")
            }
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIF_ID, buildNotification(title, bigText))
    }

    private fun fmtElapsedForNotification(ms: Long): String {
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val sec = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    private fun foregroundServiceType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        releaseAudioDuck()
        tts?.shutdown()
        serviceScope.cancel()
    }
}
