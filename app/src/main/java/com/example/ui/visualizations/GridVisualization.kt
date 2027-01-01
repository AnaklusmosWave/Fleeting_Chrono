package com.example.ui.visualizations

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.engine.TimeCalendarEngine
import com.example.model.DisplayDensity
import com.example.model.PercentDisplayMode
import com.example.model.SegmentStatus
import com.example.model.TimeScope
import com.example.model.TimeSegment
import com.example.model.TimeSnapshot
import com.example.ui.theme.LocalSuiShiPalette
import kotlin.math.ceil

private data class GridCellGeom(
    val segmentIndex: Int,
    val row: Int,
    val col: Int
)

private data class GridLayoutPlan(
    val rows: Int,
    val cols: Int,
    val hasRowLabels: Boolean,
    val rowLabels: List<String>,
    val cells: List<GridCellGeom>,
    val showCellText: Boolean,
    val isUltraDense: Boolean
)

private fun computeGridPlan(snapshot: TimeSnapshot, showScaleLabels: Boolean): GridLayoutPlan {
    val segs = snapshot.segments
    val count = segs.size
    if (count == 0) {
        return GridLayoutPlan(1, 1, false, emptyList(), emptyList(), false, false)
    }

    val useGroupedRows = when {
        snapshot.scope == TimeScope.TODAY && snapshot.density == DisplayDensity.MINUTE -> true  // 24 hours × 60 minutes
        snapshot.scope == TimeScope.YEAR && snapshot.density == DisplayDensity.DAY -> true      // 12 months × up to 31 days
        snapshot.scope == TimeScope.QUARTER && snapshot.density == DisplayDensity.DAY -> true   // 3 months × up to 31 days
        snapshot.scope == TimeScope.WEEK && snapshot.density == DisplayDensity.HOUR -> true     // 7 days × 24 hours
        snapshot.scope == TimeScope.LIFE && snapshot.density == DisplayDensity.WEEK -> true     // age rows × 52 weeks
        else -> false
    }

    if (useGroupedRows) {
        val rows = snapshot.gridGroupCount.coerceAtLeast(1)
        val cols = snapshot.gridMaxColumns.coerceAtLeast(1)
        val labels = MutableList(rows) { "" }
        val cells = ArrayList<GridCellGeom>(count)
        for (i in segs.indices) {
            val s = segs[i]
            val r = s.groupIndex.coerceIn(0, rows - 1)
            val c = s.indexInGroup.coerceIn(0, cols - 1)
            if (labels[r].isEmpty() && s.groupLabel.isNotEmpty()) labels[r] = s.groupLabel
            cells.add(GridCellGeom(i, r, c))
        }
        return GridLayoutPlan(
            rows = rows,
            cols = cols,
            hasRowLabels = showScaleLabels && labels.any { it.isNotEmpty() },
            rowLabels = labels,
            cells = cells,
            showCellText = false,
            isUltraDense = count >= 800
        )
    }

    // Non-grouped clean matrices
    val cols = when {
        snapshot.scope == TimeScope.CUSTOM -> when {
            count <= 5 -> count.coerceAtLeast(1)
            count <= 15 -> 5
            count <= 24 -> 6
            count <= 31 -> 7
            count <= 100 -> 10
            else -> 12
        }
        snapshot.scope == TimeScope.QUARTER_HOUR && snapshot.density == DisplayDensity.MINUTE -> 5 // 5 × 3 = 15 minutes
        snapshot.scope == TimeScope.HOUR && snapshot.density == DisplayDensity.QUARTER_HOUR -> 2  // 2 × 2 = 4 刻
        snapshot.scope == TimeScope.HOUR && snapshot.density == DisplayDensity.MINUTE -> 10        // 6 × 10 = 60 minutes
        snapshot.scope == TimeScope.TODAY && snapshot.density == DisplayDensity.QUARTER_HOUR -> 8  // 12 × 8 = 96 刻 (2h/row)
        snapshot.scope == TimeScope.TODAY && snapshot.density == DisplayDensity.HOUR -> 6          // 6 × 4 = 24
        snapshot.scope == TimeScope.WEEK && snapshot.density == DisplayDensity.DAY -> 7            // 7 × 1
        snapshot.scope == TimeScope.MONTH && snapshot.density == DisplayDensity.WEEK -> count.coerceIn(4, 6)
        snapshot.scope == TimeScope.MONTH && snapshot.density == DisplayDensity.DAY -> 7           // Calendar-like 7 cols
        snapshot.scope == TimeScope.QUARTER && snapshot.density == DisplayDensity.MONTH -> 3       // 3 × 1
        snapshot.scope == TimeScope.QUARTER && snapshot.density == DisplayDensity.WEEK -> 7        // ~13-14 wks
        snapshot.scope == TimeScope.YEAR && snapshot.density == DisplayDensity.QUARTER -> 2        // 2 × 2
        snapshot.scope == TimeScope.YEAR && snapshot.density == DisplayDensity.MONTH -> 4          // 4 × 3
        snapshot.scope == TimeScope.YEAR && snapshot.density == DisplayDensity.WEEK -> 10          // ~6 rows × 10 cols
        snapshot.scope == TimeScope.LIFE && snapshot.density == DisplayDensity.YEAR -> 10          // Decade rows!
        snapshot.scope == TimeScope.LIFE && snapshot.density == DisplayDensity.QUARTER -> 16       // 4 years per row
        snapshot.scope == TimeScope.LIFE && snapshot.density == DisplayDensity.MONTH -> 24         // 2 years per row
        else -> 10
    }
    val rows = ceil(count / cols.toFloat()).toInt().coerceAtLeast(1)
    val cells = ArrayList<GridCellGeom>(count)
    for (i in segs.indices) {
        cells.add(GridCellGeom(i, i / cols, i % cols))
    }
    val isQuarterHourMinute = snapshot.scope == TimeScope.QUARTER_HOUR &&
        snapshot.density == DisplayDensity.MINUTE
    val isHourMinute = snapshot.scope == TimeScope.HOUR &&
        snapshot.density == DisplayDensity.MINUTE
    val isYearWeek = snapshot.scope == TimeScope.YEAR &&
        snapshot.density == DisplayDensity.WEEK
    val isTodayQuarterHour = snapshot.scope == TimeScope.TODAY &&
        snapshot.density == DisplayDensity.QUARTER_HOUR
    val isCustomCompact = snapshot.scope == TimeScope.CUSTOM && count <= 60
    val isLifeMonth = snapshot.scope == TimeScope.LIFE &&
        snapshot.density == DisplayDensity.MONTH
    val isLifeQuarter = snapshot.scope == TimeScope.LIFE &&
        snapshot.density == DisplayDensity.QUARTER
    val isLifeYear = snapshot.scope == TimeScope.LIFE &&
        snapshot.density == DisplayDensity.YEAR
    val rowLabels = when {
        isLifeMonth -> List(rows) { r ->
            val age = r * 2
            if (age % 10 == 0) "$age" else ""
        }
        isLifeQuarter -> List(rows) { r -> "${r * 4}" }
        isLifeYear -> List(rows) { r -> "${r * 10}" }
        else -> emptyList()
    }
    return GridLayoutPlan(
        rows = rows,
        cols = cols,
        hasRowLabels = showScaleLabels && rowLabels.isNotEmpty(),
        rowLabels = rowLabels,
        cells = cells,
        showCellText = showScaleLabels && (count <= 31 || isQuarterHourMinute || isHourMinute || isYearWeek || isTodayQuarterHour || isCustomCompact),
        isUltraDense = count >= 800
    )
}

@Composable
fun GridVisualization(
    snapshot: TimeSnapshot,
    inspectedSegmentIndex: Int?,
    onSelectSegment: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    showScaleLabels: Boolean = true,
    percentDecimals: Int = 2,
    percentDisplayMode: PercentDisplayMode = PercentDisplayMode.ELAPSED
) {
    val palette = LocalSuiShiPalette.current
    val currentInspected by rememberUpdatedState(inspectedSegmentIndex)
    val density = LocalDensity.current
    val plan = remember(snapshot.scope, snapshot.density, snapshot.segments.size, snapshot.gridGroupCount, showScaleLabels) {
        computeGridPlan(snapshot, showScaleLabels)
    }

    // Subtle soft breathing motion strictly for the live partial-fill edge of the current cell
    val infinite = rememberInfiniteTransition(label = "cell_breath")
    val pulse by infinite.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cell_pulse"
    )

    val rowLabelPaint = remember(palette.inkMuted) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.MONOSPACE
            color = palette.inkMuted.toArgb()
        }
    }

    val cellTextPaint = remember(palette.inkPrimary) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            color = palette.inkPrimary.toArgb()
        }
    }

    val cellTextLightPaint = remember(palette.canvasBg) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            color = palette.canvasBg.toArgb()
        }
    }

    // Lookup map for O(1) touch hit-testing even with 4,000+ cells
    val lookup = remember(plan) {
        val map = IntArray(plan.rows * plan.cols) { -1 }
        plan.cells.forEach { g ->
            map[g.row * plan.cols + g.col] = g.segmentIndex
        }
        map
    }

    val expandToFullWidth = remember(snapshot.scope, snapshot.density, snapshot.totalUnitCount) {
        when (snapshot.scope) {
            TimeScope.CUSTOM -> snapshot.totalUnitCount <= 120
            TimeScope.QUARTER_HOUR -> snapshot.density == DisplayDensity.MINUTE
            TimeScope.HOUR -> snapshot.density == DisplayDensity.MINUTE
            TimeScope.TODAY -> snapshot.density == DisplayDensity.MINUTE || snapshot.density == DisplayDensity.HOUR
            TimeScope.WEEK -> snapshot.density == DisplayDensity.HOUR || snapshot.density == DisplayDensity.DAY
            TimeScope.MONTH -> snapshot.density == DisplayDensity.DAY || snapshot.density == DisplayDensity.WEEK
            TimeScope.QUARTER -> snapshot.density == DisplayDensity.DAY || snapshot.density == DisplayDensity.WEEK
            TimeScope.YEAR -> snapshot.density == DisplayDensity.DAY || snapshot.density == DisplayDensity.WEEK
            TimeScope.LIFE -> snapshot.density == DisplayDensity.YEAR
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(
                top = 4.dp,
                bottom = 8.dp
            ),
        contentAlignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.6f)
    ) {
        val sidePad = if (expandToFullWidth) 6.dp else 12.dp
        val availW = (maxWidth - sidePad * 2f).coerceAtLeast(100.dp)
        val fullW = maxWidth
        val availH = maxHeight
        val maxLabelChars = if (plan.hasRowLabels) {
            plan.rowLabels.maxOfOrNull { it.length } ?: 0
        } else {
            0
        }
        val labelWidth = when {
            !plan.hasRowLabels -> 0.dp
            maxLabelChars >= 3 -> 22.dp   // e.g. "12月", "100"
            maxLabelChars == 2 -> 16.dp   // e.g. "00", "12", "80"
            else -> 12.dp                 // e.g. "一", "1", "0"
        }
        val labelGap = if (plan.hasRowLabels) 4.dp else 0.dp
        val labelSpace = labelWidth + labelGap
        // Reserve symmetric clearance when row labels are visible so the matrix stays dead-center without clipping labels.
        val usableW = (availW - labelSpace * 2f).coerceAtLeast(100.dp)

        // Compute balanced square cell pitch fitting neatly in width & height
        val rawCellW = usableW / plan.cols
        val rawCellH = availH / plan.rows
        val naturalPitch = minOf(rawCellW, rawCellH)

        // Enforce readable floor only if ultra-tall (e.g. Life+Month = 82×12) where vertical scroll helps gracefully
        val minReadablePitch = when {
            plan.cols >= 60 -> 4.0.dp   // 24 × 60 fits cleanly on handheld widths without horizontal clipping
            plan.cols >= 50 -> 5.0.dp   // 82 × 52 fits cleanly on screen!
            plan.cols == 12 && plan.rows > 40 -> 8.5.dp
            else -> 6.dp
        }
        val cellPitch = naturalPitch.coerceAtLeast(minReadablePitch)
        val maxSquareSize = when {
            expandToFullWidth -> 120.dp
            snapshot.totalUnitCount <= 12 -> 84.dp
            else -> 56.dp
        }
        val finalPitch = cellPitch.coerceAtMost(maxSquareSize)

        val gridPixelW = finalPitch * plan.cols
        val totalCanvasH = finalPitch * plan.rows

        val needsScroll = totalCanvasH > availH + 2.dp
        val scrollState = rememberScrollState()
        val fullWPx = with(density) { fullW.toPx() }
        val gridPixelWPx = with(density) { gridPixelW.toPx() }
        val gridLeftPx = (fullWPx - gridPixelWPx) / 2f
        val labelGapPx = with(density) { labelGap.toPx() }
        val pitchPx = with(density) { finalPitch.toPx() }

        fun hitTestGrid(offset: Offset): Int? {
            val gx = offset.x - gridLeftPx
            val gy = offset.y
            if (gx < 0f || gy < 0f) return null
            val col = (gx / pitchPx).toInt()
            val row = (gy / pitchPx).toInt()
            if (col !in 0 until plan.cols || row !in 0 until plan.rows) return null
            val segIdx = lookup[row * plan.cols + col]
            return segIdx.takeIf { it >= 0 }
        }

        val percentText = TimeCalendarEngine.formatPercentForMode(
            snapshot.overallProgress,
            percentDisplayMode,
            decimals = percentDecimals
        )
        val progressA11yLabel = if (percentDisplayMode == PercentDisplayMode.REMAINING) "剩餘" else "進度"

        val canvasModifier = Modifier
            .fillMaxWidth()
            .height(totalCanvasH)
            .semantics {
                contentDescription = "${snapshot.scopeTitle} 小方格矩陣 $progressA11yLabel $percentText"
            }
            .pointerInput(plan, lookup, gridLeftPx, pitchPx) {
                detectTapGestures { offset ->
                    val hit = hitTestGrid(offset)
                    if (hit != null) {
                        onSelectSegment(if (hit == currentInspected) null else hit)
                    } else {
                        onSelectSegment(null)
                    }
                }
            }
            .pointerInput(plan, lookup, gridLeftPx, pitchPx, needsScroll) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val initialHit = hitTestGrid(down.position)
                    // When vertical scrolling is active and the gesture starts in empty left/right margins,
                    // leave it unconsumed so the parent verticalScroll moves the grid smoothly.
                    if (needsScroll && initialHit == null) {
                        return@awaitEachGesture
                    }
                    val dragStart = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                        hitTestGrid(change.position)?.let(onSelectSegment)
                    }
                    if (dragStart != null) {
                        val pointerId = dragStart.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val dragChange = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!dragChange.pressed) break
                            dragChange.consume()
                            hitTestGrid(dragChange.position)?.let(onSelectSegment)
                        }
                    }
                }
            }

        val drawContent = @Composable {
            Canvas(modifier = canvasModifier) {
                val originX = (size.width - gridPixelWPx) / 2f
                val gapRatio = when {
                    plan.isUltraDense -> 0.16f
                    plan.cols >= 24 -> 0.18f
                    plan.cols >= 12 -> 0.16f
                    else -> 0.14f
                }
                val gapPx = (pitchPx * gapRatio).coerceAtLeast(0.75.dp.toPx())
                val cellSize = (pitchPx - gapPx).coerceAtLeast(1.5f)
                val halfGap = gapPx / 2f
                val cornerPx = (cellSize * 0.22f).coerceIn(0.6.dp.toPx(), 6.dp.toPx())
                val corner = CornerRadius(cornerPx, cornerPx)
                val strokeW = if (plan.isUltraDense) 0.55.dp.toPx() else 1.dp.toPx()

                // 1. Optional calm row labels anchored to the left of the centered matrix
                if (plan.hasRowLabels) {
                    rowLabelPaint.textSize = (pitchPx * 0.56f).coerceIn(7.5.dp.toPx(), 11.dp.toPx())
                    val fm = rowLabelPaint.fontMetrics
                    val vOff = -(fm.ascent + fm.descent) / 2f
                    val labelAnchorX = originX - labelGapPx
                    plan.rowLabels.forEachIndexed { r, label ->
                        if (label.isNotEmpty()) {
                            val cy = r * pitchPx + pitchPx / 2f + vOff
                            drawContext.canvas.nativeCanvas.drawText(
                                label,
                                labelAnchorX,
                                cy,
                                rowLabelPaint
                            )
                        }
                    }
                }

                // 2. Single blazingly fast pass drawing all cells (even 4,000+ life weeks!)
                val segs = snapshot.segments
                val pastFillColor = palette.sand.copy(alpha = if (plan.isUltraDense) 0.90f else 0.94f)
                val pathTmp = Path()
                for (g in plan.cells) {
                    val seg = segs[g.segmentIndex]
                    val left = originX + g.col * pitchPx + halfGap
                    val top = g.row * pitchPx + halfGap
                    val topLeft = Offset(left, top)
                    val sz = Size(cellSize, cellSize)
                    val isSelected = g.segmentIndex == inspectedSegmentIndex

                    when (seg.status) {
                        SegmentStatus.PAST -> {
                            drawRoundRect(
                                color = pastFillColor,
                                topLeft = topLeft,
                                size = sz,
                                cornerRadius = corner
                            )
                        }

                        SegmentStatus.FUTURE -> {
                            if (plan.isUltraDense) {
                                // Clean whisper-light hollow frame for ultra-dense matrices
                                drawRoundRect(
                                    color = palette.track.copy(alpha = 0.65f),
                                    topLeft = topLeft,
                                    size = sz,
                                    cornerRadius = corner
                                )
                            } else {
                                drawRoundRect(
                                    color = palette.cellFutureStroke.copy(alpha = 0.72f),
                                    topLeft = topLeft,
                                    size = sz,
                                    cornerRadius = corner,
                                    style = Stroke(width = strokeW)
                                )
                            }
                        }

                        SegmentStatus.CURRENT -> {
                            // Hollow base frame
                            drawRoundRect(
                                color = palette.track,
                                topLeft = topLeft,
                                size = sz,
                                cornerRadius = corner
                            )
                            // Real-time partial fill clipped neatly inside the rounded cell (same color as past cells)
                            val fillW = (cellSize * seg.progress.toFloat()).coerceIn(cellSize * 0.04f, cellSize)
                            pathTmp.reset()
                            pathTmp.addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    rect = Rect(left, top, left + cellSize, top + cellSize),
                                    cornerRadius = corner
                                )
                            )
                            clipPath(pathTmp) {
                                drawRect(
                                    color = pastFillColor,
                                    topLeft = topLeft,
                                    size = Size(fillW, cellSize)
                                )
                                // Subtle gentle breath line along progress frontier (without darkening)
                                if (fillW < cellSize - 1f && !plan.isUltraDense) {
                                    drawLine(
                                        color = palette.canvasBg.copy(alpha = 0.25f + 0.25f * pulse),
                                        start = Offset(left + fillW, top),
                                        end = Offset(left + fillW, top + cellSize),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                            }
                            // Soft highlight border matching past sand tone (not darkened)
                            drawRoundRect(
                                color = palette.sand.copy(alpha = 0.55f + 0.35f * pulse),
                                topLeft = topLeft,
                                size = sz,
                                cornerRadius = corner,
                                style = Stroke(width = (strokeW * 1.4f).coerceAtLeast(1.dp.toPx()))
                            )
                        }
                    }

                    // Inspected cell highlight ring
                    if (isSelected) {
                        val expand = if (plan.isUltraDense) 1.5.dp.toPx() else 2.dp.toPx()
                        drawRoundRect(
                            color = palette.selectedHighlight,
                            topLeft = Offset(left - expand, top - expand),
                            size = Size(cellSize + expand * 2f, cellSize + expand * 2f),
                            cornerRadius = CornerRadius(cornerPx + expand * 0.6f, cornerPx + expand * 0.6f),
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }

                    // Cell scale labels for sparse grids and requested dense matrices (HOUR+MIN, YEAR+WEEK, TODAY+QUARTER_HOUR)
                    if (plan.showCellText && cellSize >= 20.dp.toPx()) {
                        val cellText = if (
                            snapshot.scope == TimeScope.TODAY &&
                            snapshot.density == DisplayDensity.QUARTER_HOUR
                        ) {
                            val hh = if (seg.groupIndex < 10) "0${seg.groupIndex}" else "${seg.groupIndex}"
                            val mm = when (seg.indexInGroup) {
                                0 -> "00"
                                1 -> "15"
                                2 -> "30"
                                else -> "45"
                            }
                            "$hh:$mm"
                        } else {
                            seg.shortLabel
                        }
                        val scaleFactor = when {
                            cellText.length >= 5 -> 0.23f
                            cellText.length >= 3 -> 0.27f
                            else -> 0.30f
                        }
                        val tSize = (cellSize * scaleFactor).coerceIn(6.5.dp.toPx(), 13.dp.toPx())
                        val paint = if (seg.status == SegmentStatus.PAST) cellTextLightPaint else cellTextPaint
                        paint.textSize = tSize
                        val fm = paint.fontMetrics
                        val vOff = -(fm.ascent + fm.descent) / 2f
                        drawContext.canvas.nativeCanvas.drawText(
                            cellText,
                            left + cellSize / 2f,
                            top + cellSize / 2f + vOff,
                            paint
                        )
                    }
                }
            }
        }

        if (needsScroll) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                contentAlignment = Alignment.TopCenter
            ) {
                drawContent()
            }
        } else {
            drawContent()
        }
    }
}
