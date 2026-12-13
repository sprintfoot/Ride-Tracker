package com.ridehead.app.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NavUiState(
    val isNavigating: Boolean = false,
    val destinationName: String = "",
    val destination: LatLng? = null,
    val routeGeometry: List<LatLng> = emptyList(),
    val steps: List<NavStep> = emptyList(),
    val currentStepIndex: Int = 0,
    val distanceRemainingM: Double = 0.0,
    val isRerouting: Boolean = false,
    val errorMessage: String? = null
)

object NavRepository {
    private val _state = MutableStateFlow(NavUiState())
    val state: StateFlow<NavUiState> = _state.asStateFlow()

    fun start(destinationName: String, destination: LatLng, route: NavRoute) {
        _state.value = NavUiState(
            isNavigating = true,
            destinationName = destinationName,
            destination = destination,
            routeGeometry = route.geometry,
            steps = route.steps,
            currentStepIndex = 0,
            distanceRemainingM = route.totalDistanceM,
            isRerouting = false
        )
    }

    fun advanceStep(newIndex: Int, distanceRemainingM: Double) {
        val s = _state.value
        if (!s.isNavigating) return
        _state.value = s.copy(currentStepIndex = newIndex, distanceRemainingM = distanceRemainingM)
    }

    fun setRerouting(rerouting: Boolean) {
        _state.value = _state.value.copy(isRerouting = rerouting)
    }

    fun replaceRoute(route: NavRoute) {
        val s = _state.value
        if (!s.isNavigating) return
        _state.value = s.copy(
            routeGeometry = route.geometry,
            steps = route.steps,
            currentStepIndex = 0,
            distanceRemainingM = route.totalDistanceM,
            isRerouting = false
        )
    }

    fun setError(message: String?) {
        _state.value = _state.value.copy(errorMessage = message)
    }

    fun stop() {
        _state.value = NavUiState()
    }
}
