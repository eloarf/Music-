package com.example.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.AnalyticsTimeUtils
import com.example.analytics.ComparisonPreset
import com.example.analytics.ComparisonResult
import com.example.analytics.DeepListeningReport
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReport
import com.example.core.AppContainer
import com.example.data.model.ListeningStatsSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.TimeZone

enum class StatsWindow(val label: String, val days: Int?) {
    SEVEN_DAYS("7 Days", 7),
    THIRTY_DAYS("30 Days", 30),
    ALL_TIME("All Time", null)
}

class AnalyticsViewModel(private val container: AppContainer) : ViewModel() {

    private val _selectedWindow = MutableStateFlow(StatsWindow.SEVEN_DAYS)
    val selectedWindow: StateFlow<StatsWindow> = _selectedWindow.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val statsState: StateFlow<ListeningStatsSummary> = _selectedWindow
        .flatMapLatest { window -> container.analyticsRepository.observeStats(window.days) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ListeningStatsSummary()
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val deepReportState: StateFlow<DeepListeningReport> = _selectedWindow
        .flatMapLatest { window -> container.analyticsRepository.observeDeepReport(window.days) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DeepListeningReport()
        )

    private val _selectedComparisonPreset = MutableStateFlow(ComparisonPreset.THIS_WEEK_VS_LAST_WEEK)
    val selectedComparisonPreset: StateFlow<ComparisonPreset> = _selectedComparisonPreset.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val comparisonState: StateFlow<ComparisonResult> = _selectedComparisonPreset
        .flatMapLatest { preset -> container.analyticsRepository.observeComparison(preset) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ComparisonResult()
        )

    val availableYears: StateFlow<List<Int>> = container.analyticsRepository
        .observeAvailableSessionYears()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val availableYearMonths: StateFlow<List<String>> = container.analyticsRepository
        .observeAvailableSessionYearMonths()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _wrappedPeriod = MutableStateFlow<WrappedPeriod>(WrappedPeriod.AllTime)
    val wrappedPeriod: StateFlow<WrappedPeriod> = _wrappedPeriod.asStateFlow()

    private val _wrappedReport = MutableStateFlow<WrappedReport?>(null)
    val wrappedReport: StateFlow<WrappedReport?> = _wrappedReport.asStateFlow()

    private val _isWrappedLoading = MutableStateFlow(true)
    val isWrappedLoading: StateFlow<Boolean> = _isWrappedLoading.asStateFlow()

    private var hasUserSelectedPeriod = false
    private var wrappedGenerationJob: Job? = null
    private var wrappedRequestSeq = 0L

    init {
        wrappedGenerationJob = viewModelScope.launch {
            _isWrappedLoading.value = true
            val years = container.analyticsRepository.getAvailableSessionYearsOnce()
            if (hasUserSelectedPeriod) return@launch
            val tz = TimeZone.getDefault()
            val nowMs = System.currentTimeMillis()
            val todayKey = AnalyticsTimeUtils.formatLocalDayKey(nowMs, AnalyticsTimeUtils.utcOffsetMinutesFor(nowMs, tz))
            val currentYear = todayKey.take(4).toIntOrNull()
            val initial = when {
                currentYear != null && currentYear in years -> WrappedPeriod.Year(currentYear)
                years.isNotEmpty() -> WrappedPeriod.Year(years.first())
                else -> WrappedPeriod.AllTime
            }
            loadWrappedReport(initial)
        }
    }

    fun selectWindow(window: StatsWindow) {
        _selectedWindow.value = window
    }

    fun selectComparisonPreset(preset: ComparisonPreset) {
        _selectedComparisonPreset.value = preset
    }

    fun refreshWrappedReport(period: WrappedPeriod) {
        hasUserSelectedPeriod = true
        loadWrappedReport(period)
    }

    private fun loadWrappedReport(period: WrappedPeriod) {
        _wrappedPeriod.value = period
        wrappedGenerationJob?.cancel()
        val requestId = ++wrappedRequestSeq
        _isWrappedLoading.value = true
        wrappedGenerationJob = viewModelScope.launch {
            try {
                val generated = container.wrappedReportGenerator.generate(period)
                if (requestId == wrappedRequestSeq) {
                    _wrappedReport.value = generated
                }
            } finally {
                if (requestId == wrappedRequestSeq) {
                    _isWrappedLoading.value = false
                }
            }
        }
    }

    fun selectCalendarMonth(year: Int, month: Int) {
        refreshWrappedReport(WrappedPeriod.CalendarMonth(year, month))
    }

    fun selectCustomRange(startDayKey: String, endDayKey: String) {
        val sEpoch = AnalyticsTimeUtils.parseEpochDay(startDayKey) ?: return
        val eEpoch = AnalyticsTimeUtils.parseEpochDay(endDayKey) ?: return
        val (orderedStart, orderedEnd) = if (sEpoch <= eEpoch) {
            startDayKey to endDayKey
        } else {
            endDayKey to startDayKey
        }
        refreshWrappedReport(WrappedPeriod.CustomRange(orderedStart, orderedEnd))
    }

    fun playSongById(songId: Long) {
        viewModelScope.launch {
            val song = container.musicRepository.getSongWithRelationsById(songId) ?: return@launch
            if (!song.isAvailable) return@launch
            container.playbackController.playSongs(listOf(song), 0, "STATS_TOP")
        }
    }
}
