package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.RideZoneEntity
import kotlinx.coroutines.flow.Flow

class AreaDetailViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    fun visitsFor(zoneName: String): Flow<List<RideZoneEntity>> = db.zoneDao().observeVisitsForZone(zoneName)
}
