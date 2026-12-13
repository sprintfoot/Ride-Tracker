package com.ridehead.app.wear

import android.content.Context
import android.content.Intent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.ridehead.app.data.ActivityType
import com.ridehead.app.data.TrackingState
import com.ridehead.app.service.LocationTrackingService
import com.ridehead.app.util.kmhToMph
import com.ridehead.app.util.metersToMiles

/** Pushes the current ride state to any paired watch via the Wear Data Layer API. */
object PhoneWearSync {
    fun pushState(context: Context, state: TrackingState) {
        val request = PutDataMapRequest.create("/ridehead/state").apply {
            dataMap.putBoolean("isTracking", state.isTracking)
            dataMap.putBoolean("isPaused", state.isPaused)
            dataMap.putLong("elapsedMillis", state.elapsedMillis)
            dataMap.putDouble("distanceMiles", metersToMiles(state.distanceM))
            dataMap.putDouble("speedMph", kmhToMph(state.currentSpeedKmh))
            dataMap.putDouble("avgSpeedMph", kmhToMph(state.avgSpeedKmh))
            dataMap.putString("activityType", state.activityType)
            // Force a fresh, distinct update every time even if values repeat.
            dataMap.putLong("ts", System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()

        Wearable.getDataClient(context).putDataItem(request)
    }
}

/** Receives Start/Pause/Resume/Stop button presses sent from the watch and forwards
 *  them to the same LocationTrackingService the phone UI uses, so both controls
 *  drive the exact same recording session. */
class PhoneMessageListenerService : WearableListenerService() {
    override fun onMessageReceived(event: com.google.android.gms.wearable.MessageEvent) {
        val action = when (event.path) {
            "/ridehead/action/start" -> LocationTrackingService.ACTION_START
            "/ridehead/action/pause" -> LocationTrackingService.ACTION_PAUSE
            "/ridehead/action/resume" -> LocationTrackingService.ACTION_RESUME
            "/ridehead/action/stop" -> LocationTrackingService.ACTION_STOP
            else -> return
        }
        val intent = Intent(this, LocationTrackingService::class.java).apply {
            this.action = action
            if (action == LocationTrackingService.ACTION_START) {
                val activityType = String(event.data).ifBlank { ActivityType.BIKING.label }
                putExtra(LocationTrackingService.EXTRA_ACTIVITY_TYPE, activityType)
            }
        }
        startForegroundService(intent)
    }
}
