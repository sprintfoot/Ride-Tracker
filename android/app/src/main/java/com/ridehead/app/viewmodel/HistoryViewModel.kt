package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.ridehead.app.data.AppDatabase
import kotlinx.coroutines.flow.Flow

class HistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val rides: Flow<List<com.ridehead.app.data.RideEntity>> = db.rideDao().observeRides()
}
