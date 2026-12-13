package com.ridehead.app.sensors

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SensorConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

data class SensorState(
    val heartRateBpm: Int? = null,
    val heartRateConnection: SensorConnectionState = SensorConnectionState.DISCONNECTED,
    val cadenceRpm: Int? = null,
    val sensorSpeedKmh: Double? = null,
    val speedCadenceConnection: SensorConnectionState = SensorConnectionState.DISCONNECTED,
    val powerWatts: Int? = null,
    val powerConnection: SensorConnectionState = SensorConnectionState.DISCONNECTED
)

object SensorRepository {
    private val _state = MutableStateFlow(SensorState())
    val state: StateFlow<SensorState> = _state.asStateFlow()

    fun updateHeartRate(bpm: Int?) {
        _state.value = _state.value.copy(heartRateBpm = bpm)
    }

    fun updateHeartRateConnection(connection: SensorConnectionState) {
        _state.value = _state.value.copy(heartRateConnection = connection, heartRateBpm = if (connection == SensorConnectionState.CONNECTED) _state.value.heartRateBpm else null)
    }

    fun updateSpeedCadence(cadenceRpm: Int?, speedKmh: Double?) {
        _state.value = _state.value.copy(cadenceRpm = cadenceRpm, sensorSpeedKmh = speedKmh)
    }

    fun updateSpeedCadenceConnection(connection: SensorConnectionState) {
        _state.value = _state.value.copy(
            speedCadenceConnection = connection,
            cadenceRpm = if (connection == SensorConnectionState.CONNECTED) _state.value.cadenceRpm else null,
            sensorSpeedKmh = if (connection == SensorConnectionState.CONNECTED) _state.value.sensorSpeedKmh else null
        )
    }

    fun updatePower(watts: Int?) {
        _state.value = _state.value.copy(powerWatts = watts)
    }

    fun updatePowerConnection(connection: SensorConnectionState) {
        _state.value = _state.value.copy(powerConnection = connection, powerWatts = if (connection == SensorConnectionState.CONNECTED) _state.value.powerWatts else null)
    }

    fun reset() {
        _state.value = SensorState()
    }
}
