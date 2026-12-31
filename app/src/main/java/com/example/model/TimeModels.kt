package com.example.model

/**
 * Three-dimensional view configuration for 歲時.
 */
enum class VisualizationMode(val label: String) {
    RING("圓環"),
    HOURGLASS("沙漏"),
    GRID("小方格")
}

enum class TimeScope(val label: String) {
    HOUR("本時"),
    TODAY("本日"),
    WEEK("本週"),
    MONTH("本月"),
    QUARTER("本季"),
    YEAR("本年"),
    LIFE("人生")
}

enum class DisplayDensity(val label: String) {
    CONTINUOUS("連續"),
    YEAR("年"),
    QUARTER("季"),
    MONTH("月"),
    WEEK("週"),
    DAY("日"),
    HOUR("時"),
    QUARTER_HOUR("刻"),
    MINUTE("分")
}

enum class WeekStartDay(val label: String) {
    MONDAY("週一"),
    SUNDAY("週日")
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟隨系統"),
    LIGHT("淺色"),
    DARK("深色")
}

enum class SegmentStatus(val label: String) {
    PAST("已度過"),
    CURRENT("進行中"),
    FUTURE("尚未到來")
}

data class SimpleDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<SimpleDate> {
    override fun compareTo(other: SimpleDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun formatSlash(): String = "%04d/%02d/%02d".format(year, month, day)
    fun formatMonthDay(): String = "%02d/%02d".format(month, day)
    fun formatShortCn(): String = "${month}月${day}日"
}

data class LifeConfig(
    val birthDate: SimpleDate = SimpleDate(1995, 6, 15),
    val expectancyYears: Int = 82
) {
    val clampedExpectancy: Int
        get() = expectancyYears.coerceIn(MIN_EXPECTANCY, MAX_EXPECTANCY)

    companion object {
        const val MIN_EXPECTANCY = 40
        const val MAX_EXPECTANCY = 122
    }
}

data class TimePreferences(
    val mode: VisualizationMode = VisualizationMode.RING,
    val scope: TimeScope = TimeScope.YEAR,
    val density: DisplayDensity = DisplayDensity.CONTINUOUS,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    val showScaleLabels: Boolean = true,
    val persistentNotificationEnabled: Boolean = false,
    val percentDecimals: Int = DEFAULT_PERCENT_DECIMALS,
    val lifeConfig: LifeConfig = LifeConfig()
) {
    companion object {
        const val MIN_PERCENT_DECIMALS = 0
        const val MAX_PERCENT_DECIMALS = 6
        const val DEFAULT_PERCENT_DECIMALS = 2
    }
}

data class TimeSegment(
    val index: Int,
    val label: String,
    val shortLabel: String,
    val rangeText: String,
    val startMillis: Long,
    val endMillis: Long,
    /** Exact start fraction inside the parent scope [0.0, 1.0]. */
    val startFraction: Float,
    /** Exact end fraction inside the parent scope [0.0, 1.0]. */
    val endFraction: Float,
    /** Completion fraction of this individual segment [0.0, 1.0]. */
    val progress: Double,
    val status: SegmentStatus,
    /** Optional grouping index (e.g., month 0..11 for Year+Day rows, age 0..N-1 for Life+Week). */
    val groupIndex: Int = 0,
    val groupLabel: String = "",
    val indexInGroup: Int = 0,
    val isLeapNote: Boolean = false
)

data class TimeSnapshot(
    val nowMillis: Long,
    val nowYear: Int,
    val nowMonth: Int,
    val nowDay: Int,
    val nowHour: Int,
    val nowMinute: Int,
    val nowSecond: Int,
    val scope: TimeScope,
    val density: DisplayDensity,
    val scopeTitle: String,
    val scopeRangeText: String,
    val scopeStartMillis: Long,
    val scopeEndMillis: Long,
    val elapsedMillis: Long,
    val remainingMillis: Long,
    val totalMillis: Long,
    /** Exact overall progress [0.0, 1.0]. */
    val overallProgress: Double,
    val currentPositionLabel: String,
    val elapsedFormatted: String,
    val remainingFormatted: String,
    val segments: List<TimeSegment>,
    val currentSegmentIndex: Int,
    val totalUnitCount: Int,
    val completedUnitCount: Int,
    /** Used by Year+Day (12 rows) or Life+Week (age rows of 52) or Life+Month (age rows of 12). */
    val gridGroupCount: Int = 0,
    val gridMaxColumns: Int = 0,
    val isLeapYear: Boolean = false
)

/**
 * Rules engine enforcing `時間範圍 >= 顯示密度` and hiding 1-cell grid combinations.
 */
object ViewCombinationRules {

    fun availableDensities(scope: TimeScope, mode: VisualizationMode): List<DisplayDensity> {
        val base = when (scope) {
            TimeScope.HOUR -> listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.MINUTE,
                DisplayDensity.QUARTER_HOUR
            )
            TimeScope.TODAY -> listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.MINUTE,
                DisplayDensity.QUARTER_HOUR,
                DisplayDensity.HOUR
            )
            TimeScope.WEEK -> listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.HOUR,
                DisplayDensity.DAY
            )
            TimeScope.MONTH -> listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.DAY,
                DisplayDensity.WEEK
            )
            TimeScope.QUARTER -> listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.DAY,
                DisplayDensity.WEEK,
                DisplayDensity.MONTH
            )
            TimeScope.YEAR -> listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.DAY,
                DisplayDensity.WEEK,
                DisplayDensity.MONTH,
                DisplayDensity.QUARTER
            )
            TimeScope.LIFE -> listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.WEEK,
                DisplayDensity.MONTH,
                DisplayDensity.QUARTER,
                DisplayDensity.YEAR
            )
        }
        return if (mode == VisualizationMode.GRID) {
            base.filter { it != DisplayDensity.CONTINUOUS }
        } else {
            base
        }
    }

    fun defaultDensity(scope: TimeScope, mode: VisualizationMode): DisplayDensity {
        return when (mode) {
            VisualizationMode.RING -> DisplayDensity.CONTINUOUS
            VisualizationMode.HOURGLASS -> DisplayDensity.CONTINUOUS
            VisualizationMode.GRID -> when (scope) {
                TimeScope.HOUR -> DisplayDensity.MINUTE
                TimeScope.TODAY -> DisplayDensity.HOUR
                TimeScope.WEEK -> DisplayDensity.DAY
                TimeScope.MONTH -> DisplayDensity.DAY
                TimeScope.QUARTER -> DisplayDensity.DAY
                TimeScope.YEAR -> DisplayDensity.DAY
                TimeScope.LIFE -> DisplayDensity.YEAR
            }
        }
    }

    fun resolveDensity(
        scope: TimeScope,
        mode: VisualizationMode,
        requested: DisplayDensity
    ): DisplayDensity {
        val valid = availableDensities(scope, mode)
        return if (requested in valid) requested else defaultDensity(scope, mode)
    }

    /**
     * In Hourglass mode, coarser subdivisions (quarters, months, month-weeks) are rendered
     * as horizontal etched graduation lines on the glass walls rather than awkward large beads.
     */
    fun hourglassUsesGraduationLines(scope: TimeScope, density: DisplayDensity): Boolean {
        return when (density) {
            DisplayDensity.CONTINUOUS -> false
            DisplayDensity.QUARTER_HOUR -> scope == TimeScope.HOUR
            DisplayDensity.QUARTER -> scope == TimeScope.YEAR
            DisplayDensity.MONTH -> scope == TimeScope.YEAR || scope == TimeScope.QUARTER
            DisplayDensity.WEEK -> scope == TimeScope.MONTH
            else -> false
        }
    }

    /**
     * Returns true when hourglass renders discrete sand grains/beads representing unit counts.
     */
    fun hourglassUsesBeads(scope: TimeScope, density: DisplayDensity): Boolean {
        return density != DisplayDensity.CONTINUOUS && !hourglassUsesGraduationLines(scope, density)
    }

    fun densityOptionLabel(
        scope: TimeScope,
        density: DisplayDensity,
        totalCount: Int? = null
    ): String {
        val base = when {
            scope == TimeScope.YEAR && density == DisplayDensity.CONTINUOUS -> "連續 (1年)"
            scope == TimeScope.LIFE && density == DisplayDensity.CONTINUOUS -> "連續 (一生)"
            else -> density.label
        }
        return if (totalCount != null && density != DisplayDensity.CONTINUOUS && totalCount > 0) {
            "$base ($totalCount)"
        } else {
            base
        }
    }
}
