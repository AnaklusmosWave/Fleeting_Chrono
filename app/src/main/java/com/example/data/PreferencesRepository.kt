package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DisplayDensity
import com.example.model.LifeConfig
import com.example.model.SimpleDate
import com.example.model.ThemeMode
import com.example.model.TimePreferences
import com.example.model.TimeScope
import com.example.model.ViewCombinationRules
import com.example.model.VisualizationMode
import com.example.model.WeekStartDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.timePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "suishi_preferences"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val MODE = stringPreferencesKey("visualization_mode")
        val SCOPE = stringPreferencesKey("time_scope")
        val DENSITY = stringPreferencesKey("display_density")
        val THEME = stringPreferencesKey("theme_mode")
        val BIRTH_YEAR = intPreferencesKey("birth_year")
        val BIRTH_MONTH = intPreferencesKey("birth_month")
        val BIRTH_DAY = intPreferencesKey("birth_day")
        val EXPECTANCY = intPreferencesKey("life_expectancy")
        val WEEK_START_DAY = stringPreferencesKey("week_start_day")
        val SHOW_SCALE_LABELS = booleanPreferencesKey("show_scale_labels")
        val PERSISTENT_NOTIFICATION = booleanPreferencesKey("persistent_notification_enabled")
        val PERCENT_DECIMALS = intPreferencesKey("percent_decimals")
    }

    val preferencesFlow: Flow<TimePreferences> = context.timePreferencesDataStore.data.map { prefs ->
        val mode = prefs[Keys.MODE]?.let { name ->
            runCatching { VisualizationMode.valueOf(name) }.getOrNull()
        } ?: VisualizationMode.RING

        val scope = prefs[Keys.SCOPE]?.let { name ->
            runCatching { TimeScope.valueOf(name) }.getOrNull()
        } ?: TimeScope.YEAR

        val rawDensity = prefs[Keys.DENSITY]?.let { name ->
            runCatching { DisplayDensity.valueOf(name) }.getOrNull()
        } ?: DisplayDensity.CONTINUOUS

        val resolvedDensity = ViewCombinationRules.resolveDensity(scope, mode, rawDensity)

        val themeMode = prefs[Keys.THEME]?.let { name ->
            runCatching { ThemeMode.valueOf(name) }.getOrNull()
        } ?: ThemeMode.SYSTEM

        val weekStartDay = prefs[Keys.WEEK_START_DAY]?.let { name ->
            runCatching { WeekStartDay.valueOf(name) }.getOrNull()
        } ?: WeekStartDay.MONDAY

        val showScaleLabels = prefs[Keys.SHOW_SCALE_LABELS] ?: true
        val persistentNotificationEnabled = prefs[Keys.PERSISTENT_NOTIFICATION] ?: false
        val percentDecimals = (prefs[Keys.PERCENT_DECIMALS] ?: TimePreferences.DEFAULT_PERCENT_DECIMALS)
            .coerceIn(TimePreferences.MIN_PERCENT_DECIMALS, TimePreferences.MAX_PERCENT_DECIMALS)

        val birthYear = (prefs[Keys.BIRTH_YEAR] ?: 1995).coerceIn(1900, 2100)
        val birthMonth = (prefs[Keys.BIRTH_MONTH] ?: 6).coerceIn(1, 12)
        val birthDay = (prefs[Keys.BIRTH_DAY] ?: 15).coerceIn(1, 31)
        val expectancy = (prefs[Keys.EXPECTANCY] ?: 82)
            .coerceIn(LifeConfig.MIN_EXPECTANCY, LifeConfig.MAX_EXPECTANCY)

        TimePreferences(
            mode = mode,
            scope = scope,
            density = resolvedDensity,
            themeMode = themeMode,
            weekStartDay = weekStartDay,
            showScaleLabels = showScaleLabels,
            persistentNotificationEnabled = persistentNotificationEnabled,
            percentDecimals = percentDecimals,
            lifeConfig = LifeConfig(
                birthDate = SimpleDate(birthYear, birthMonth, birthDay),
                expectancyYears = expectancy
            )
        )
    }

    suspend fun getCurrentPreferences(): TimePreferences = preferencesFlow.first()

    suspend fun saveModeAndDensity(mode: VisualizationMode, density: DisplayDensity) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.MODE] = mode.name
            prefs[Keys.DENSITY] = density.name
        }
    }

    suspend fun saveScopeAndDensity(scope: TimeScope, density: DisplayDensity) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.SCOPE] = scope.name
            prefs[Keys.DENSITY] = density.name
        }
    }

    suspend fun saveDensity(density: DisplayDensity) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.DENSITY] = density.name
        }
    }

    suspend fun saveThemeMode(themeMode: ThemeMode) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.THEME] = themeMode.name
        }
    }

    suspend fun saveLifeConfig(lifeConfig: LifeConfig) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.BIRTH_YEAR] = lifeConfig.birthDate.year
            prefs[Keys.BIRTH_MONTH] = lifeConfig.birthDate.month
            prefs[Keys.BIRTH_DAY] = lifeConfig.birthDate.day
            prefs[Keys.EXPECTANCY] = lifeConfig.clampedExpectancy
        }
    }

    suspend fun saveSettings(
        lifeConfig: LifeConfig,
        weekStartDay: WeekStartDay,
        persistentNotificationEnabled: Boolean,
        themeMode: ThemeMode,
        percentDecimals: Int
    ) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.BIRTH_YEAR] = lifeConfig.birthDate.year
            prefs[Keys.BIRTH_MONTH] = lifeConfig.birthDate.month
            prefs[Keys.BIRTH_DAY] = lifeConfig.birthDate.day
            prefs[Keys.EXPECTANCY] = lifeConfig.clampedExpectancy
            prefs[Keys.WEEK_START_DAY] = weekStartDay.name
            prefs[Keys.PERSISTENT_NOTIFICATION] = persistentNotificationEnabled
            prefs[Keys.THEME] = themeMode.name
            prefs[Keys.PERCENT_DECIMALS] = percentDecimals.coerceIn(
                TimePreferences.MIN_PERCENT_DECIMALS,
                TimePreferences.MAX_PERCENT_DECIMALS
            )
        }
    }

    suspend fun saveShowScaleLabels(show: Boolean) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.SHOW_SCALE_LABELS] = show
        }
    }
}
