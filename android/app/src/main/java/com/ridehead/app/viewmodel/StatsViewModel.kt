package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.RideEntity
import kotlinx.coroutines.flow.Flow

class StatsViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val rides: Flow<List<RideEntity>> = db.rideDao().observeRides()
}
