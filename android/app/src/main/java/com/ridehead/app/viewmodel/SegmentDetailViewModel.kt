package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ridehead.app.data.AppDatabase
import com.ridehead.app.data.SegmentEffortEntity
import com.ridehead.app.data.SegmentEntity
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class SegmentDetailViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)

    private val _segment = MutableStateFlow<SegmentEntity?>(null)
    val segment: StateFlow<SegmentEntity?> = _segment

    private val segmentIdFlow = MutableStateFlow<String?>(null)

    val efforts: Flow<List<SegmentEffortEntity>> = segmentIdFlow.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.segmentDao().observeEfforts(id)
    }

    private var loadedId: String? = null

    fun load(id: String) {
        if (loadedId == id) return
        loadedId = id
        segmentIdFlow.value = id
        viewModelScope.launch {
            _segment.value = db.segmentDao().getSegment(id)
        }
    }
}
