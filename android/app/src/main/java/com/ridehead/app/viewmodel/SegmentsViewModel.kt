package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.SegmentWithStats
import kotlinx.coroutines.flow.Flow

class SegmentsViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val segments: Flow<List<SegmentWithStats>> = db.segmentDao().observeSegmentsWithStats()
}
