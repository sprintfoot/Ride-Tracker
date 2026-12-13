package com.ridehead.wear

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService

class DataListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val path = event.dataItem.uri.path ?: continue
            if (path != "/ridehead/state") continue

            val map = DataMapItem.fromDataItem(event.dataItem).dataMap
            WearStateHolder.update(
                WearRideState(
                    isTracking = map.getBoolean("isTracking", false),
                    isPaused = map.getBoolean("isPaused", false),
                    elapsedMillis = map.getLong("elapsedMillis", 0L),
                    distanceMiles = map.getDouble("distanceMiles", 0.0),
                    speedMph = map.getDouble("speedMph", 0.0),
                    avgSpeedMph = map.getDouble("avgSpeedMph", 0.0),
                    activityType = map.getString("activityType") ?: "Biking"
                )
            )
        }
    }
}
