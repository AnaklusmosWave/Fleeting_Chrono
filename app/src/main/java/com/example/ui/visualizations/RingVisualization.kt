package com.example.ui.visualizations

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.example.engine.TimeCalendarEngine
import com.example.model.DisplayDensity
import com.example.model.PercentDisplayMode
import com.example.model.TimeSnapshot
import com.example.ui.theme.LocalSuiShiPalette
import com.example.ui.theme.NumericTextStyles
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun RingVisualization(
    snapshot: TimeSnapshot,
    inspectedSegmentIndex: Int?,
    onSelectSegment: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    showScaleLabels: Boolean = true,
    percentDecimals: Int = 2,
    percentDisplayMode: PercentDisplayMode = PercentDisplayMode.ELAPSED,
    showElapsedRemaining: Boolean = true
) {
    val palette = LocalSuiShiPalette.current
    val currentInspected by rememberUpdatedState(inspectedSegmentIndex)
    val currentSegments by rememberUpdatedState(snapshot.segments)

    val labelPaint = remember(palette.inkMuted) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            color = palette.inkMuted.toArgb()
        }
    }

    val activeLabelPaint = remember(palette.sandDeep, palette.isDark, palette.sand) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = (if (palette.isDark) palette.sand else palette.sandDeep).toArgb()
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val containerSize = min(maxWidth, maxHeight).coerceAtLeast(180.dp)
        val ringBoxSize = (containerSize * 0.90f).coerceAtMost(360.dp)

        fun hitTestRing(offset: Offset, size: Size): Int? {
            val segments = currentSegments
            if (segments.isEmpty()) return null
            val cx = size.width / 2f
            val cy = size.height / 2f
            val dx = offset.x - cx
            val dy = offset.y - cy
            val dist = hypot(dx, dy)
            val outerR = minOf(size.width, size.height) / 2f
            // Generous touch annulus covering track and outer bezel ticks
            if (dist < outerR * 0.42f || dist > outerR * 1.05f) return null
            // Convert angle so 12 o'clock (-PI/2) is 0.0, clockwise to 1.0
            var angle = atan2(dy.toDouble(), dx.toDouble()) + PI / 2.0
            if (angle < 0) angle += 2.0 * PI
            val frac = (angle / (2.0 * PI)).toFloat().coerceIn(0f, 0.999999f)
            return segments.indexOfFirst { frac >= it.startFraction && frac < it.endFraction }
                .takeIf { it >= 0 }
                ?: segments.lastIndex
        }

        val percentText = TimeCalendarEngine.formatPercentForMode(
            snapshot.overallProgress,
            percentDisplayMode,
            decimals = percentDecimals
        )
        val remainingText = TimeCalendarEngine.formatCompactRemaining(snapshot.remainingMillis, snapshot.scope)
        val progressA11yLabel = if (percentDisplayMode == PercentDisplayMode.REMAINING) "剩餘" else "進度"

        Canvas(
            modifier = Modifier
                .size(ringBoxSize)
                .semantics {
                    contentDescription = "${snapshot.scopeTitle} $progressA11yLabel $percentText"
                }
                .pointerInput(snapshot.scope, snapshot.density, snapshot.segments.size) {
                    detectTapGestures { offset ->
                        val hit = hitTestRing(offset, Size(size.width.toFloat(), size.height.toFloat()))
                        if (hit != null) {
                            onSelectSegment(if (hit == currentInspected) null else hit)
                        } else {
                            onSelectSegment(null)
                        }
                    }
                }
                .pointerInput(snapshot.scope, snapshot.density, snapshot.segments.size) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val hit = hitTestRing(offset, Size(size.width.toFloat(), size.height.toFloat()))
                            if (hit != null) onSelectSegment(hit)
                        },
                        onDrag = { change, _ ->
                            val hit = hitTestRing(change.position, Size(size.width.toFloat(), size.height.toFloat()))
                            if (hit != null) onSelectSegment(hit)
                        }
                    )
                }
        ) {
            val minDim = minOf(size.width, size.height)
            val cx = size.width / 2f
            val cy = size.height / 2f
            val isWeekHour = snapshot.scope == com.example.model.TimeScope.WEEK &&
                snapshot.density == DisplayDensity.HOUR
            val isMonthDay = snapshot.scope == com.example.model.TimeScope.MONTH &&
                snapshot.density == DisplayDensity.DAY
            val showLabels = showScaleLabels &&
                snapshot.density != DisplayDensity.CONTINUOUS &&
                (snapshot.segments.size in 2..12 || isWeekHour || isMonthDay)
            val hasOuterTicks = snapshot.segments.isNotEmpty() && snapshot.density != DisplayDensity.CONTINUOUS

            val ringRadius = minDim * when {
                showLabels -> 0.37f
                hasOuterTicks -> 0.40f
                else -> 0.43f
            }
            val strokeWidth = minDim * 0.048f
            val arcTopLeft = Offset(cx - ringRadius, cy - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

            // 1. Subtle recessed base hairline ring
            drawCircle(
                color = palette.hairline.copy(alpha = 0.55f),
                radius = ringRadius + strokeWidth * 0.65f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = palette.hairline.copy(alpha = 0.45f),
                radius = ringRadius - strokeWidth * 0.65f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )

            // 2. Main background track
            drawArc(
                color = palette.track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            )

            // 3. Highlight inspected segment (subtle backing wash before/over progress)
            val inspected = inspectedSegmentIndex?.let { snapshot.segments.getOrNull(it) }
            if (inspected != null) {
                val startDeg = -90f + inspected.startFraction * 360f
                val sweepDeg = ((inspected.endFraction - inspected.startFraction) * 360f).coerceAtLeast(1.2f)
                drawArc(
                    color = palette.selectedHighlight.copy(alpha = 0.16f),
                    startAngle = startDeg,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth * 1.48f, cap = StrokeCap.Butt)
                )
            }

            // 4. Seamless continuous progress arc
            val progressSweep = (snapshot.overallProgress * 360.0).toFloat().coerceIn(0f, 360f)
            if (progressSweep > 0.05f) {
                drawArc(
                    color = palette.sand,
                    startAngle = -90f,
                    sweepAngle = progressSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
            }

            // 5. Real-proportion segment dividers & outer bezel ticks
            val segs = snapshot.segments
            if (segs.isNotEmpty()) {
                val count = segs.size
                val innerEdge = ringRadius - strokeWidth / 2f
                val outerEdge = ringRadius + strokeWidth / 2f

                val isTodayMinute = snapshot.scope == com.example.model.TimeScope.TODAY &&
                    snapshot.density == DisplayDensity.MINUTE
                val isTodayHour = snapshot.scope == com.example.model.TimeScope.TODAY &&
                    snapshot.density == DisplayDensity.HOUR
                val isHourMinute = snapshot.scope == com.example.model.TimeScope.HOUR &&
                    snapshot.density == DisplayDensity.MINUTE
                val isMonthWeek = snapshot.scope == com.example.model.TimeScope.MONTH &&
                    snapshot.density == DisplayDensity.WEEK
                // Decide tick density so ultra-dense scopes stay refined and meaningful
                val maxVisibleTicks = 370
                val tickStep = when {
                    isTodayMinute -> 5 // 5-minute ticks (288 ticks around 24h dial)
                    count <= maxVisibleTicks -> 1
                    count <= 1200 -> 4
                    else -> 13 // Every quarter of a life year on outer dial
                }

                // In MONTH + WEEK, add subtle minor outer ticks for each real day so tick geometry matches MONTH + DAY
                if (isMonthWeek) {
                    val totalDays = TimeCalendarEngine.daysInMonth(snapshot.nowYear, snapshot.nowMonth)
                    val tickStart = outerEdge + strokeWidth * 0.30f
                    val minorLen = strokeWidth * 0.30f
                    for (d in 1 until totalDays) {
                        val dayFrac = d.toFloat() / totalDays.toFloat()
                        val matchesWeekBoundary = segs.any { kotlin.math.abs(it.startFraction - dayFrac) < 0.004f }
                        if (!matchesWeekBoundary) {
                            val angleRad = (-90.0 + dayFrac * 360.0) * PI / 180.0
                            val cosA = cos(angleRad).toFloat()
                            val sinA = sin(angleRad).toFloat()
                            drawLine(
                                color = palette.inkMuted.copy(alpha = 0.42f),
                                start = Offset(cx + cosA * tickStart, cy + sinA * tickStart),
                                end = Offset(cx + cosA * (tickStart + minorLen), cy + sinA * (tickStart + minorLen)),
                                strokeWidth = 0.75.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

                for (i in segs.indices step tickStep) {
                    val seg = segs[i]
                    val angleRad = (-90.0 + seg.startFraction * 360.0) * PI / 180.0
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()

                    val isMajor = when {
                        isTodayMinute -> seg.indexInGroup == 0
                        isTodayHour -> i % 6 == 0
                        isHourMinute -> i % 5 == 0
                        isMonthDay -> i == 0 || seg.groupIndex != segs.getOrNull(i - 1)?.groupIndex
                        count <= 12 -> true
                        count <= 60 -> i % 4 == 0 || seg.groupIndex != segs.getOrNull(i - 1)?.groupIndex
                        else -> seg.indexInGroup == 0 || (count > 370 && i % 52 == 0)
                    }

                    // Thin hairline cutting through the ring for coarser subdivisions
                    if (count <= 60) {
                        val hasCardinalCut = isMonthDay || isTodayHour
                        val cutWidth = when {
                            hasCardinalCut && isMajor -> 1.25.dp.toPx()
                            hasCardinalCut -> 0.55.dp.toPx()
                            count <= 12 -> 1.5.dp.toPx()
                            else -> 0.75.dp.toPx()
                        }
                        val cutAlpha = when {
                            hasCardinalCut && isMajor -> 0.88f
                            hasCardinalCut -> 0.45f
                            count <= 12 -> 0.92f
                            else -> 0.65f
                        }
                        drawLine(
                            color = palette.canvasBg.copy(alpha = cutAlpha),
                            start = Offset(cx + cosA * (innerEdge - 1f), cy + sinA * (innerEdge - 1f)),
                            end = Offset(cx + cosA * (outerEdge + 1f), cy + sinA * (outerEdge + 1f)),
                            strokeWidth = cutWidth
                        )
                    }

                    // Outer horological tick mark
                    val tickStart = outerEdge + strokeWidth * 0.30f
                    val isQuarterHour = isTodayMinute && !isMajor && i % 15 == 0
                    val tickLen = when {
                        isTodayMinute && isMajor -> strokeWidth * 0.68f
                        isQuarterHour -> strokeWidth * 0.42f
                        isTodayMinute -> strokeWidth * 0.26f
                        isMajor -> strokeWidth * 0.62f
                        else -> strokeWidth * 0.30f
                    }
                    val isSelected = i == inspectedSegmentIndex
                    val tickColor = when {
                        isSelected -> palette.selectedHighlight
                        isMajor -> palette.inkSecondary.copy(alpha = if (isTodayMinute) 0.80f else 0.75f)
                        isQuarterHour -> palette.inkSecondary.copy(alpha = 0.56f)
                        else -> palette.inkMuted.copy(alpha = if (isTodayMinute) 0.38f else 0.42f)
                    }
                    val tickStroke = when {
                        isSelected -> 1.3.dp.toPx()
                        isTodayMinute && isMajor -> 1.35.dp.toPx()
                        isQuarterHour -> 0.95.dp.toPx()
                        isTodayMinute -> 0.65.dp.toPx()
                        isMajor -> 1.3.dp.toPx()
                        else -> 0.75.dp.toPx()
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(cx + cosA * tickStart, cy + sinA * tickStart),
                        end = Offset(cx + cosA * (tickStart + tickLen), cy + sinA * (tickStart + tickLen)),
                        strokeWidth = tickStroke,
                        cap = StrokeCap.Round
                    )
                }

                // Draw crisp outer labels for sparse views (quarters, months, days of week) and WEEK+HOUR
                if (showLabels) {
                    val labelRadius = outerEdge + strokeWidth * 1.35f
                    labelPaint.textSize = (minDim * 0.036f).coerceIn(10.dp.toPx(), 13.dp.toPx())
                    activeLabelPaint.textSize = labelPaint.textSize
                    val fm = labelPaint.fontMetrics
                    val vOffset = -(fm.ascent + fm.descent) / 2f

                    if (isWeekHour || isMonthDay) {
                        val currentGroup = segs.getOrNull(snapshot.currentSegmentIndex)?.groupIndex
                        val inspectedGroup = inspectedSegmentIndex?.let { segs.getOrNull(it)?.groupIndex }
                        segs.groupBy { it.groupIndex }.forEach { (groupIdx, groupSegs) ->
                            val first = groupSegs.first()
                            val last = groupSegs.last()
                            val midFrac = (first.startFraction + last.endFraction) / 2f
                            val angleRad = (-90.0 + midFrac * 360.0) * PI / 180.0
                            val lx = cx + cos(angleRad).toFloat() * labelRadius
                            val ly = cy + sin(angleRad).toFloat() * labelRadius + vOffset
                            val paint = if (groupIdx == currentGroup || groupIdx == inspectedGroup) {
                                activeLabelPaint
                            } else {
                                labelPaint
                            }
                            val groupLabel = if (isMonthDay) {
                                "W${groupIdx + 1}"
                            } else if (first.groupLabel.startsWith("週")) {
                                first.groupLabel
                            } else {
                                "週${first.groupLabel}"
                            }
                            drawContext.canvas.nativeCanvas.drawText(groupLabel, lx, ly, paint)
                        }
                    } else {
                        segs.forEachIndexed { idx, seg ->
                            val midFrac = (seg.startFraction + seg.endFraction) / 2f
                            val angleRad = (-90.0 + midFrac * 360.0) * PI / 180.0
                            val lx = cx + cos(angleRad).toFloat() * labelRadius
                            val ly = cy + sin(angleRad).toFloat() * labelRadius + vOffset
                            val paint = if (idx == snapshot.currentSegmentIndex || idx == inspectedSegmentIndex) {
                                activeLabelPaint
                            } else {
                                labelPaint
                            }
                            drawContext.canvas.nativeCanvas.drawText(seg.shortLabel, lx, ly, paint)
                        }
                    }
                }
            }

            // 6. Selected segment indicator dot
            if (inspected != null) {
                val midAngle = (-90.0 + ((inspected.startFraction + inspected.endFraction) / 2f) * 360.0) * PI / 180.0
                val dotR = ringRadius
                drawCircle(
                    color = palette.selectedHighlight,
                    radius = 3.2.dp.toPx(),
                    center = Offset(
                        cx + cos(midAngle).toFloat() * dotR,
                        cy + sin(midAngle).toFloat() * dotR
                    )
                )
            }
        }

        // Center calm readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = snapshot.currentPositionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            val isCompactRing = ringBoxSize < 260.dp
            val basePercentStyle = if (isCompactRing) {
                NumericTextStyles.heroPercentCompact
            } else {
                NumericTextStyles.heroPercent
            }
            val percentStyle = when {
                percentDecimals >= 6 -> basePercentStyle.copy(
                    fontSize = if (isCompactRing) 20.sp else 23.sp,
                    lineHeight = if (isCompactRing) 26.sp else 30.sp
                )
                percentDecimals == 5 -> basePercentStyle.copy(
                    fontSize = if (isCompactRing) 22.sp else 26.sp,
                    lineHeight = if (isCompactRing) 28.sp else 32.sp
                )
                percentDecimals == 4 -> basePercentStyle.copy(
                    fontSize = if (isCompactRing) 25.sp else 30.sp,
                    lineHeight = if (isCompactRing) 31.sp else 36.sp
                )
                percentDecimals == 3 -> basePercentStyle.copy(
                    fontSize = if (isCompactRing) 28.sp else 34.sp,
                    lineHeight = if (isCompactRing) 34.sp else 40.sp
                )
                else -> basePercentStyle
            }
            Text(
                text = percentText,
                style = percentStyle,
                color = palette.inkPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
            if (showElapsedRemaining) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = remainingText,
                    style = NumericTextStyles.inspectorMeta,
                    color = palette.inkMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
