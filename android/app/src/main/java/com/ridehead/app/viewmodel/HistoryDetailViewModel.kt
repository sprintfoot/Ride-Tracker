package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.RideEntity
import com.ridehead.app.data.RidePointEntity
import com.ridehead.app.data.RideZoneEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class HistoryDetailViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)

    private val _ride = MutableStateFlow<RideEntity?>(null)
    val ride: StateFlow<RideEntity?> = _ride

    private val _points = MutableStateFlow<List<RidePointEntity>>(emptyList())
    val points: StateFlow<List<RidePointEntity>> = _points

    private val _zones = MutableStateFlow<List<RideZoneEntity>>(emptyList())
    val zones: StateFlow<List<RideZoneEntity>> = _zones

    private var loadedId: String? = null

    fun load(rideId: String) {
        if (loadedId == rideId) return
        loadedId = rideId
        viewModelScope.launch {
            _ride.value = db.rideDao().getRide(rideId)
            _points.value = db.rideDao().getPoints(rideId)
            _zones.value = db.zoneDao().getZonesForRide(rideId)
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = loadedId ?: return
        viewModelScope.launch {
            db.rideDao().deleteRide(id)
            onDone()
        }
    }
}
