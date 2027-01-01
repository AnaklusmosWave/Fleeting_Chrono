package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CustomDurationConfig
import com.example.model.DisplayDensity
import com.example.model.LifeConfig
import com.example.model.PercentDisplayMode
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
        val SHOW_ELAPSED_REMAINING = booleanPreferencesKey("show_elapsed_remaining")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val PERCENT_DISPLAY_MODE = stringPreferencesKey("percent_display_mode")
        val PERSISTENT_NOTIFICATION = booleanPreferencesKey("persistent_notification_enabled")
        val PERCENT_DECIMALS = intPreferencesKey("percent_decimals")
        val CUSTOM_YEARS = intPreferencesKey("custom_years")
        val CUSTOM_MONTHS = intPreferencesKey("custom_months")
        val CUSTOM_DAYS = intPreferencesKey("custom_days")
        val CUSTOM_HOURS = intPreferencesKey("custom_hours")
        val CUSTOM_MINUTES = intPreferencesKey("custom_minutes")
        val CUSTOM_START_MILLIS = longPreferencesKey("custom_start_millis")
    }

    val preferencesFlow: Flow<TimePreferences> = context.timePreferencesDataStore.data.map { prefs ->
        val mode = prefs[Keys.MODE]?.let { name ->
            runCatching { VisualizationMode.valueOf(name) }.getOrNull()
        } ?: VisualizationMode.RING

        val scope = prefs[Keys.SCOPE]?.let { name ->
            runCatching { TimeScope.valueOf(name) }.getOrNull()
        } ?: TimeScope.YEAR

        val customDuration = CustomDurationConfig(
            years = (prefs[Keys.CUSTOM_YEARS] ?: 0).coerceIn(0, CustomDurationConfig.MAX_YEARS),
            months = (prefs[Keys.CUSTOM_MONTHS] ?: 0).coerceIn(0, CustomDurationConfig.MAX_MONTHS),
            days = (prefs[Keys.CUSTOM_DAYS] ?: 7).coerceIn(0, CustomDurationConfig.MAX_DAYS),
            hours = (prefs[Keys.CUSTOM_HOURS] ?: 0).coerceIn(0, CustomDurationConfig.MAX_HOURS),
            minutes = (prefs[Keys.CUSTOM_MINUTES] ?: 0).coerceIn(0, CustomDurationConfig.MAX_MINUTES),
            startMillis = prefs[Keys.CUSTOM_START_MILLIS] ?: 0L
        )

        val rawDensity = prefs[Keys.DENSITY]?.let { name ->
            runCatching { DisplayDensity.valueOf(name) }.getOrNull()
        } ?: DisplayDensity.CONTINUOUS

        val resolvedDensity = ViewCombinationRules.resolveDensity(scope, mode, rawDensity, customDuration)

        val themeMode = prefs[Keys.THEME]?.let { name ->
            runCatching { ThemeMode.valueOf(name) }.getOrNull()
        } ?: ThemeMode.SYSTEM

        val weekStartDay = prefs[Keys.WEEK_START_DAY]?.let { name ->
            runCatching { WeekStartDay.valueOf(name) }.getOrNull()
        } ?: WeekStartDay.MONDAY

        val showScaleLabels = prefs[Keys.SHOW_SCALE_LABELS] ?: true
        val showElapsedRemaining = prefs[Keys.SHOW_ELAPSED_REMAINING] ?: true
        val keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false
        val percentDisplayMode = prefs[Keys.PERCENT_DISPLAY_MODE]?.let { name ->
            runCatching { PercentDisplayMode.valueOf(name) }.getOrNull()
        } ?: PercentDisplayMode.ELAPSED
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
            showElapsedRemaining = showElapsedRemaining,
            keepScreenOn = keepScreenOn,
            percentDisplayMode = percentDisplayMode,
            persistentNotificationEnabled = persistentNotificationEnabled,
            percentDecimals = percentDecimals,
            lifeConfig = LifeConfig(
                birthDate = SimpleDate(birthYear, birthMonth, birthDay),
                expectancyYears = expectancy
            ),
            customDuration = customDuration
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

    suspend fun saveWeekStartDay(weekStartDay: WeekStartDay) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.WEEK_START_DAY] = weekStartDay.name
        }
    }

    suspend fun savePercentDecimals(decimals: Int) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.PERCENT_DECIMALS] = decimals.coerceIn(
                TimePreferences.MIN_PERCENT_DECIMALS,
                TimePreferences.MAX_PERCENT_DECIMALS
            )
        }
    }

    suspend fun savePercentDisplayMode(mode: PercentDisplayMode) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.PERCENT_DISPLAY_MODE] = mode.name
        }
    }

    suspend fun saveShowElapsedRemaining(show: Boolean) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.SHOW_ELAPSED_REMAINING] = show
        }
    }

    suspend fun saveKeepScreenOn(enabled: Boolean) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.KEEP_SCREEN_ON] = enabled
        }
    }

    suspend fun savePersistentNotificationEnabled(enabled: Boolean) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.PERSISTENT_NOTIFICATION] = enabled
        }
    }

    suspend fun saveCustomDuration(config: CustomDurationConfig) {
        context.timePreferencesDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_YEARS] = config.clampedYears
            prefs[Keys.CUSTOM_MONTHS] = config.clampedMonths
            prefs[Keys.CUSTOM_DAYS] = config.clampedDays
            prefs[Keys.CUSTOM_HOURS] = config.clampedHours
            prefs[Keys.CUSTOM_MINUTES] = config.clampedMinutes
            prefs[Keys.CUSTOM_START_MILLIS] = config.startMillis
        }
    }
}
