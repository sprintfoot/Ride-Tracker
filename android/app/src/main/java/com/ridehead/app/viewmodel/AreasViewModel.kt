package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.ZoneWithStats
import kotlinx.coroutines.flow.Flow

class AreasViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val zones: Flow<List<ZoneWithStats>> = db.zoneDao().observeZonesWithStats()
}
