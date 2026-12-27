package com.snowtrack.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.snowtrack.app.SnowTrackApp
import com.snowtrack.app.data.db.HighlightEntity
import com.snowtrack.app.data.db.SegmentEntity
import com.snowtrack.app.data.db.SessionAggregate
import com.snowtrack.app.data.db.SessionEntity
import com.snowtrack.app.data.db.StatsAggregate
import com.snowtrack.app.data.db.TrackPointEntity
import com.snowtrack.app.util.TimeUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SnowTrackApp
    private val db = app.db
    private val emptyStats = StatsAggregate(0, 0.0, 0.0, 0.0, 0L)

    val sessions: StateFlow<List<SessionEntity>> = db.sessionDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val selectedId = MutableStateFlow<Long?>(null)

    /** A kiválasztott mérés; ha nincs kiválasztva, a legfrissebb. */
    val effectiveId: StateFlow<Long?> = combine(sessions, selectedId) { list, sel ->
        if (sel != null && list.any { it.id == sel }) sel else list.firstOrNull()?.id
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val segments: StateFlow<List<SegmentEntity>> = effectiveId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.segmentDao().observeForSession(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val highlights: StateFlow<List<HighlightEntity>> = effectiveId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.highlightDao().observeForSession(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessionStats: StateFlow<StatsAggregate> = effectiveId.flatMapLatest { id ->
        if (id == null) flowOf(emptyStats) else db.segmentDao().observeStatsForSession(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyStats)

    val seasonStats: StateFlow<StatsAggregate> = db.segmentDao().observeStatsSince(TimeUtils.seasonStart())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyStats)

    val seasonLifts: StateFlow<Int> = db.segmentDao().observeLiftCountSince(TimeUtils.seasonStart())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val seasonDays: StateFlow<Int> = db.sessionDao().observeCountSince(TimeUtils.seasonStart())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val sessionAggregates: StateFlow<List<SessionAggregate>> = db.segmentDao().observeSessionAggregates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val points = MutableStateFlow<List<TrackPointEntity>>(emptyList())
    val message = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            effectiveId.collectLatest { id ->
                if (id == null) {
                    points.value = emptyList()
                } else {
                    // Futó mérésnél 5 mp-enként frissítjük a grafikont
                    while (true) {
                        points.value = db.trackPointDao().getForSession(id)
                        val s = db.sessionDao().getById(id)
                        if (s == null || s.endTime != null) break
                        delay(5_000)
                    }
                }
            }
        }
    }

    fun select(id: Long) {
        selectedId.value = id
    }

    fun clearMessage() {
        message.value = null
    }

    fun deleteSession(id: Long) {
        viewModelScope.launch {
            db.sessionDao().delete(id)
            if (selectedId.value == id) selectedId.value = null
            message.value = "Mérés törölve"
        }
    }

    fun exportGpx(id: Long, onReady: (File) -> Unit) {
        viewModelScope.launch {
            try {
                onReady(app.gpx.export(id))
            } catch (e: Exception) {
                message.value = "GPX export sikertelen: " + (e.message ?: "ismeretlen hiba")
            }
        }
    }

    fun importGpx(uri: Uri) {
        viewModelScope.launch {
            try {
                val id = app.gpx.import(uri)
                selectedId.value = id
                message.value = "GPX importálva – a csúszások és felvonók automatikusan szétválogatva"
            } catch (e: Exception) {
                message.value = "GPX import sikertelen: " + (e.message ?: "ismeretlen hiba")
            }
        }
    }
}
