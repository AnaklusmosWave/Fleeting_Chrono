package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PreferencesRepository
import com.example.engine.TimeCalendarEngine
import com.example.model.DisplayDensity
import com.example.model.LifeConfig
import com.example.model.ThemeMode
import com.example.model.TimePreferences
import com.example.model.TimeScope
import com.example.model.TimeSnapshot
import com.example.model.ViewCombinationRules
import com.example.model.VisualizationMode
import com.example.model.WeekStartDay
import com.example.notification.ProgressNotificationManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SuiShiUiState(
    val preferences: TimePreferences,
    val snapshot: TimeSnapshot,
    val availableDensities: List<DisplayDensity>,
    val densityCounts: Map<DisplayDensity, Int>,
    val inspectedSegmentIndex: Int?,
    val controlsExpanded: Boolean,
    val showLifeDialog: Boolean
)

class TimeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PreferencesRepository(application)

    private val nowMillisFlow = MutableStateFlow(System.currentTimeMillis())
    private val inspectedIndexFlow = MutableStateFlow<Int?>(null)
    private val controlsExpandedFlow = MutableStateFlow(false)
    private val showLifeDialogFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                nowMillisFlow.value = now
                // Align next tick neatly to the top of the next wall-clock second.
                val delayMs = (1000L - (now % 1000L)).coerceIn(200L, 1000L)
                delay(delayMs)
            }
        }
        viewModelScope.launch {
            repository.preferencesFlow
                .distinctUntilChanged { old, new ->
                    old.persistentNotificationEnabled == new.persistentNotificationEnabled &&
                        old.scope == new.scope &&
                        old.lifeConfig == new.lifeConfig &&
                        old.weekStartDay == new.weekStartDay &&
                        old.percentDecimals == new.percentDecimals
                }
                .collect { prefs ->
                    ProgressNotificationManager.sync(getApplication(), prefs)
                }
        }
    }

    private val initialPrefs = TimePreferences()

    private val initialUiState = buildUiState(
        prefs = initialPrefs,
        nowMs = System.currentTimeMillis(),
        inspectedIndex = null,
        controlsExpanded = false,
        showLifeDialog = false
    )

    val uiState: StateFlow<SuiShiUiState> = combine(
        repository.preferencesFlow,
        nowMillisFlow,
        inspectedIndexFlow,
        controlsExpandedFlow,
        showLifeDialogFlow
    ) { prefs, nowMs, inspectedIdx, controlsExpanded, showLifeDialog ->
        buildUiState(
            prefs = prefs,
            nowMs = nowMs,
            inspectedIndex = inspectedIdx,
            controlsExpanded = controlsExpanded,
            showLifeDialog = showLifeDialog
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = initialUiState
    )

    private fun buildUiState(
        prefs: TimePreferences,
        nowMs: Long,
        inspectedIndex: Int?,
        controlsExpanded: Boolean,
        showLifeDialog: Boolean
    ): SuiShiUiState {
        val resolvedDensity = ViewCombinationRules.resolveDensity(
            scope = prefs.scope,
            mode = prefs.mode,
            requested = prefs.density
        )
        val effectivePrefs = if (resolvedDensity == prefs.density) prefs else prefs.copy(density = resolvedDensity)
        val snapshot = TimeCalendarEngine.buildSnapshot(
            nowMillis = nowMs,
            scope = effectivePrefs.scope,
            density = effectivePrefs.density,
            lifeConfig = effectivePrefs.lifeConfig,
            weekStartDay = effectivePrefs.weekStartDay
        )
        val validDensities = ViewCombinationRules.availableDensities(
            scope = effectivePrefs.scope,
            mode = effectivePrefs.mode
        )
        val counts = validDensities.associateWith { density ->
            when {
                density == DisplayDensity.CONTINUOUS -> 1
                density == effectivePrefs.density -> snapshot.totalUnitCount
                else -> estimateDensityCount(
                    scope = effectivePrefs.scope,
                    density = density,
                    year = snapshot.nowYear,
                    month = snapshot.nowMonth,
                    lifeConfig = effectivePrefs.lifeConfig,
                    weekStartDay = effectivePrefs.weekStartDay,
                    nowMs = nowMs
                )
            }
        }
        val clampedInspected = inspectedIndex?.takeIf { it in snapshot.segments.indices }
        return SuiShiUiState(
            preferences = effectivePrefs,
            snapshot = snapshot,
            availableDensities = validDensities,
            densityCounts = counts,
            inspectedSegmentIndex = clampedInspected,
            controlsExpanded = controlsExpanded,
            showLifeDialog = showLifeDialog
        )
    }

    private fun estimateDensityCount(
        scope: TimeScope,
        density: DisplayDensity,
        year: Int,
        month: Int,
        lifeConfig: LifeConfig,
        weekStartDay: WeekStartDay,
        nowMs: Long
    ): Int = when (scope) {
        TimeScope.HOUR -> when (density) {
            DisplayDensity.MINUTE -> 60
            DisplayDensity.QUARTER_HOUR -> 4
            else -> 1
        }
        TimeScope.TODAY -> when (density) {
            DisplayDensity.MINUTE -> 1440
            DisplayDensity.QUARTER_HOUR -> 96
            DisplayDensity.HOUR -> 24
            else -> 1
        }
        TimeScope.WEEK -> when (density) {
            DisplayDensity.DAY -> 7
            DisplayDensity.HOUR -> 168
            else -> 1
        }
        TimeScope.MONTH -> when (density) {
            DisplayDensity.DAY -> TimeCalendarEngine.daysInMonth(year, month)
            DisplayDensity.WEEK -> TimeCalendarEngine.buildSnapshot(nowMs, scope, density, lifeConfig, weekStartDay = weekStartDay).totalUnitCount
            else -> 1
        }
        TimeScope.QUARTER -> when (density) {
            DisplayDensity.MONTH -> 3
            DisplayDensity.WEEK -> TimeCalendarEngine.buildSnapshot(nowMs, scope, density, lifeConfig, weekStartDay = weekStartDay).totalUnitCount
            DisplayDensity.DAY -> {
                val startM = ((month - 1) / 3) * 3 + 1
                (0 until 3).sumOf { TimeCalendarEngine.daysInMonth(year, startM + it) }
            }
            else -> 1
        }
        TimeScope.YEAR -> when (density) {
            DisplayDensity.QUARTER -> 4
            DisplayDensity.MONTH -> 12
            DisplayDensity.WEEK -> TimeCalendarEngine.weeksInYear(year, weekStartDay)
            DisplayDensity.DAY -> TimeCalendarEngine.daysInYear(year)
            else -> 1
        }
        TimeScope.LIFE -> when (density) {
            DisplayDensity.YEAR -> lifeConfig.clampedExpectancy
            DisplayDensity.QUARTER -> lifeConfig.clampedExpectancy * 4
            DisplayDensity.MONTH -> lifeConfig.clampedExpectancy * 12
            DisplayDensity.WEEK -> lifeConfig.clampedExpectancy * 52
            else -> 1
        }
    }

    fun selectMode(mode: VisualizationMode) {
        val current = uiState.value.preferences
        val newDensity = ViewCombinationRules.resolveDensity(current.scope, mode, current.density)
        inspectedIndexFlow.value = null
        viewModelScope.launch {
            repository.saveModeAndDensity(mode, newDensity)
        }
    }

    fun selectScope(scope: TimeScope) {
        val current = uiState.value.preferences
        val newDensity = ViewCombinationRules.resolveDensity(scope, current.mode, current.density)
        inspectedIndexFlow.value = null
        viewModelScope.launch {
            repository.saveScopeAndDensity(scope, newDensity)
        }
    }

    fun selectDensity(density: DisplayDensity) {
        val current = uiState.value.preferences
        val resolved = ViewCombinationRules.resolveDensity(current.scope, current.mode, density)
        inspectedIndexFlow.value = null
        viewModelScope.launch {
            repository.saveDensity(resolved)
        }
    }

    fun setInspectedSegment(index: Int?) {
        inspectedIndexFlow.value = index
    }

    fun clearInspection() {
        inspectedIndexFlow.value = null
    }

    fun toggleControlsExpanded() {
        controlsExpandedFlow.value = !controlsExpandedFlow.value
    }

    fun setControlsExpanded(expanded: Boolean) {
        controlsExpandedFlow.value = expanded
    }

    fun openLifeDialog() {
        showLifeDialogFlow.value = true
    }

    fun closeLifeDialog() {
        showLifeDialogFlow.value = false
    }

    fun saveLifeConfig(lifeConfig: LifeConfig) {
        showLifeDialogFlow.value = false
        inspectedIndexFlow.value = null
        viewModelScope.launch {
            repository.saveLifeConfig(lifeConfig)
        }
    }

    fun saveSettings(
        lifeConfig: LifeConfig,
        weekStartDay: WeekStartDay,
        persistentNotificationEnabled: Boolean,
        themeMode: ThemeMode,
        percentDecimals: Int
    ) {
        showLifeDialogFlow.value = false
        inspectedIndexFlow.value = null
        viewModelScope.launch {
            repository.saveSettings(
                lifeConfig,
                weekStartDay,
                persistentNotificationEnabled,
                themeMode,
                percentDecimals
            )
        }
    }

    fun syncNotification() {
        viewModelScope.launch {
            val prefs = repository.getCurrentPreferences()
            ProgressNotificationManager.sync(getApplication(), prefs)
        }
    }

    fun setShowScaleLabels(show: Boolean) {
        viewModelScope.launch {
            repository.saveShowScaleLabels(show)
        }
    }
}
