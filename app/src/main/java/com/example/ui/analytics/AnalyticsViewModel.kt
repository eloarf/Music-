package com.example.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.ComparisonPreset
import com.example.analytics.ComparisonResult
import com.example.analytics.DeepListeningReport
import com.example.analytics.WrappedPeriod
import com.example.analytics.WrappedReport
import com.example.core.AppContainer
import com.example.data.model.ListeningStatsSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    private val _wrappedPeriod = MutableStateFlow<WrappedPeriod>(WrappedPeriod.AllTime)
    val wrappedPeriod: StateFlow<WrappedPeriod> = _wrappedPeriod.asStateFlow()

    private val _wrappedReport = MutableStateFlow<WrappedReport?>(null)
    val wrappedReport: StateFlow<WrappedReport?> = _wrappedReport.asStateFlow()

    private var hasUserSelectedPeriod = false

    init {
        viewModelScope.launch {
            val years = container.analyticsRepository.getAvailableSessionYearsOnce()
            val initial = if (years.isNotEmpty() && !hasUserSelectedPeriod) {
                WrappedPeriod.Year(years.first())
            } else {
                WrappedPeriod.AllTime
            }
            _wrappedPeriod.value = initial
            _wrappedReport.value = container.wrappedReportGenerator.generate(initial)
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
        _wrappedPeriod.value = period
        viewModelScope.launch {
            _wrappedReport.value = container.wrappedReportGenerator.generate(period)
        }
    }

    fun playSongById(songId: Long) {
        viewModelScope.launch {
            val song = container.musicRepository.getSongWithRelationsById(songId) ?: return@launch
            if (!song.isAvailable) return@launch
            container.playbackController.playSongs(listOf(song), 0, "STATS_TOP")
        }
    }
}
