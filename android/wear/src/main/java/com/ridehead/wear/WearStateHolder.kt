package com.ridehead.wear

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WearRideState(
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMillis: Long = 0L,
    val distanceMiles: Double = 0.0,
    val speedMph: Double = 0.0,
    val avgSpeedMph: Double = 0.0,
    val activityType: String = "Biking",
    val connected: Boolean = false // true once we've received at least one update from the phone
)

object WearStateHolder {
    private val _state = MutableStateFlow(WearRideState())
    val state: StateFlow<WearRideState> = _state.asStateFlow()

    fun update(newState: WearRideState) {
        _state.value = newState.copy(connected = true)
    }
}
