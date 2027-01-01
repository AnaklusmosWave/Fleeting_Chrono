package com.example

import com.example.engine.TimeCalendarEngine
import com.example.model.CustomDurationConfig
import com.example.model.DisplayDensity
import com.example.model.LifeConfig
import com.example.model.PercentDisplayMode
import com.example.model.SegmentStatus
import com.example.model.SimpleDate
import com.example.model.TimeScope
import com.example.model.ViewCombinationRules
import com.example.model.VisualizationMode
import com.example.model.WeekStartDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CalendarAndRulesTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun utcMillis(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0): Long {
        val cal = Calendar.getInstance(utc)
        cal.clear()
        cal.set(y, m - 1, d, h, min, 0)
        return cal.timeInMillis
    }

    @Test
    fun leapYearAndMonthLengthsAreExact() {
        assertTrue(TimeCalendarEngine.isLeapYear(2024))
        assertFalse(TimeCalendarEngine.isLeapYear(2026))
        assertFalse(TimeCalendarEngine.isLeapYear(1900))
        assertTrue(TimeCalendarEngine.isLeapYear(2000))

        assertEquals(29, TimeCalendarEngine.daysInMonth(2024, 2))
        assertEquals(28, TimeCalendarEngine.daysInMonth(2026, 2))
        assertEquals(366, TimeCalendarEngine.daysInYear(2024))
        assertEquals(365, TimeCalendarEngine.daysInYear(2026))
    }

    @Test
    fun isoWeeksPerYearMatchRealCalendar52Or53() {
        assertEquals(52, TimeCalendarEngine.isoWeeksInYear(2024))
        assertEquals(52, TimeCalendarEngine.isoWeeksInYear(2025))
        assertEquals(53, TimeCalendarEngine.isoWeeksInYear(2026))
        assertEquals(53, TimeCalendarEngine.isoWeeksInYear(2020))
    }

    @Test
    fun yearDayGroupingShowsReal12MonthRows() {
        val leapSnap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2024, 2, 29, 12, 0),
            scope = TimeScope.YEAR,
            density = DisplayDensity.DAY,
            lifeConfig = LifeConfig(),
            timeZone = utc
        )
        assertEquals(366, leapSnap.totalUnitCount)
        assertEquals(12, leapSnap.gridGroupCount)
        assertEquals(31, leapSnap.gridMaxColumns)
        assertEquals(29, leapSnap.segments.count { it.groupIndex == 1 }) // February 2024
        assertEquals(SegmentStatus.CURRENT, leapSnap.segments[leapSnap.currentSegmentIndex].status)
        assertTrue(leapSnap.segments[leapSnap.currentSegmentIndex].isLeapNote)

        val normalSnap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2026, 12, 24, 12, 0),
            scope = TimeScope.YEAR,
            density = DisplayDensity.DAY,
            lifeConfig = LifeConfig(),
            timeZone = utc
        )
        assertEquals(365, normalSnap.totalUnitCount)
        assertEquals(28, normalSnap.segments.count { it.groupIndex == 1 }) // February 2026
    }

    @Test
    fun realDayFractionsMatchMonthLengths() {
        val snap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2026, 6, 1, 0, 0),
            scope = TimeScope.YEAR,
            density = DisplayDensity.MONTH,
            lifeConfig = LifeConfig(),
            timeZone = utc
        )
        assertEquals(12, snap.totalUnitCount)
        val janSpan = snap.segments[0].endFraction - snap.segments[0].startFraction
        val febSpan = snap.segments[1].endFraction - snap.segments[1].startFraction
        assertEquals(31f / 365f, janSpan, 0.0005f)
        assertEquals(28f / 365f, febSpan, 0.0005f)
    }

    @Test
    fun gridHidesContinuousAndLifeExcludesDay() {
        for (scope in TimeScope.entries) {
            val gridDensities = ViewCombinationRules.availableDensities(scope, VisualizationMode.GRID)
            assertFalse(
                "GRID must not expose CONTINUOUS for $scope",
                DisplayDensity.CONTINUOUS in gridDensities
            )
        }
        val lifeRing = ViewCombinationRules.availableDensities(TimeScope.LIFE, VisualizationMode.RING)
        assertFalse(DisplayDensity.DAY in lifeRing)
        assertTrue(DisplayDensity.YEAR in lifeRing)
        assertTrue(DisplayDensity.WEEK in lifeRing)

        // Smallest-to-largest unit order (CONTINUOUS leftmost when available)
        assertEquals(
            listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.DAY,
                DisplayDensity.WEEK,
                DisplayDensity.MONTH,
                DisplayDensity.QUARTER
            ),
            ViewCombinationRules.availableDensities(TimeScope.YEAR, VisualizationMode.RING)
        )
        assertEquals(
            listOf(
                DisplayDensity.WEEK,
                DisplayDensity.MONTH,
                DisplayDensity.QUARTER,
                DisplayDensity.YEAR
            ),
            ViewCombinationRules.availableDensities(TimeScope.LIFE, VisualizationMode.GRID)
        )
        assertEquals(
            listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.HOUR,
                DisplayDensity.DAY
            ),
            ViewCombinationRules.availableDensities(TimeScope.WEEK, VisualizationMode.HOURGLASS)
        )

        // Switching from YEAR+CONTINUOUS(RING) to GRID resolves to a valid grid density
        val resolved = ViewCombinationRules.resolveDensity(
            scope = TimeScope.YEAR,
            mode = VisualizationMode.GRID,
            requested = DisplayDensity.CONTINUOUS
        )
        assertTrue(resolved != DisplayDensity.CONTINUOUS)
    }

    @Test
    fun hourglassGraduationVsBeadRules() {
        assertTrue(ViewCombinationRules.hourglassUsesGraduationLines(TimeScope.YEAR, DisplayDensity.QUARTER))
        assertTrue(ViewCombinationRules.hourglassUsesGraduationLines(TimeScope.YEAR, DisplayDensity.MONTH))
        assertTrue(ViewCombinationRules.hourglassUsesGraduationLines(TimeScope.QUARTER, DisplayDensity.MONTH))
        assertTrue(ViewCombinationRules.hourglassUsesGraduationLines(TimeScope.MONTH, DisplayDensity.WEEK))

        assertTrue(ViewCombinationRules.hourglassUsesBeads(TimeScope.TODAY, DisplayDensity.HOUR))
        assertTrue(ViewCombinationRules.hourglassUsesBeads(TimeScope.YEAR, DisplayDensity.DAY))
        assertTrue(ViewCombinationRules.hourglassUsesBeads(TimeScope.LIFE, DisplayDensity.YEAR))
        assertFalse(ViewCombinationRules.hourglassUsesBeads(TimeScope.YEAR, DisplayDensity.CONTINUOUS))
    }

    @Test
    fun lifeWeekMatrixUses52WeeksPerYear() {
        val life = LifeConfig(birthDate = SimpleDate(1995, 6, 15), expectancyYears = 80)
        val snap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2026, 12, 24, 12, 0),
            scope = TimeScope.LIFE,
            density = DisplayDensity.WEEK,
            lifeConfig = life,
            timeZone = utc
        )
        assertEquals(80 * 52, snap.totalUnitCount)
        assertEquals(80, snap.gridGroupCount)
        assertEquals(52, snap.gridMaxColumns)
        assertEquals(
            listOf(
                DisplayDensity.CONTINUOUS,
                DisplayDensity.MINUTE,
                DisplayDensity.QUARTER_HOUR,
                DisplayDensity.HOUR
            ),
            ViewCombinationRules.availableDensities(TimeScope.TODAY, VisualizationMode.RING)
        )
        assertEquals(
            listOf(
                DisplayDensity.MINUTE,
                DisplayDensity.QUARTER_HOUR,
                DisplayDensity.HOUR
            ),
            ViewCombinationRules.availableDensities(TimeScope.TODAY, VisualizationMode.GRID)
        )
        assertEquals(31, TimeCalendarEngine.computeExactAgeYears(life.birthDate, SimpleDate(2026, 12, 24)))
    }

    @Test
    fun todayMinuteBreakdownProduces1440MinutesGrouped24By60() {
        val snap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2026, 12, 24, 9, 37),
            scope = TimeScope.TODAY,
            density = DisplayDensity.MINUTE,
            lifeConfig = LifeConfig(),
            timeZone = utc
        )
        assertEquals(1440, snap.totalUnitCount)
        assertEquals(24, snap.gridGroupCount)
        assertEquals(60, snap.gridMaxColumns)
        assertEquals(9 * 60 + 37, snap.currentSegmentIndex)
        val cur = snap.segments[snap.currentSegmentIndex]
        assertEquals("09:37", cur.label)
        assertEquals(SegmentStatus.CURRENT, cur.status)
        assertEquals(9, cur.groupIndex)
        assertEquals(37, cur.indexInGroup)
        assertEquals("23:59", snap.segments.last().label)
        assertTrue(snap.segments.last().rangeText.endsWith("24:00"))

        val qSnap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2026, 12, 24, 9, 37),
            scope = TimeScope.TODAY,
            density = DisplayDensity.QUARTER_HOUR,
            lifeConfig = LifeConfig(),
            timeZone = utc
        )
        assertEquals(96, qSnap.totalUnitCount)
        assertEquals(9 * 4 + 2, qSnap.currentSegmentIndex)
        assertEquals("3刻", qSnap.segments[qSnap.currentSegmentIndex].shortLabel)
        assertTrue(qSnap.segments.last().rangeText.endsWith("24:00"))
    }

    @Test
    fun hourScopeBreakdownAndRules() {
        assertEquals(
            listOf(DisplayDensity.CONTINUOUS, DisplayDensity.MINUTE, DisplayDensity.QUARTER_HOUR),
            ViewCombinationRules.availableDensities(TimeScope.HOUR, VisualizationMode.RING)
        )
        assertEquals(
            listOf(DisplayDensity.MINUTE, DisplayDensity.QUARTER_HOUR),
            ViewCombinationRules.availableDensities(TimeScope.HOUR, VisualizationMode.GRID)
        )
        assertTrue(ViewCombinationRules.hourglassUsesGraduationLines(TimeScope.HOUR, DisplayDensity.QUARTER_HOUR))
        assertEquals(
            DisplayDensity.MINUTE,
            ViewCombinationRules.resolveDensity(TimeScope.HOUR, VisualizationMode.GRID, DisplayDensity.CONTINUOUS)
        )

        val snap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2026, 12, 24, 23, 30),
            scope = TimeScope.HOUR,
            density = DisplayDensity.MINUTE,
            lifeConfig = LifeConfig(),
            timeZone = utc
        )
        assertEquals(60, snap.totalUnitCount)
        assertEquals(0.5, snap.overallProgress, 0.0001)
        assertEquals("30:00", snap.elapsedFormatted)
        assertEquals("30:00", snap.remainingFormatted)
        assertEquals(30, snap.currentSegmentIndex)
        assertEquals("23:30", snap.segments[30].label)
        assertEquals(SegmentStatus.CURRENT, snap.segments[30].status)
        assertEquals("23:59", snap.segments.last().label)
        assertTrue(snap.segments.last().rangeText.endsWith("24:00"))

        val qSnap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2026, 12, 24, 23, 46),
            scope = TimeScope.HOUR,
            density = DisplayDensity.QUARTER_HOUR,
            lifeConfig = LifeConfig(),
            timeZone = utc
        )
        assertEquals(4, qSnap.totalUnitCount)
        assertEquals(3, qSnap.currentSegmentIndex)
        assertEquals("4刻", qSnap.segments[3].shortLabel)
        assertTrue(qSnap.segments[3].rangeText.endsWith("24:00"))
    }

    @Test
    fun weekStartDaySwitchesMondayVsSunday() {
        // 2026-12-27 is Sunday
        val sundayMs = utcMillis(2026, 12, 27, 12, 0)
        val monWeek = TimeCalendarEngine.buildSnapshot(
            nowMillis = sundayMs,
            scope = TimeScope.WEEK,
            density = DisplayDensity.DAY,
            lifeConfig = LifeConfig(),
            timeZone = utc,
            weekStartDay = WeekStartDay.MONDAY
        )
        assertEquals("週一", monWeek.segments.first().shortLabel)
        assertEquals("週日", monWeek.segments.last().shortLabel)
        assertEquals(6, monWeek.currentSegmentIndex)

        val sunWeek = TimeCalendarEngine.buildSnapshot(
            nowMillis = sundayMs,
            scope = TimeScope.WEEK,
            density = DisplayDensity.DAY,
            lifeConfig = LifeConfig(),
            timeZone = utc,
            weekStartDay = WeekStartDay.SUNDAY
        )
        assertEquals("週日", sunWeek.segments.first().shortLabel)
        assertEquals("週六", sunWeek.segments.last().shortLabel)
        assertEquals(0, sunWeek.currentSegmentIndex)

        assertEquals(52, TimeCalendarEngine.weeksInYear(2026, WeekStartDay.SUNDAY))
        assertEquals(53, TimeCalendarEngine.weeksInYear(2025, WeekStartDay.SUNDAY))
    }

    @Test
    fun monthWeekBoundariesMatchAcrossDayAndWeekDensities() {
        // Dec 2026 starts on Tuesday (31 days)
        val decMs = utcMillis(2026, 12, 15, 12, 0)

        for (startDay in WeekStartDay.entries) {
            val weekSnap = TimeCalendarEngine.buildSnapshot(
                nowMillis = decMs,
                scope = TimeScope.MONTH,
                density = DisplayDensity.WEEK,
                lifeConfig = LifeConfig(),
                timeZone = utc,
                weekStartDay = startDay
            )
            val daySnap = TimeCalendarEngine.buildSnapshot(
                nowMillis = decMs,
                scope = TimeScope.MONTH,
                density = DisplayDensity.DAY,
                lifeConfig = LifeConfig(),
                timeZone = utc,
                weekStartDay = startDay
            )
            val majorDayStarts = daySnap.segments.filterIndexed { i, seg ->
                i == 0 || seg.groupIndex != daySnap.segments[i - 1].groupIndex
            }.map { it.startFraction }
            val weekStarts = weekSnap.segments.map { it.startFraction }

            assertEquals(weekStarts.size, majorDayStarts.size)
            for (i in weekStarts.indices) {
                assertEquals(weekStarts[i], majorDayStarts[i], 0.0001f)
            }
        }
    }

    @Test
    fun formatPercentTruncatesInsteadOfRoundingUp() {
        val taipei = TimeZone.getTimeZone("Asia/Taipei")
        val cal = Calendar.getInstance(taipei).apply {
            clear()
            set(2026, Calendar.DECEMBER, 31, 23, 35, 0)
        }
        val lateNight = TimeCalendarEngine.buildSnapshot(
            nowMillis = cal.timeInMillis,
            scope = TimeScope.YEAR,
            density = DisplayDensity.CONTINUOUS,
            lifeConfig = LifeConfig(),
            timeZone = taipei
        )
        assertTrue(lateNight.overallProgress > 0.99995 && lateNight.overallProgress < 1.0)
        assertEquals("99.99%", TimeCalendarEngine.formatPercent(lateNight.overallProgress, 2))

        cal.set(2026, Calendar.DECEMBER, 31, 23, 59, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val oneMsLeft = TimeCalendarEngine.buildSnapshot(
            nowMillis = cal.timeInMillis,
            scope = TimeScope.YEAR,
            density = DisplayDensity.CONTINUOUS,
            lifeConfig = LifeConfig(),
            timeZone = taipei
        )
        assertEquals("99.99%", TimeCalendarEngine.formatPercent(oneMsLeft.overallProgress, 2))
        assertEquals("99.9%", TimeCalendarEngine.formatPercent(oneMsLeft.overallProgress, 1))

        assertEquals("0.00%", TimeCalendarEngine.formatPercent(0.0, 2))
        assertEquals("29.00%", TimeCalendarEngine.formatPercent(0.29, 2))
        assertEquals("57.00%", TimeCalendarEngine.formatPercent(0.57, 2))
        assertEquals("99.99%", TimeCalendarEngine.formatPercent(0.9999999999999999, 2))
        assertEquals("100.00%", TimeCalendarEngine.formatPercent(1.0, 2))
        assertEquals("0.00%", TimeCalendarEngine.formatPercent(Double.NaN, 2))
        assertEquals("99.99%", TimeCalendarEngine.formatPercentForMode(0.00001, PercentDisplayMode.REMAINING, 2))
        assertEquals("0.00%", TimeCalendarEngine.formatPercentForMode(1.0, PercentDisplayMode.REMAINING, 2))
        assertEquals("100.00%", TimeCalendarEngine.formatPercentForMode(0.0, PercentDisplayMode.REMAINING, 2))
    }

    @Test
    fun quarterHourAndCustomScopesWorkProperly() {
        assertEquals(TimeScope.CUSTOM, TimeScope.entries.first())
        assertEquals(TimeScope.QUARTER_HOUR, TimeScope.entries[1])

        // QUARTER_HOUR at 14:37 -> 14:30..14:45 (15 minutes)
        val qSnap = TimeCalendarEngine.buildSnapshot(
            nowMillis = utcMillis(2026, 12, 31, 14, 37),
            scope = TimeScope.QUARTER_HOUR,
            density = DisplayDensity.MINUTE,
            lifeConfig = LifeConfig(),
            timeZone = utc
        )
        assertEquals(15, qSnap.totalUnitCount)
        assertEquals(7, qSnap.currentSegmentIndex)
        assertEquals("14:37", qSnap.segments[7].label)
        assertEquals("30", qSnap.segments.first().shortLabel)
        assertEquals("44", qSnap.segments.last().shortLabel)
        assertTrue(qSnap.scopeRangeText.endsWith("14:30 – 14:45"))

        // CUSTOM 7-day duration starting at 2026-12-31 12:00
        val startMs = utcMillis(2026, 12, 31, 12, 0)
        val nowMs = utcMillis(2027, 1, 2, 12, 0)
        val custom = CustomDurationConfig(
            years = 0,
            months = 0,
            days = 7,
            hours = 0,
            minutes = 0,
            startMillis = startMs
        )
        assertEquals("7天", custom.formatDurationLabel())
        val cSnap = TimeCalendarEngine.buildSnapshot(
            nowMillis = nowMs,
            scope = TimeScope.CUSTOM,
            density = DisplayDensity.DAY,
            lifeConfig = LifeConfig(),
            timeZone = utc,
            customDuration = custom
        )
        assertEquals(7, cSnap.totalUnitCount)
        assertEquals(2, cSnap.currentSegmentIndex)
        assertEquals(2.0 / 7.0, cSnap.overallProgress, 0.0001)
    }
}
