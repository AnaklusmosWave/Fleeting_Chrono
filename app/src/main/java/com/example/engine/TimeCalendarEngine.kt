package com.example.engine

import com.example.model.CustomDurationConfig
import com.example.model.DisplayDensity
import com.example.model.LifeConfig
import com.example.model.PercentDisplayMode
import com.example.model.SegmentStatus
import com.example.model.SimpleDate
import com.example.model.TimeScope
import com.example.model.TimeSegment
import com.example.model.TimeSnapshot
import com.example.model.WeekStartDay
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.max

/**
 * Pure Gregorian calendar engine compatible with API 24+ (no java.time desugaring required).
 * Handles leap years, true month lengths, Monday-start ISO weeks (52/53 per year),
 * and life-span intervals anchored to the user's local timezone.
 */
object TimeCalendarEngine {

    private val MONTH_NAMES_CN = arrayOf(
        "一月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "十一月", "十二月"
    )

    private val WEEKDAY_NAMES_CN = arrayOf(
        "週一", "週二", "週三", "週四", "週五", "週六", "週日"
    )

    fun isLeapYear(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

    fun daysInYear(year: Int): Int = if (isLeapYear(year)) 366 else 365

    fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 30
    }

    /**
     * Converts proleptic Gregorian date to days since 1970-01-01 (Howard Hinnant's algorithm).
     */
    fun toEpochDay(year: Int, month: Int, day: Int): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month.toLong()
        val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun fromEpochDay(epochDay: Long): SimpleDate {
        val z = epochDay + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + if (mp < 10) 3 else -9
        return SimpleDate((y + if (m <= 2) 1 else 0).toInt(), m.toInt(), d.toInt())
    }

    /** Returns 1 (Monday) .. 7 (Sunday). */
    fun dayOfWeekMon1(date: SimpleDate): Int {
        val epochDay = toEpochDay(date.year, date.month, date.day)
        // 1970-01-01 was Thursday (4).
        val mod = ((epochDay + 3) % 7 + 7) % 7
        return (mod + 1).toInt()
    }

    /** Returns 1 (Sunday) .. 7 (Saturday). */
    fun dayOfWeekSun1(date: SimpleDate): Int = (dayOfWeekMon1(date) % 7) + 1

    /** Returns 0 (first day of week) .. 6 (last day of week) under the selected weekStartDay. */
    private fun dayOffsetInWeek(date: SimpleDate, weekStartDay: WeekStartDay): Int =
        when (weekStartDay) {
            WeekStartDay.MONDAY -> dayOfWeekMon1(date) - 1
            WeekStartDay.SUNDAY -> dayOfWeekSun1(date) - 1
        }

    private fun weekdayName(date: SimpleDate): String = WEEKDAY_NAMES_CN[dayOfWeekMon1(date) - 1]

    fun addDays(date: SimpleDate, days: Long): SimpleDate =
        fromEpochDay(toEpochDay(date.year, date.month, date.day) + days)

    fun addMonthsClamped(date: SimpleDate, monthsToAdd: Int): SimpleDate {
        val totalMonths = date.year * 12 + (date.month - 1) + monthsToAdd
        val newYear = Math.floorDiv(totalMonths, 12)
        val newMonth = Math.floorMod(totalMonths, 12) + 1
        val maxDay = daysInMonth(newYear, newMonth)
        return SimpleDate(newYear, newMonth, date.day.coerceAtMost(maxDay))
    }

    /**
     * Exact ISO 8601 week count in a calendar year (always 52 or 53).
     */
    fun isoWeeksInYear(year: Int): Int {
        val jan1Dow = dayOfWeekMon1(SimpleDate(year, 1, 1))
        // A year has 53 ISO weeks if Jan 1 is Thursday, or Dec 31 is Thursday (Jan 1 is Wed in leap year).
        return if (jan1Dow == 4 || (jan1Dow == 3 && isLeapYear(year))) 53 else 52
    }

    /**
     * Returns Monday starting ISO Week 1 of the given calendar year.
     */
    fun isoWeek1Start(year: Int): SimpleDate {
        val jan4 = SimpleDate(year, 1, 4)
        val dow = dayOfWeekMon1(jan4)
        return addDays(jan4, -(dow - 1).toLong())
    }

    /**
     * Week 1 start date containing Jan 4 under the selected weekStartDay (always 52 or 53 weeks/year).
     */
    fun week1Start(year: Int, weekStartDay: WeekStartDay): SimpleDate {
        if (weekStartDay == WeekStartDay.MONDAY) return isoWeek1Start(year)
        val jan4 = SimpleDate(year, 1, 4)
        return addDays(jan4, -dayOffsetInWeek(jan4, weekStartDay).toLong())
    }

    fun weeksInYear(year: Int, weekStartDay: WeekStartDay = WeekStartDay.MONDAY): Int =
        when (weekStartDay) {
            WeekStartDay.MONDAY -> isoWeeksInYear(year)
            WeekStartDay.SUNDAY -> {
                val w1 = week1Start(year, WeekStartDay.SUNDAY)
                val nextW1 = week1Start(year + 1, WeekStartDay.SUNDAY)
                ((toEpochDay(nextW1.year, nextW1.month, nextW1.day) - toEpochDay(w1.year, w1.month, w1.day)) / 7L).toInt()
            }
        }

    fun startOfDayMillis(date: SimpleDate, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.clear()
        cal.set(date.year, date.month - 1, date.day, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun startOfHourMillis(date: SimpleDate, hour: Int, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.clear()
        cal.set(date.year, date.month - 1, date.day, hour, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun startOfQuarterHourMillis(date: SimpleDate, hour: Int, quarterIndex: Int, timeZone: TimeZone): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.clear()
        cal.set(date.year, date.month - 1, date.day, hour, quarterIndex * 15, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun computeCustomRange(
        customDuration: CustomDurationConfig,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val startMs = if (customDuration.startMillis > 0L) customDuration.startMillis else nowMillis
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = startMs }
        val totalMonths = customDuration.clampedYears * 12 + customDuration.clampedMonths
        if (totalMonths > 0) cal.add(Calendar.MONTH, totalMonths)
        if (customDuration.clampedDays > 0) cal.add(Calendar.DAY_OF_MONTH, customDuration.clampedDays)
        if (customDuration.clampedHours > 0) cal.add(Calendar.HOUR_OF_DAY, customDuration.clampedHours)
        if (customDuration.clampedMinutes > 0) cal.add(Calendar.MINUTE, customDuration.clampedMinutes)
        val endMs = if (cal.timeInMillis > startMs) cal.timeInMillis else startMs + 60_000L
        return startMs to endMs
    }

    fun formatDateTimeRange(
        startMillis: Long,
        endMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val sCal = Calendar.getInstance(timeZone).apply { timeInMillis = startMillis }
        val eCal = Calendar.getInstance(timeZone).apply { timeInMillis = endMillis }
        val sameYear = sCal.get(Calendar.YEAR) == eCal.get(Calendar.YEAR)
        val sameDay = sameYear && sCal.get(Calendar.DAY_OF_YEAR) == eCal.get(Calendar.DAY_OF_YEAR)
        val sStr = if (sameYear) {
            "%02d/%02d %02d:%02d".format(
                sCal.get(Calendar.MONTH) + 1,
                sCal.get(Calendar.DAY_OF_MONTH),
                sCal.get(Calendar.HOUR_OF_DAY),
                sCal.get(Calendar.MINUTE)
            )
        } else {
            "%04d/%02d/%02d %02d:%02d".format(
                sCal.get(Calendar.YEAR),
                sCal.get(Calendar.MONTH) + 1,
                sCal.get(Calendar.DAY_OF_MONTH),
                sCal.get(Calendar.HOUR_OF_DAY),
                sCal.get(Calendar.MINUTE)
            )
        }
        val eStr = when {
            sameDay -> "%02d:%02d".format(eCal.get(Calendar.HOUR_OF_DAY), eCal.get(Calendar.MINUTE))
            sameYear -> "%02d/%02d %02d:%02d".format(
                eCal.get(Calendar.MONTH) + 1,
                eCal.get(Calendar.DAY_OF_MONTH),
                eCal.get(Calendar.HOUR_OF_DAY),
                eCal.get(Calendar.MINUTE)
            )
            else -> "%04d/%02d/%02d %02d:%02d".format(
                eCal.get(Calendar.YEAR),
                eCal.get(Calendar.MONTH) + 1,
                eCal.get(Calendar.DAY_OF_MONTH),
                eCal.get(Calendar.HOUR_OF_DAY),
                eCal.get(Calendar.MINUTE)
            )
        }
        return "$sStr – $eStr"
    }

    fun buildSnapshot(
        nowMillis: Long,
        scope: TimeScope,
        density: DisplayDensity,
        lifeConfig: LifeConfig,
        timeZone: TimeZone = TimeZone.getDefault(),
        weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
        customDuration: CustomDurationConfig = CustomDurationConfig()
    ): TimeSnapshot {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        val today = SimpleDate(year, month, day)
        val quarterHourIndex = minute / 15

        val (customStartMs, customEndMs) = if (scope == TimeScope.CUSTOM) {
            computeCustomRange(customDuration, nowMillis, timeZone)
        } else {
            0L to 0L
        }

        val (scopeStartDate, scopeEndDateExclusive, scopeTitle, scopeRangeText) = when (scope) {
            TimeScope.CUSTOM -> {
                val durLabel = customDuration.formatDurationLabel()
                Quadruple(
                    today,
                    today,
                    "自訂 $durLabel",
                    formatDateTimeRange(customStartMs, customEndMs, timeZone)
                )
            }
            TimeScope.QUARTER_HOUR -> {
                val hStr = twoDigit(hour)
                val qStartMin = twoDigit(quarterHourIndex * 15)
                val qEndStr = if (quarterHourIndex == 3) {
                    val nextH = if (hour == 23) "24" else twoDigit(hour + 1)
                    "$nextH:00"
                } else {
                    "$hStr:${twoDigit((quarterHourIndex + 1) * 15)}"
                }
                val end = addDays(today, 1)
                Quadruple(
                    today,
                    end,
                    "本刻",
                    "${today.formatSlash()} $hStr:$qStartMin – $qEndStr"
                )
            }
            TimeScope.HOUR -> {
                val hStr = twoDigit(hour)
                val nextHStr = if (hour == 23) "24" else twoDigit(hour + 1)
                val end = addDays(today, 1)
                Quadruple(today, end, "本時", "${today.formatSlash()} $hStr:00 – $nextHStr:00")
            }
            TimeScope.TODAY -> {
                val end = addDays(today, 1)
                Quadruple(today, end, "本日", "${today.formatSlash()} (${WEEKDAY_NAMES_CN[dayOfWeekMon1(today) - 1]})")
            }
            TimeScope.WEEK -> {
                val offset = dayOffsetInWeek(today, weekStartDay)
                val weekStart = addDays(today, -offset.toLong())
                val nextWeekStart = addDays(weekStart, 7)
                val weekEnd = addDays(weekStart, 6)
                Quadruple(weekStart, nextWeekStart, "本週", "${weekStart.formatMonthDay()} – ${weekEnd.formatMonthDay()}")
            }
            TimeScope.MONTH -> {
                val first = SimpleDate(year, month, 1)
                val last = SimpleDate(year, month, daysInMonth(year, month))
                val nextFirst = addDays(last, 1)
                Quadruple(first, nextFirst, MONTH_NAMES_CN[month - 1], "${first.formatSlash()} – ${last.formatSlash()}")
            }
            TimeScope.QUARTER -> {
                val q = (month - 1) / 3 + 1
                val startMonth = (q - 1) * 3 + 1
                val endMonth = startMonth + 2
                val first = SimpleDate(year, startMonth, 1)
                val last = SimpleDate(year, endMonth, daysInMonth(year, endMonth))
                val nextFirst = addDays(last, 1)
                Quadruple(first, nextFirst, "${year}年 第 ${q} 季", "${first.formatSlash()} – ${last.formatSlash()}")
            }
            TimeScope.YEAR -> {
                val first = SimpleDate(year, 1, 1)
                val last = SimpleDate(year, 12, 31)
                val nextFirst = SimpleDate(year + 1, 1, 1)
                val leapNote = if (isLeapYear(year)) "閏年 366 天" else "平年 365 天"
                Quadruple(first, nextFirst, "${year}年", "${first.formatSlash()} – ${last.formatSlash()} · $leapNote")
            }
            TimeScope.LIFE -> {
                val birth = lifeConfig.birthDate
                val endAge = lifeConfig.clampedExpectancy
                val endExclusive = addMonthsClamped(birth, endAge * 12)
                val endInclusive = addDays(endExclusive, -1)
                Quadruple(birth, endExclusive, "人生 $endAge 年", "${birth.formatSlash()} – ${endInclusive.formatSlash()}")
            }
        }

        val scopeStartMillis = when (scope) {
            TimeScope.CUSTOM -> customStartMs
            TimeScope.QUARTER_HOUR -> startOfQuarterHourMillis(today, hour, quarterHourIndex, timeZone)
            TimeScope.HOUR -> startOfHourMillis(today, hour, timeZone)
            else -> startOfDayMillis(scopeStartDate, timeZone)
        }
        val scopeEndMillis = when (scope) {
            TimeScope.CUSTOM -> customEndMs
            TimeScope.QUARTER_HOUR -> {
                if (quarterHourIndex == 3) {
                    if (hour == 23) startOfDayMillis(addDays(today, 1), timeZone)
                    else startOfHourMillis(today, hour + 1, timeZone)
                } else {
                    startOfQuarterHourMillis(today, hour, quarterHourIndex + 1, timeZone)
                }
            }
            TimeScope.HOUR -> {
                if (hour == 23) startOfDayMillis(addDays(today, 1), timeZone)
                else startOfHourMillis(today, hour + 1, timeZone)
            }
            else -> startOfDayMillis(scopeEndDateExclusive, timeZone)
        }
        val totalMillis = max(1L, scopeEndMillis - scopeStartMillis)
        val elapsedMillis = (nowMillis - scopeStartMillis).coerceIn(0L, totalMillis)
        val remainingMillis = (totalMillis - elapsedMillis).coerceAtLeast(0L)
        val overallProgress = elapsedMillis.toDouble() / totalMillis.toDouble()

        val segmentBuild = buildSegments(
            nowMillis = nowMillis,
            today = today,
            nowHour = hour,
            nowQuarterHourIndex = quarterHourIndex,
            scope = scope,
            density = density,
            scopeStartDate = scopeStartDate,
            scopeEndDateExclusive = scopeEndDateExclusive,
            scopeStartMillis = scopeStartMillis,
            scopeEndMillis = scopeEndMillis,
            lifeConfig = lifeConfig,
            timeZone = timeZone,
            weekStartDay = weekStartDay
        )

        val currentIdx = segmentBuild.segments.indexOfFirst { it.status == SegmentStatus.CURRENT }
            .let { idx ->
                when {
                    idx >= 0 -> idx
                    overallProgress >= 1.0 -> segmentBuild.segments.lastIndex
                    else -> -1
                }
            }

        val completedCount = segmentBuild.segments.count { it.status == SegmentStatus.PAST }
        val positionLabel = buildPositionLabel(
            scope = scope,
            density = density,
            today = today,
            hour = hour,
            minute = minute,
            lifeConfig = lifeConfig,
            customDuration = customDuration,
            currentSegment = segmentBuild.segments.getOrNull(currentIdx),
            totalUnits = segmentBuild.segments.size
        )

        return TimeSnapshot(
            nowMillis = nowMillis,
            nowYear = year,
            nowMonth = month,
            nowDay = day,
            nowHour = hour,
            nowMinute = minute,
            nowSecond = second,
            scope = scope,
            density = density,
            scopeTitle = scopeTitle,
            scopeRangeText = scopeRangeText,
            scopeStartMillis = scopeStartMillis,
            scopeEndMillis = scopeEndMillis,
            elapsedMillis = elapsedMillis,
            remainingMillis = remainingMillis,
            totalMillis = totalMillis,
            overallProgress = overallProgress,
            currentPositionLabel = positionLabel,
            elapsedFormatted = formatDuration(elapsedMillis, scope),
            remainingFormatted = formatDuration(remainingMillis, scope),
            segments = segmentBuild.segments,
            currentSegmentIndex = currentIdx,
            totalUnitCount = segmentBuild.segments.size,
            completedUnitCount = completedCount,
            gridGroupCount = segmentBuild.groupCount,
            gridMaxColumns = segmentBuild.maxColumns,
            isLeapYear = isLeapYear(year)
        )
    }

    private data class SegmentBuildResult(
        val segments: List<TimeSegment>,
        val groupCount: Int = 0,
        val maxColumns: Int = 0
    )

    private fun buildSegments(
        nowMillis: Long,
        today: SimpleDate,
        nowHour: Int,
        nowQuarterHourIndex: Int,
        scope: TimeScope,
        density: DisplayDensity,
        scopeStartDate: SimpleDate,
        scopeEndDateExclusive: SimpleDate,
        scopeStartMillis: Long,
        scopeEndMillis: Long,
        lifeConfig: LifeConfig,
        timeZone: TimeZone,
        weekStartDay: WeekStartDay
    ): SegmentBuildResult {
        val totalScopeMillis = max(1L, scopeEndMillis - scopeStartMillis).toDouble()

        fun makeSegment(
            index: Int,
            label: String,
            shortLabel: String,
            rangeText: String,
            startMs: Long,
            endMs: Long,
            groupIndex: Int = 0,
            groupLabel: String = "",
            indexInGroup: Int = index,
            isLeapNote: Boolean = false
        ): TimeSegment {
            val clampedStart = startMs.coerceIn(scopeStartMillis, scopeEndMillis)
            val clampedEnd = endMs.coerceIn(clampedStart, scopeEndMillis)
            val startFrac = ((clampedStart - scopeStartMillis).toDouble() / totalScopeMillis).toFloat()
            val endFrac = ((clampedEnd - scopeStartMillis).toDouble() / totalScopeMillis).toFloat()
            val duration = max(1L, endMs - startMs).toDouble()
            val progress = ((nowMillis - startMs).toDouble() / duration).coerceIn(0.0, 1.0)
            val status = when {
                nowMillis >= endMs -> SegmentStatus.PAST
                nowMillis < startMs -> SegmentStatus.FUTURE
                else -> SegmentStatus.CURRENT
            }
            return TimeSegment(
                index = index,
                label = label,
                shortLabel = shortLabel,
                rangeText = rangeText,
                startMillis = startMs,
                endMillis = endMs,
                startFraction = startFrac,
                endFraction = endFrac,
                progress = progress,
                status = status,
                groupIndex = groupIndex,
                groupLabel = groupLabel,
                indexInGroup = indexInGroup,
                isLeapNote = isLeapNote
            )
        }

        if (density == DisplayDensity.CONTINUOUS) {
            return SegmentBuildResult(emptyList(), 0, 0)
        }

        return when (scope) {
            TimeScope.CUSTOM -> {
                val (calField, unitName, prefix) = when (density) {
                    DisplayDensity.YEAR -> Triple(Calendar.YEAR, "年", "Y")
                    DisplayDensity.MONTH -> Triple(Calendar.MONTH, "月", "M")
                    DisplayDensity.WEEK -> Triple(Calendar.WEEK_OF_YEAR, "週", "W")
                    DisplayDensity.DAY -> Triple(Calendar.DAY_OF_MONTH, "天", "D")
                    DisplayDensity.HOUR -> Triple(Calendar.HOUR_OF_DAY, "時", "H")
                    DisplayDensity.QUARTER_HOUR -> Triple(Calendar.MINUTE, "刻", "Q")
                    DisplayDensity.MINUTE -> Triple(Calendar.MINUTE, "分", "")
                    else -> return SegmentBuildResult(emptyList())
                }
                val stepAmount = if (density == DisplayDensity.QUARTER_HOUR) 15 else 1
                val list = ArrayList<TimeSegment>()
                val cursor = Calendar.getInstance(timeZone).apply { timeInMillis = scopeStartMillis }
                var idx = 0
                val maxSegments = 450
                while (cursor.timeInMillis < scopeEndMillis && idx < maxSegments) {
                    val segStart = cursor.timeInMillis
                    cursor.add(calField, stepAmount)
                    val segEnd = cursor.timeInMillis.coerceAtMost(scopeEndMillis)
                    val num = idx + 1
                    val shortLbl = when {
                        prefix.isEmpty() -> twoDigit(num)
                        else -> "$prefix$num"
                    }
                    list += makeSegment(
                        index = idx,
                        label = "第 $num $unitName",
                        shortLabel = shortLbl,
                        rangeText = formatDateTimeRange(segStart, segEnd, timeZone),
                        startMs = segStart,
                        endMs = segEnd,
                        groupIndex = 0,
                        indexInGroup = idx
                    )
                    idx++
                }
                SegmentBuildResult(list, groupCount = 1, maxColumns = 10)
            }

            TimeScope.QUARTER_HOUR -> when (density) {
                DisplayDensity.MINUTE -> {
                    val list = ArrayList<TimeSegment>(15)
                    val datePrefix = today.formatMonthDay()
                    val span = max(1L, scopeEndMillis - scopeStartMillis)
                    val baseMin = nowQuarterHourIndex * 15
                    val hStr = twoDigit(nowHour)
                    val nextHStr = if (nowHour == 23) "24" else twoDigit(nowHour + 1)
                    for (m in 0 until 15) {
                        val absMin = baseMin + m
                        val startMs = scopeStartMillis + (span * m) / 15L
                        val endMs = if (m == 14) scopeEndMillis else scopeStartMillis + (span * (m + 1)) / 15L
                        val mStr = twoDigit(absMin)
                        val endLabel = if (absMin == 59) "$nextHStr:00" else "$hStr:${twoDigit(absMin + 1)}"
                        val timeLabel = "$hStr:$mStr"
                        list += makeSegment(
                            index = m,
                            label = timeLabel,
                            shortLabel = mStr,
                            rangeText = "$datePrefix $timeLabel – $endLabel",
                            startMs = startMs,
                            endMs = endMs,
                            groupIndex = 0,
                            indexInGroup = m
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 5)
                }
                else -> SegmentBuildResult(emptyList())
            }

            TimeScope.HOUR -> when (density) {
                DisplayDensity.QUARTER_HOUR -> {
                    val list = ArrayList<TimeSegment>(4)
                    val datePrefix = today.formatMonthDay()
                    val hSpan = max(1L, scopeEndMillis - scopeStartMillis)
                    val hStr = twoDigit(nowHour)
                    val nextHStr = if (nowHour == 23) "24" else twoDigit(nowHour + 1)
                    for (q in 0 until 4) {
                        val startMs = scopeStartMillis + (hSpan * q) / 4L
                        val endMs = if (q == 3) scopeEndMillis else scopeStartMillis + (hSpan * (q + 1)) / 4L
                        val startMinStr = twoDigit(q * 15)
                        val endLabel = if (q == 3) "$nextHStr:00" else "$hStr:${twoDigit((q + 1) * 15)}"
                        list += makeSegment(
                            index = q,
                            label = "第 ${q + 1} 刻",
                            shortLabel = "${q + 1}刻",
                            rangeText = "$datePrefix $hStr:$startMinStr – $endLabel",
                            startMs = startMs,
                            endMs = endMs,
                            groupIndex = 0,
                            indexInGroup = q
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 2)
                }
                DisplayDensity.MINUTE -> {
                    val list = ArrayList<TimeSegment>(60)
                    val datePrefix = today.formatMonthDay()
                    val hSpan = max(1L, scopeEndMillis - scopeStartMillis)
                    val hStr = twoDigit(nowHour)
                    val nextHStr = if (nowHour == 23) "24" else twoDigit(nowHour + 1)
                    for (m in 0 until 60) {
                        val startMs = scopeStartMillis + (hSpan * m) / 60L
                        val endMs = if (m == 59) scopeEndMillis else scopeStartMillis + (hSpan * (m + 1)) / 60L
                        val mStr = twoDigit(m)
                        val endLabel = if (m == 59) "$nextHStr:00" else "$hStr:${twoDigit(m + 1)}"
                        val timeLabel = "$hStr:$mStr"
                        list += makeSegment(
                            index = m,
                            label = timeLabel,
                            shortLabel = mStr,
                            rangeText = "$datePrefix $timeLabel – $endLabel",
                            startMs = startMs,
                            endMs = endMs,
                            groupIndex = 0,
                            indexInGroup = m
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 10)
                }
                else -> SegmentBuildResult(emptyList())
            }

            TimeScope.TODAY -> when (density) {
                DisplayDensity.MINUTE -> {
                    val list = ArrayList<TimeSegment>(1440)
                    val datePrefix = today.formatMonthDay()
                    var idx = 0
                    for (h in 0 until 24) {
                        val hStart = startOfHourMillis(today, h, timeZone)
                        val hEnd = if (h == 23) scopeEndMillis else startOfHourMillis(today, h + 1, timeZone)
                        val hSpan = max(1L, hEnd - hStart)
                        val hStr = twoDigit(h)
                        val nextHStr = if (h == 23) "24" else twoDigit(h + 1)
                        val groupLabel = if (h % 3 == 0) hStr else ""
                        for (m in 0 until 60) {
                            val startMs = hStart + (hSpan * m) / 60L
                            val endMs = if (m == 59) hEnd else hStart + (hSpan * (m + 1)) / 60L
                            val mStr = twoDigit(m)
                            val endLabel = if (m == 59) "$nextHStr:00" else "$hStr:${twoDigit(m + 1)}"
                            val timeLabel = "$hStr:$mStr"
                            list += makeSegment(
                                index = idx++,
                                label = timeLabel,
                                shortLabel = timeLabel,
                                rangeText = "$datePrefix $timeLabel – $endLabel",
                                startMs = startMs,
                                endMs = endMs,
                                groupIndex = h,
                                groupLabel = groupLabel,
                                indexInGroup = m
                            )
                        }
                    }
                    SegmentBuildResult(list, groupCount = 24, maxColumns = 60)
                }
                DisplayDensity.QUARTER_HOUR -> {
                    val list = ArrayList<TimeSegment>(96)
                    val datePrefix = today.formatMonthDay()
                    var idx = 0
                    for (h in 0 until 24) {
                        val hStart = startOfHourMillis(today, h, timeZone)
                        val hEnd = if (h == 23) scopeEndMillis else startOfHourMillis(today, h + 1, timeZone)
                        val hSpan = max(1L, hEnd - hStart)
                        val hStr = twoDigit(h)
                        val nextHStr = if (h == 23) "24" else twoDigit(h + 1)
                        val groupLabel = if (h % 3 == 0) hStr else ""
                        for (q in 0 until 4) {
                            val startMs = hStart + (hSpan * q) / 4L
                            val endMs = if (q == 3) hEnd else hStart + (hSpan * (q + 1)) / 4L
                            val startMinStr = twoDigit(q * 15)
                            val endLabel = if (q == 3) "$nextHStr:00" else "$hStr:${twoDigit((q + 1) * 15)}"
                            list += makeSegment(
                                index = idx++,
                                label = "$hStr:$startMinStr · 第 ${q + 1} 刻",
                                shortLabel = "${q + 1}刻",
                                rangeText = "$datePrefix $hStr:$startMinStr – $endLabel",
                                startMs = startMs,
                                endMs = endMs,
                                groupIndex = h,
                                groupLabel = groupLabel,
                                indexInGroup = q
                            )
                        }
                    }
                    SegmentBuildResult(list, groupCount = 24, maxColumns = 4)
                }
                DisplayDensity.HOUR -> {
                    // 24 hours
                    val list = ArrayList<TimeSegment>(24)
                    for (h in 0 until 24) {
                        val startMs = startOfHourMillis(today, h, timeZone)
                        val endMs = if (h == 23) scopeEndMillis else startOfHourMillis(today, h + 1, timeZone)
                        val endHourLabel = if (h == 23) "24:00" else "%02d:00".format(h + 1)
                        list += makeSegment(
                            index = h,
                            label = "%02d 時".format(h),
                            shortLabel = "%02d".format(h),
                            rangeText = "${today.formatMonthDay()} %02d:00 – $endHourLabel".format(h),
                            startMs = startMs,
                            endMs = endMs,
                            groupIndex = 0,
                            indexInGroup = h
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 6)
                }
                else -> SegmentBuildResult(emptyList())
            }

            TimeScope.WEEK -> when (density) {
                DisplayDensity.DAY -> {
                    val list = ArrayList<TimeSegment>(7)
                    for (d in 0 until 7) {
                        val date = addDays(scopeStartDate, d.toLong())
                        val next = addDays(date, 1)
                        val startMs = startOfDayMillis(date, timeZone)
                        val endMs = startOfDayMillis(next, timeZone)
                        val dowName = weekdayName(date)
                        list += makeSegment(
                            index = d,
                            label = "$dowName · ${date.formatShortCn()}",
                            shortLabel = dowName,
                            rangeText = "${date.formatSlash()} 00:00 – 24:00",
                            startMs = startMs,
                            endMs = endMs,
                            groupIndex = 0,
                            indexInGroup = d
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 7)
                }
                DisplayDensity.HOUR -> {
                    val list = ArrayList<TimeSegment>(168)
                    var idx = 0
                    for (d in 0 until 7) {
                        val date = addDays(scopeStartDate, d.toLong())
                        val nextDate = addDays(date, 1)
                        val nextDayStart = startOfDayMillis(nextDate, timeZone)
                        val dowName = weekdayName(date)
                        for (h in 0 until 24) {
                            val startMs = startOfHourMillis(date, h, timeZone)
                            val endMs = if (h == 23) nextDayStart else startOfHourMillis(date, h + 1, timeZone)
                            val endStr = if (h == 23) "24:00" else "%02d:00".format(h + 1)
                            list += makeSegment(
                                index = idx++,
                                label = "$dowName %02d:00".format(h),
                                shortLabel = "%02d".format(h),
                                rangeText = "${date.formatSlash()} %02d:00 – $endStr".format(h),
                                startMs = startMs,
                                endMs = endMs,
                                groupIndex = d,
                                groupLabel = dowName.removePrefix("週"),
                                indexInGroup = h
                            )
                        }
                    }
                    SegmentBuildResult(list, groupCount = 7, maxColumns = 24)
                }
                else -> SegmentBuildResult(emptyList())
            }

            TimeScope.MONTH -> when (density) {
                DisplayDensity.WEEK -> {
                    val list = ArrayList<TimeSegment>(6)
                    var cursor = scopeStartDate
                    var w = 1
                    while (cursor < scopeEndDateExclusive) {
                        val daysToEndOfWeek = 6 - dayOffsetInWeek(cursor, weekStartDay)
                        val rawEndExclusive = addDays(cursor, (daysToEndOfWeek + 1).toLong())
                        val endExclusive = if (rawEndExclusive > scopeEndDateExclusive) scopeEndDateExclusive else rawEndExclusive
                        val endInclusive = addDays(endExclusive, -1)
                        val startMs = startOfDayMillis(cursor, timeZone)
                        val endMs = startOfDayMillis(endExclusive, timeZone)
                        list += makeSegment(
                            index = w - 1,
                            label = "本月第 $w 週",
                            shortLabel = "W$w",
                            rangeText = "${cursor.formatSlash()} – ${endInclusive.formatSlash()}",
                            startMs = startMs,
                            endMs = endMs
                        )
                        cursor = endExclusive
                        w++
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = list.size)
                }
                DisplayDensity.DAY -> {
                    val days = daysInMonth(today.year, today.month)
                    val list = ArrayList<TimeSegment>(days)
                    var weekIdx = 0
                    for (d in 1..days) {
                        val date = SimpleDate(today.year, today.month, d)
                        if (d > 1 && dayOffsetInWeek(date, weekStartDay) == 0) {
                            weekIdx++
                        }
                        val next = addDays(date, 1)
                        val dowName = WEEKDAY_NAMES_CN[dayOfWeekMon1(date) - 1]
                        list += makeSegment(
                            index = d - 1,
                            label = "${today.month}月${d}日 ($dowName)",
                            shortLabel = "$d",
                            rangeText = "${date.formatSlash()} 00:00 – 24:00",
                            startMs = startOfDayMillis(date, timeZone),
                            endMs = startOfDayMillis(next, timeZone),
                            groupIndex = weekIdx,
                            indexInGroup = d - 1
                        )
                    }
                    SegmentBuildResult(list, groupCount = weekIdx + 1, maxColumns = 7)
                }
                else -> SegmentBuildResult(emptyList())
            }

            TimeScope.QUARTER -> when (density) {
                DisplayDensity.MONTH -> {
                    val list = ArrayList<TimeSegment>(3)
                    val startMonth = scopeStartDate.month
                    for (i in 0 until 3) {
                        val m = startMonth + i
                        val days = daysInMonth(today.year, m)
                        val first = SimpleDate(today.year, m, 1)
                        val last = SimpleDate(today.year, m, days)
                        val next = addDays(last, 1)
                        list += makeSegment(
                            index = i,
                            label = "${MONTH_NAMES_CN[m - 1]} ($days 天)",
                            shortLabel = "${m}月",
                            rangeText = "${first.formatSlash()} – ${last.formatSlash()}",
                            startMs = startOfDayMillis(first, timeZone),
                            endMs = startOfDayMillis(next, timeZone),
                            isLeapNote = m == 2 && isLeapYear(today.year)
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 3)
                }
                DisplayDensity.WEEK -> {
                    val list = ArrayList<TimeSegment>(14)
                    var cursor = scopeStartDate
                    var w = 1
                    while (cursor < scopeEndDateExclusive) {
                        val daysToEndOfWeek = 6 - dayOffsetInWeek(cursor, weekStartDay)
                        val rawEndExclusive = addDays(cursor, (daysToEndOfWeek + 1).toLong())
                        val endExclusive = if (rawEndExclusive > scopeEndDateExclusive) scopeEndDateExclusive else rawEndExclusive
                        val endInclusive = addDays(endExclusive, -1)
                        list += makeSegment(
                            index = w - 1,
                            label = "本季第 $w 週",
                            shortLabel = "W$w",
                            rangeText = "${cursor.formatSlash()} – ${endInclusive.formatSlash()}",
                            startMs = startOfDayMillis(cursor, timeZone),
                            endMs = startOfDayMillis(endExclusive, timeZone)
                        )
                        cursor = endExclusive
                        w++
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 7)
                }
                DisplayDensity.DAY -> {
                    val list = ArrayList<TimeSegment>(92)
                    val startMonth = scopeStartDate.month
                    var idx = 0
                    for (i in 0 until 3) {
                        val m = startMonth + i
                        val days = daysInMonth(today.year, m)
                        for (d in 1..days) {
                            val date = SimpleDate(today.year, m, d)
                            val next = addDays(date, 1)
                            val dowName = WEEKDAY_NAMES_CN[dayOfWeekMon1(date) - 1]
                            list += makeSegment(
                                index = idx++,
                                label = "${m}月${d}日 ($dowName)",
                                shortLabel = "$d",
                                rangeText = "${date.formatSlash()} 00:00 – 24:00",
                                startMs = startOfDayMillis(date, timeZone),
                                endMs = startOfDayMillis(next, timeZone),
                                groupIndex = i,
                                groupLabel = "${m}月",
                                indexInGroup = d - 1
                            )
                        }
                    }
                    SegmentBuildResult(list, groupCount = 3, maxColumns = 31)
                }
                else -> SegmentBuildResult(emptyList())
            }

            TimeScope.YEAR -> when (density) {
                DisplayDensity.QUARTER -> {
                    val list = ArrayList<TimeSegment>(4)
                    for (q in 0 until 4) {
                        val startM = q * 3 + 1
                        val endM = startM + 2
                        val first = SimpleDate(today.year, startM, 1)
                        val last = SimpleDate(today.year, endM, daysInMonth(today.year, endM))
                        val next = addDays(last, 1)
                        val days = (toEpochDay(next.year, next.month, next.day) - toEpochDay(first.year, first.month, first.day)).toInt()
                        list += makeSegment(
                            index = q,
                            label = "第 ${q + 1} 季 ($days 天)",
                            shortLabel = "Q${q + 1}",
                            rangeText = "${first.formatSlash()} – ${last.formatSlash()}",
                            startMs = startOfDayMillis(first, timeZone),
                            endMs = startOfDayMillis(next, timeZone)
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 4)
                }
                DisplayDensity.MONTH -> {
                    val list = ArrayList<TimeSegment>(12)
                    for (m in 1..12) {
                        val days = daysInMonth(today.year, m)
                        val first = SimpleDate(today.year, m, 1)
                        val last = SimpleDate(today.year, m, days)
                        val next = addDays(last, 1)
                        list += makeSegment(
                            index = m - 1,
                            label = "${MONTH_NAMES_CN[m - 1]} ($days 天)",
                            shortLabel = "${m}月",
                            rangeText = "${first.formatSlash()} – ${last.formatSlash()}",
                            startMs = startOfDayMillis(first, timeZone),
                            endMs = startOfDayMillis(next, timeZone),
                            isLeapNote = m == 2 && isLeapYear(today.year)
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 4)
                }
                DisplayDensity.WEEK -> {
                    // Exact 52 or 53 weeks per year respecting selected weekStartDay
                    val weekCount = weeksInYear(today.year, weekStartDay)
                    val w1Start = week1Start(today.year, weekStartDay)
                    val list = ArrayList<TimeSegment>(weekCount)
                    for (w in 0 until weekCount) {
                        val startDate = addDays(w1Start, (w * 7).toLong())
                        val endExclusive = addDays(startDate, 7)
                        val endInclusive = addDays(startDate, 6)
                        list += makeSegment(
                            index = w,
                            label = "${today.year} 第 ${w + 1} 週",
                            shortLabel = "W${w + 1}",
                            rangeText = "${startDate.formatSlash()} – ${endInclusive.formatSlash()}",
                            startMs = startOfDayMillis(startDate, timeZone),
                            endMs = startOfDayMillis(endExclusive, timeZone)
                        )
                    }
                    SegmentBuildResult(list, groupCount = 1, maxColumns = 13)
                }
                DisplayDensity.DAY -> {
                    // Grouped into 12 month rows so Feb 28/29 and 30/31 day lengths stand out clearly.
                    val list = ArrayList<TimeSegment>(daysInYear(today.year))
                    var idx = 0
                    for (m in 1..12) {
                        val days = daysInMonth(today.year, m)
                        for (d in 1..days) {
                            val date = SimpleDate(today.year, m, d)
                            val next = addDays(date, 1)
                            val dowName = WEEKDAY_NAMES_CN[dayOfWeekMon1(date) - 1]
                            list += makeSegment(
                                index = idx++,
                                label = "${m}月${d}日 ($dowName)",
                                shortLabel = "$m/$d",
                                rangeText = "${date.formatSlash()} 00:00 – 24:00",
                                startMs = startOfDayMillis(date, timeZone),
                                endMs = startOfDayMillis(next, timeZone),
                                groupIndex = m - 1,
                                groupLabel = "${m}",
                                indexInGroup = d - 1,
                                isLeapNote = m == 2 && d == 29
                            )
                        }
                    }
                    SegmentBuildResult(list, groupCount = 12, maxColumns = 31)
                }
                else -> SegmentBuildResult(emptyList())
            }

            TimeScope.LIFE -> {
                val birth = lifeConfig.birthDate
                val expectancy = lifeConfig.clampedExpectancy
                when (density) {
                    DisplayDensity.YEAR -> {
                        val list = ArrayList<TimeSegment>(expectancy)
                        for (age in 0 until expectancy) {
                            val start = addMonthsClamped(birth, age * 12)
                            val endExclusive = addMonthsClamped(birth, (age + 1) * 12)
                            val endInclusive = addDays(endExclusive, -1)
                            list += makeSegment(
                                index = age,
                                label = "$age 歲 (${start.year})",
                                shortLabel = "$age",
                                rangeText = "${start.formatSlash()} – ${endInclusive.formatSlash()}",
                                startMs = startOfDayMillis(start, timeZone),
                                endMs = startOfDayMillis(endExclusive, timeZone),
                                groupIndex = age / 10,
                                indexInGroup = age % 10
                            )
                        }
                        SegmentBuildResult(list, groupCount = (expectancy + 9) / 10, maxColumns = 10)
                    }
                    DisplayDensity.QUARTER -> {
                        val total = expectancy * 4
                        val list = ArrayList<TimeSegment>(total)
                        var idx = 0
                        for (age in 0 until expectancy) {
                            for (q in 0 until 4) {
                                val start = addMonthsClamped(birth, age * 12 + q * 3)
                                val endExclusive = addMonthsClamped(birth, age * 12 + (q + 1) * 3)
                                val endInclusive = addDays(endExclusive, -1)
                                list += makeSegment(
                                    index = idx++,
                                    label = "$age 歲 · 第 ${q + 1} 季",
                                    shortLabel = "Q${q + 1}",
                                    rangeText = "${start.formatSlash()} – ${endInclusive.formatSlash()}",
                                    startMs = startOfDayMillis(start, timeZone),
                                    endMs = startOfDayMillis(endExclusive, timeZone),
                                    groupIndex = age,
                                    groupLabel = if (age % 10 == 0) "$age" else "",
                                    indexInGroup = q
                                )
                            }
                        }
                        SegmentBuildResult(list, groupCount = expectancy, maxColumns = 4)
                    }
                    DisplayDensity.MONTH -> {
                        val total = expectancy * 12
                        val list = ArrayList<TimeSegment>(total)
                        var idx = 0
                        for (age in 0 until expectancy) {
                            for (m in 0 until 12) {
                                val start = addMonthsClamped(birth, age * 12 + m)
                                val endExclusive = addMonthsClamped(birth, age * 12 + m + 1)
                                val endInclusive = addDays(endExclusive, -1)
                                list += makeSegment(
                                    index = idx++,
                                    label = "$age 歲 · ${start.year}年${start.month}月",
                                    shortLabel = "${start.month}月",
                                    rangeText = "${start.formatSlash()} – ${endInclusive.formatSlash()}",
                                    startMs = startOfDayMillis(start, timeZone),
                                    endMs = startOfDayMillis(endExclusive, timeZone),
                                    groupIndex = age,
                                    groupLabel = if (age % 10 == 0) "$age" else "",
                                    indexInGroup = m
                                )
                            }
                        }
                        SegmentBuildResult(list, groupCount = expectancy, maxColumns = 12)
                    }
                    DisplayDensity.WEEK -> {
                        // 52 weeks per life year row for crisp, fluid 4,000+ cell rendering.
                        // Final week in each life year absorbs the 1-2 remainder days cleanly.
                        val total = expectancy * 52
                        val list = ArrayList<TimeSegment>(total)
                        var idx = 0
                        for (age in 0 until expectancy) {
                            val yearStart = addMonthsClamped(birth, age * 12)
                            val yearEndExclusive = addMonthsClamped(birth, (age + 1) * 12)
                            for (w in 0 until 52) {
                                val start = addDays(yearStart, (w * 7).toLong())
                                val endExclusive = if (w == 51) yearEndExclusive else addDays(start, 7)
                                val endInclusive = addDays(endExclusive, -1)
                                list += makeSegment(
                                    index = idx++,
                                    label = "$age 歲 · 第 ${w + 1} 週",
                                    shortLabel = "W${w + 1}",
                                    rangeText = "${start.formatSlash()} – ${endInclusive.formatSlash()}",
                                    startMs = startOfDayMillis(start, timeZone),
                                    endMs = startOfDayMillis(endExclusive, timeZone),
                                    groupIndex = age,
                                    groupLabel = if (age % 10 == 0) "$age" else "",
                                    indexInGroup = w
                                )
                            }
                        }
                        SegmentBuildResult(list, groupCount = expectancy, maxColumns = 52)
                    }
                    else -> SegmentBuildResult(emptyList())
                }
            }
        }
    }

    private fun buildPositionLabel(
        scope: TimeScope,
        density: DisplayDensity,
        today: SimpleDate,
        hour: Int,
        minute: Int,
        lifeConfig: LifeConfig,
        customDuration: CustomDurationConfig,
        currentSegment: TimeSegment?,
        totalUnits: Int
    ): String {
        if (currentSegment != null && density != DisplayDensity.CONTINUOUS) {
            return "${currentSegment.shortLabel} · ${currentSegment.index + 1}/$totalUnits"
        }
        return when (scope) {
            TimeScope.CUSTOM -> customDuration.formatDurationLabel()
            TimeScope.QUARTER_HOUR -> "${twoDigit(hour)}:${twoDigit(minute)}"
            TimeScope.HOUR -> "${twoDigit(hour)}:${twoDigit(minute)}"
            TimeScope.TODAY -> "%02d:%02d".format(hour, minute)
            TimeScope.WEEK -> "${WEEKDAY_NAMES_CN[dayOfWeekMon1(today) - 1]} · ${today.formatMonthDay()}"
            TimeScope.MONTH -> "${today.month}月${today.day}日"
            TimeScope.QUARTER -> "Q${(today.month - 1) / 3 + 1} · ${today.month}月${today.day}日"
            TimeScope.YEAR -> "${today.year} · ${today.month}月${today.day}日"
            TimeScope.LIFE -> {
                val age = computeExactAgeYears(lifeConfig.birthDate, today)
                "$age / ${lifeConfig.clampedExpectancy} 歲"
            }
        }
    }

    fun computeExactAgeYears(birth: SimpleDate, today: SimpleDate): Int {
        if (today < birth) return 0
        var years = today.year - birth.year
        val hadBirthday = today.month > birth.month ||
            (today.month == birth.month && today.day >= birth.day)
        if (!hadBirthday) years--
        return years.coerceAtLeast(0)
    }

    fun formatDuration(millis: Long, scope: TimeScope): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val seconds = totalSeconds % 60
        val totalMinutes = totalSeconds / 60
        val minutes = totalMinutes % 60
        val totalHours = totalMinutes / 60
        val hours = totalHours % 24
        val days = totalHours / 24

        return when (scope) {
            TimeScope.CUSTOM -> when {
                days >= 365 -> {
                    val wholeYears = floor(days / 365.2425).toLong()
                    val remDays = (days - wholeYears * 365.2425).toLong().coerceAtLeast(0L)
                    "${wholeYears}年 ${remDays}天 %02d:%02d".format(hours, minutes)
                }
                days > 0 -> "${days}天 %02d:%02d:%02d".format(hours, minutes, seconds)
                totalHours > 0 -> "%02d:%02d:%02d".format(totalHours, minutes, seconds)
                else -> "%02d:%02d".format(minutes, seconds)
            }
            TimeScope.QUARTER_HOUR -> "%02d:%02d".format(minutes, seconds)
            TimeScope.HOUR -> if (totalHours > 0) "%02d:%02d:%02d".format(totalHours, minutes, seconds)
            else "%02d:%02d".format(minutes, seconds)
            TimeScope.TODAY -> "%02d:%02d:%02d".format(totalHours, minutes, seconds)
            TimeScope.LIFE -> {
                val years = days / 365.2425
                val wholeYears = floor(years).toLong()
                val remDays = (days - wholeYears * 365.2425).toLong().coerceAtLeast(0L)
                "${wholeYears}年 ${remDays}天 %02d:%02d".format(hours, minutes)
            }
            TimeScope.WEEK -> {
                if (days > 0) "${days}天 %02d:%02d:%02d".format(hours, minutes, seconds)
                else "%02d:%02d:%02d".format(hours, minutes, seconds)
            }
            else -> "${days}天 %02d:%02d:%02d".format(hours, minutes, seconds)
        }
    }

    fun formatCompactRemaining(millis: Long, scope: TimeScope): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val seconds = totalSeconds % 60
        val totalMinutes = totalSeconds / 60
        val minutes = totalMinutes % 60
        val totalHours = totalMinutes / 60
        val hours = totalHours % 24
        val days = totalHours / 24

        return when (scope) {
            TimeScope.CUSTOM -> when {
                days >= 365 -> {
                    val years = floor(days / 365.2425).toLong()
                    val remDays = (days - years * 365.2425).toLong().coerceAtLeast(0L)
                    "剩餘 ${years}年 ${remDays}天"
                }
                days > 0 -> "剩餘 ${days}天 %02d時".format(hours)
                totalHours > 0 -> "剩餘 %02d時 %02d分".format(totalHours, minutes)
                else -> "剩餘 %02d:%02d".format(minutes, seconds)
            }
            TimeScope.QUARTER_HOUR -> "剩餘 %02d:%02d".format(minutes, seconds)
            TimeScope.HOUR -> if (totalHours > 0) "剩餘 %02d:%02d:%02d".format(totalHours, minutes, seconds)
            else "剩餘 %02d:%02d".format(minutes, seconds)
            TimeScope.TODAY -> "剩餘 %02d:%02d:%02d".format(totalHours, minutes, seconds)
            TimeScope.LIFE -> {
                val years = floor(days / 365.2425).toLong()
                val remDays = (days - years * 365.2425).toLong().coerceAtLeast(0L)
                "剩餘 ${years}年 ${remDays}天"
            }
            else -> if (days > 0) "剩餘 ${days}天 %02d時".format(hours)
            else "剩餘 %02d時 %02d分".format(hours, minutes)
        }
    }

    fun effectivePercentProgress(progress: Double, mode: PercentDisplayMode): Double {
        val clamped = if (progress.isFinite()) progress.coerceIn(0.0, 1.0) else 0.0
        return if (mode == PercentDisplayMode.REMAINING) 1.0 - clamped else clamped
    }

    fun formatPercentForMode(
        progress: Double,
        mode: PercentDisplayMode,
        decimals: Int = 2
    ): String = formatPercent(effectivePercentProgress(progress, mode), decimals)

    fun formatPercent(progress: Double, decimals: Int = 2): String {
        val clamped = if (progress.isFinite()) progress.coerceIn(0.0, 1.0) else 0.0
        val truncated = BigDecimal.valueOf(clamped)
            .movePointRight(2)
            .setScale(decimals, RoundingMode.FLOOR)
        return "${truncated.toPlainString()}%"
    }

    private fun twoDigit(value: Int): String = if (value < 10) "0$value" else value.toString()

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
