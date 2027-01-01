package com.example.ui.visualizations

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.TimeCalendarEngine
import com.example.model.PercentDisplayMode
import com.example.model.TimeSnapshot
import com.example.model.ViewCombinationRules
import com.example.ui.theme.LocalSuiShiPalette
import com.example.ui.theme.NumericTextStyles
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Physical chamber geometry using volume integration (∫ π r(u)² du)
 * so sand height obeys real bulb area/volume rather than naive linear percentage.
 */
private object HourglassGeometry {
    private const val SAMPLES = 240
    private const val NECK_RADIUS_NORM = 0.085f

    /**
     * Smooth modern waisted bulb profile for u in [0, 1], where u=0 is neck and u=1 is flat cap.
     */
    fun halfWidthNorm(u: Float): Float {
        val clamped = u.coerceIn(0f, 1f)
        // Smooth S-curve expanding gracefully from neck to wide rounded shoulders
        val s = clamped * clamped * (3f - 2f * clamped)
        val belly = 0.14f * sin(clamped * Math.PI).toFloat()
        return (NECK_RADIUS_NORM + (1f - NECK_RADIUS_NORM) * s.pow(0.86f) + belly * 0.45f)
            .coerceIn(NECK_RADIUS_NORM, 1f)
    }

    // Cumulative volume from neck (u=0) to cap (u=1), normalized to [0, 1]
    val cumVolFromNeck: FloatArray = FloatArray(SAMPLES + 1).also { arr ->
        var acc = 0.0
        arr[0] = 0f
        val du = 1.0 / SAMPLES
        for (i in 1..SAMPLES) {
            val u0 = (i - 1) * du
            val u1 = i * du
            val r0 = halfWidthNorm(u0.toFloat()).toDouble()
            val r1 = halfWidthNorm(u1.toFloat()).toDouble()
            // Trapezoidal rule for cross-sectional area π r²
            acc += 0.5 * (r0 * r0 + r1 * r1) * du
            arr[i] = acc.toFloat()
        }
        val total = arr[SAMPLES].coerceAtLeast(1e-6f)
        for (i in 1..SAMPLES) arr[i] /= total
    }

    // Cumulative volume from flat cap (u=1) down to neck (u=0), normalized to [0, 1]
    val cumVolFromBase: FloatArray = FloatArray(SAMPLES + 1).also { arr ->
        var acc = 0.0
        arr[0] = 0f
        val du = 1.0 / SAMPLES
        for (i in 1..SAMPLES) {
            val u0 = 1.0 - (i - 1) * du
            val u1 = 1.0 - i * du
            val r0 = halfWidthNorm(u0.toFloat()).toDouble()
            val r1 = halfWidthNorm(u1.toFloat()).toDouble()
            acc += 0.5 * (r0 * r0 + r1 * r1) * du
            arr[i] = acc.toFloat()
        }
        val total = arr[SAMPLES].coerceAtLeast(1e-6f)
        for (i in 1..SAMPLES) arr[i] /= total
    }

    /**
     * Given remaining volume fraction [0, 1] in the top bulb, returns u (distance from neck) [0, 1].
     */
    fun topLevelU(volumeFraction: Float): Float = invertLut(cumVolFromNeck, volumeFraction)

    /**
     * Given accumulated volume fraction [0, 1] in the bottom bulb (resting on flat cap),
     * returns height fraction from the bottom base [0, 1] toward the neck.
     */
    fun bottomLevelFromBase(volumeFraction: Float): Float = invertLut(cumVolFromBase, volumeFraction)

    private fun invertLut(lut: FloatArray, target: Float): Float {
        val v = target.coerceIn(0f, 1f)
        if (v <= 0f) return 0f
        if (v >= 1f) return 1f
        var lo = 0
        var hi = SAMPLES
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (lut[mid] < v) lo = mid else hi = mid
        }
        val v0 = lut[lo]
        val v1 = lut[hi]
        val t = if (v1 - v0 > 1e-6f) (v - v0) / (v1 - v0) else 0f
        return (lo + t) / SAMPLES.toFloat()
    }
}

private data class GrainPoint(val x: Float, val y: Float, val unitIndex: Int)

@Composable
fun HourglassVisualization(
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
    val infinite = rememberInfiniteTransition(label = "sand_stream")
    val fallPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fall_phase"
    )

    val useGraduations = ViewCombinationRules.hourglassUsesGraduationLines(snapshot.scope, snapshot.density)
    val useBeads = ViewCombinationRules.hourglassUsesBeads(snapshot.scope, snapshot.density)

    val labelPaint = remember(palette.inkMuted) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.MONOSPACE
            color = palette.inkMuted.toArgb()
        }
    }

    val activeLabelPaint = remember(palette.sand, palette.sandDeep, palette.isDark) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            color = (if (palette.isDark) palette.sand else palette.sandDeep).toArgb()
        }
    }

    val percentText = TimeCalendarEngine.formatPercentForMode(
        snapshot.overallProgress,
        percentDisplayMode,
        decimals = percentDecimals
    )
    val percentStyle = when {
        percentDecimals >= 6 -> NumericTextStyles.heroPercentCompact.copy(fontSize = 24.sp, lineHeight = 30.sp)
        percentDecimals == 5 -> NumericTextStyles.heroPercentCompact.copy(fontSize = 28.sp, lineHeight = 34.sp)
        else -> NumericTextStyles.heroPercentCompact
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Quiet hero percentage above glass
        Text(
            text = percentText,
            style = percentStyle,
            color = palette.inkPrimary,
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = snapshot.currentPositionLabel,
            style = MaterialTheme.typography.labelMedium,
            color = palette.inkMuted
        )
        Spacer(modifier = Modifier.height(10.dp))

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val vesselHeight = maxHeight.coerceIn(190.dp, 360.dp)
            val vesselWidth = (vesselHeight * 0.78f).coerceAtMost(maxWidth * 0.92f)

            // Hit-test vertical position against volume-compensated graduation lines or bead layers
            fun hitTestHourglass(offset: Offset, widthPx: Float, heightPx: Float): Int? {
                val segs = snapshot.segments
                if (segs.isEmpty()) return null
                val capH = heightPx * 0.042f
                val chamberTop = capH + heightPx * 0.02f
                val chamberBottom = heightPx - capH - heightPx * 0.02f
                val neckY = (chamberTop + chamberBottom) / 2f
                val halfH = (chamberBottom - chamberTop) / 2f
                if (offset.y < chamberTop - 16f || offset.y > chamberBottom + 16f) return null

                // Map Y inside either bulb into cumulative progress fraction [0, 1]
                val frac = if (offset.y <= neckY) {
                    // Top bulb maps remaining sand: from top cap (elapsed 0) down to neck (elapsed 1)
                    val u = ((neckY - offset.y) / halfH).coerceIn(0f, 1f)
                    val idx = (u * (HourglassGeometry.cumVolFromNeck.size - 1)).toInt()
                        .coerceIn(0, HourglassGeometry.cumVolFromNeck.lastIndex)
                    val remainingVol = HourglassGeometry.cumVolFromNeck[idx]
                    (1f - remainingVol).coerceIn(0f, 0.999999f)
                } else {
                    // Bottom bulb maps elapsed sand: from base (elapsed 0) up to neck (elapsed 1)
                    val fromBase = ((chamberBottom - offset.y) / halfH).coerceIn(0f, 1f)
                    val idx = (fromBase * (HourglassGeometry.cumVolFromBase.size - 1)).toInt()
                        .coerceIn(0, HourglassGeometry.cumVolFromBase.lastIndex)
                    HourglassGeometry.cumVolFromBase[idx].coerceIn(0f, 0.999999f)
                }

                return segs.indexOfFirst { frac >= it.startFraction && frac < it.endFraction }
                    .takeIf { it >= 0 }
                    ?: segs.lastIndex
            }

            Canvas(
                modifier = Modifier
                    .width(vesselWidth)
                    .height(vesselHeight)
                    .semantics {
                        contentDescription = "${snapshot.scopeTitle} 沙漏進度 $percentText"
                    }
                    .pointerInput(snapshot.scope, snapshot.density, snapshot.segments.size) {
                        detectTapGestures { offset ->
                            val hit = hitTestHourglass(offset, size.width.toFloat(), size.height.toFloat())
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
                                val hit = hitTestHourglass(offset, size.width.toFloat(), size.height.toFloat())
                                if (hit != null) onSelectSegment(hit)
                            },
                            onDrag = { change, _ ->
                                val hit = hitTestHourglass(change.position, size.width.toFloat(), size.height.toFloat())
                                if (hit != null) onSelectSegment(hit)
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val maxBulbHalfW = if (useGraduations && showScaleLabels) w * 0.34f else w * 0.38f
                val capH = h * 0.036f
                val capW = maxBulbHalfW * 2.26f
                val chamberTop = capH + h * 0.018f
                val chamberBottom = h - capH - h * 0.018f
                val neckY = (chamberTop + chamberBottom) / 2f
                val halfH = (chamberBottom - chamberTop) / 2f
                val progress = snapshot.overallProgress.toFloat().coerceIn(0f, 1f)

                val topPath = buildBulbPath(cx, neckY, halfH, maxBulbHalfW, isTop = true)
                val botPath = buildBulbPath(cx, neckY, halfH, maxBulbHalfW, isTop = false)
                val outlinePath = buildFullGlassPath(cx, neckY, halfH, maxBulbHalfW)

                // Soft glass interior backdrop tint
                drawPath(
                    path = outlinePath,
                    color = palette.track.copy(alpha = if (palette.isDark) 0.32f else 0.36f)
                )

                // Highlight inspected horizontal band when using graduations
                val inspected = inspectedSegmentIndex?.let { snapshot.segments.getOrNull(it) }
                if (useGraduations && inspected != null) {
                    val yTopA = neckY - HourglassGeometry.topLevelU(1f - inspected.startFraction) * halfH
                    val yTopB = neckY - HourglassGeometry.topLevelU(1f - inspected.endFraction) * halfH
                    clipPath(topPath) {
                        drawRect(
                            color = palette.selectedHighlight.copy(alpha = 0.14f),
                            topLeft = Offset(cx - maxBulbHalfW, yTopA),
                            size = Size(maxBulbHalfW * 2f, (yTopB - yTopA).coerceAtLeast(2f))
                        )
                    }
                    val yBotA = chamberBottom - HourglassGeometry.bottomLevelFromBase(inspected.startFraction) * halfH
                    val yBotB = chamberBottom - HourglassGeometry.bottomLevelFromBase(inspected.endFraction) * halfH
                    clipPath(botPath) {
                        drawRect(
                            color = palette.selectedHighlight.copy(alpha = 0.14f),
                            topLeft = Offset(cx - maxBulbHalfW, yBotB),
                            size = Size(maxBulbHalfW * 2f, (yBotA - yBotB).coerceAtLeast(2f))
                        )
                    }
                }

                // --- Content rendering (Continuous fine sand OR Discrete grains) ---
                if (!useBeads) {
                    val topRem = 1f - progress
                    val topU = HourglassGeometry.topLevelU(topRem)
                    val topSandY = neckY - topU * halfH
                    val bottomU = HourglassGeometry.bottomLevelFromBase(progress)
                    val bottomSandY = chamberBottom - bottomU * halfH

                    val sandBrushTop = Brush.verticalGradient(
                        colors = listOf(palette.sand.copy(alpha = 0.88f), palette.sandDeep),
                        startY = chamberTop,
                        endY = neckY
                    )
                    val sandBrushBot = Brush.verticalGradient(
                        colors = listOf(palette.sand, palette.sandDeep.copy(alpha = 0.92f)),
                        startY = bottomSandY,
                        endY = chamberBottom
                    )

                    // Top bulb continuous sand with subtle meniscus funnel dip
                    if (topRem > 0.002f) {
                        val dip = (halfH * 0.045f * sin(topRem * Math.PI).toFloat())
                            .coerceAtMost((neckY - topSandY) * 0.55f)
                        val fillTop = Path().apply {
                            moveTo(cx - maxBulbHalfW * 1.05f, topSandY)
                            quadraticTo(cx, topSandY + dip * 2f, cx + maxBulbHalfW * 1.05f, topSandY)
                            lineTo(cx + maxBulbHalfW * 1.05f, neckY + 2f)
                            lineTo(cx - maxBulbHalfW * 1.05f, neckY + 2f)
                            close()
                        }
                        clipPath(topPath) {
                            drawPath(path = fillTop, brush = sandBrushTop)
                        }
                    }

                    // Bottom bulb continuous sand with subtle repose cone
                    if (progress > 0.002f) {
                        val mound = (halfH * 0.095f * sin(progress * Math.PI).toFloat())
                            .coerceAtMost((bottomSandY - neckY) * 0.55f)
                        val fillBot = Path().apply {
                            moveTo(cx - maxBulbHalfW * 1.05f, bottomSandY + mound * 0.55f)
                            quadraticTo(cx, bottomSandY - mound * 1.25f, cx + maxBulbHalfW * 1.05f, bottomSandY + mound * 0.55f)
                            lineTo(cx + maxBulbHalfW * 1.05f, chamberBottom + 2f)
                            lineTo(cx - maxBulbHalfW * 1.05f, chamberBottom + 2f)
                            close()
                        }
                        clipPath(botPath) {
                            drawPath(path = fillBot, brush = sandBrushBot)
                        }

                        // Live delicate sand stream & falling flecks while time is running
                        if (progress < 0.9999f) {
                            val streamBottomY = (bottomSandY - mound * 0.35f).coerceAtLeast(neckY + 4f)
                            drawLine(
                                color = palette.sand.copy(alpha = 0.62f),
                                start = Offset(cx, neckY - 3f),
                                end = Offset(cx, streamBottomY),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            val streamLen = (streamBottomY - neckY).coerceAtLeast(8f)
                            for (k in 0 until 6) {
                                val t = ((fallPhase + k / 6f) % 1f)
                                val gy = neckY + t * streamLen
                                val gx = cx + sin((t * 14f + k).toDouble()).toFloat() * 1.1.dp.toPx()
                                drawCircle(
                                    color = palette.sandDeep.copy(alpha = 0.72f * (1f - t * 0.35f)),
                                    radius = 1.05.dp.toPx(),
                                    center = Offset(gx, gy)
                                )
                            }
                        }
                    }
                } else {
                    // Discrete grains / beads representing elapsed & remaining units
                    val total = snapshot.segments.size
                    val completed = snapshot.completedUnitCount.coerceIn(0, total)
                    val remainingCount = (total - completed - if (snapshot.currentSegmentIndex >= 0) 1 else 0).coerceAtLeast(0)

                    // Compute smooth grain positions fitting inside each curved bulb
                    val topGrains = packGrainsInBulb(
                        count = remainingCount,
                        cx = cx,
                        neckY = neckY,
                        halfH = halfH,
                        maxHalfW = maxBulbHalfW * 0.90f,
                        isTop = true,
                        startUnitIndex = (completed + if (snapshot.currentSegmentIndex >= 0) 1 else 0)
                    )
                    val botGrains = packGrainsInBulb(
                        count = completed,
                        cx = cx,
                        neckY = neckY,
                        halfH = halfH,
                        maxHalfW = maxBulbHalfW * 0.90f,
                        isTop = false,
                        startUnitIndex = 0
                    )

                    val grainRadius = computeOptimalGrainRadius(total, maxBulbHalfW, halfH)
                    clipPath(topPath) {
                        topGrains.forEach { pt ->
                            val isSel = pt.unitIndex == inspectedSegmentIndex
                            drawCircle(
                                color = if (isSel) palette.selectedHighlight else palette.sand.copy(alpha = 0.78f),
                                radius = if (isSel) grainRadius * 1.35f else grainRadius,
                                center = Offset(pt.x, pt.y)
                            )
                        }
                    }
                    clipPath(botPath) {
                        botGrains.forEach { pt ->
                            val isSel = pt.unitIndex == inspectedSegmentIndex
                            drawCircle(
                                color = if (isSel) palette.selectedHighlight else palette.sandDeep.copy(alpha = 0.92f),
                                radius = if (isSel) grainRadius * 1.35f else grainRadius,
                                center = Offset(pt.x, pt.y)
                            )
                        }
                    }

                    // The single current unit grain falling from the neck to the highest point of the bottom sand
                    if (snapshot.currentSegmentIndex >= 0 && progress < 0.9999f) {
                        val fallingRadius = (grainRadius * 1.15f).coerceIn(1.5.dp.toPx(), 5.5.dp.toPx())
                        val startY = neckY - halfH * 0.04f
                        val rawTargetY = if (botGrains.isNotEmpty()) {
                            botGrains.minOf { it.y } - grainRadius
                        } else {
                            chamberBottom - fallingRadius
                        }
                        val targetY = rawTargetY.coerceAtLeast(startY)
                        val easedPhase = fallPhase.pow(1.4f)
                        val dropY = startY + easedPhase * (targetY - startY)
                        val dropAlpha = if (fallPhase > 0.94f) {
                            ((1f - fallPhase) / 0.06f).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                        val isSel = snapshot.currentSegmentIndex == inspectedSegmentIndex
                        val dropColor = if (isSel) palette.selectedHighlight else palette.sand
                        drawCircle(
                            color = dropColor.copy(alpha = dropColor.alpha * dropAlpha),
                            radius = fallingRadius,
                            center = Offset(cx, dropY)
                        )
                    }
                }

                // --- Horizontal Etched Graduation Lines (4 quarters, 12 months, month-weeks) ---
                if (useGraduations) {
                    val segs = snapshot.segments
                    labelPaint.textSize = 10.dp.toPx()
                    activeLabelPaint.textSize = 10.dp.toPx()
                    val fm = labelPaint.fontMetrics
                    val vOff = -(fm.ascent + fm.descent) / 2f

                    // Draw ticks on bottom bulb (elapsed) AND subtle ticks on top bulb (remaining)
                    segs.forEachIndexed { idx, seg ->
                        val isLast = idx == segs.lastIndex
                        val isSel = idx == inspectedSegmentIndex
                        val isCur = idx == snapshot.currentSegmentIndex

                        // Bottom bulb graduation at endFraction (except very top neck line)
                        if (!isLast) {
                            val botU = HourglassGeometry.bottomLevelFromBase(seg.endFraction)
                            val yBot = chamberBottom - botU * halfH
                            val wallHalfW = HourglassGeometry.halfWidthNorm(1f - botU) * maxBulbHalfW
                            drawLine(
                                color = if (isSel || isCur) palette.selectedHighlight.copy(alpha = 0.72f)
                                else palette.glassEdge.copy(alpha = 0.65f),
                                start = Offset(cx - wallHalfW, yBot),
                                end = Offset(cx - wallHalfW + 10.dp.toPx(), yBot),
                                strokeWidth = if (isSel || isCur) 1.2.dp.toPx() else 0.85.dp.toPx()
                            )
                            drawLine(
                                color = if (isSel || isCur) palette.selectedHighlight.copy(alpha = 0.72f)
                                else palette.glassEdge.copy(alpha = 0.65f),
                                start = Offset(cx + wallHalfW - 10.dp.toPx(), yBot),
                                end = Offset(cx + wallHalfW, yBot),
                                strokeWidth = if (isSel || isCur) 1.2.dp.toPx() else 0.85.dp.toPx()
                            )
                            // Faint full glass etched line across chamber
                            drawLine(
                                color = palette.glassEdge.copy(alpha = 0.22f),
                                start = Offset(cx - wallHalfW, yBot),
                                end = Offset(cx + wallHalfW, yBot),
                                strokeWidth = 0.6.dp.toPx()
                            )

                            // Matching top bulb graduation
                            val topU = HourglassGeometry.topLevelU(1f - seg.endFraction)
                            val yTop = neckY - topU * halfH
                            val topWallHalfW = HourglassGeometry.halfWidthNorm(topU) * maxBulbHalfW
                            drawLine(
                                color = palette.glassEdge.copy(alpha = 0.40f),
                                start = Offset(cx - topWallHalfW, yTop),
                                end = Offset(cx - topWallHalfW + 8.dp.toPx(), yTop),
                                strokeWidth = 0.75.dp.toPx()
                            )
                            drawLine(
                                color = palette.glassEdge.copy(alpha = 0.40f),
                                start = Offset(cx + topWallHalfW - 8.dp.toPx(), yTop),
                                end = Offset(cx + topWallHalfW, yTop),
                                strokeWidth = 0.75.dp.toPx()
                            )
                        }

                        // Label neatly outside right wall of bottom bulb (for sparse counts)
                        if (showScaleLabels) {
                            val midFrac = (seg.startFraction + seg.endFraction) / 2f
                            val midU = HourglassGeometry.bottomLevelFromBase(midFrac)
                            val yMid = chamberBottom - midU * halfH
                            val rightWall = cx + HourglassGeometry.halfWidthNorm(1f - midU) * maxBulbHalfW
                            val paint = if (isSel || isCur) activeLabelPaint else labelPaint
                            if (segs.size <= 6 || idx % 2 == 0 || isSel || isCur) {
                                drawContext.canvas.nativeCanvas.drawText(
                                    seg.shortLabel,
                                    rightWall + 7.dp.toPx(),
                                    yMid + vOff,
                                    paint
                                )
                            }
                        }
                    }
                }

                // Subtle glass specular highlight arc along left shoulder
                drawPath(
                    path = buildSheenPath(cx, neckY, halfH, maxBulbHalfW, isTop = true),
                    color = palette.glassSheen,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = buildSheenPath(cx, neckY, halfH, maxBulbHalfW, isTop = false),
                    color = palette.glassSheen,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                // Outer delicate glass vessel stroke
                drawPath(
                    path = outlinePath,
                    color = palette.glassEdge,
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
                )

                // Minimalist architectural top & bottom caps
                val capCorner = CornerRadius(capH * 0.42f, capH * 0.42f)
                drawRoundRect(
                    color = palette.inkPrimary.copy(alpha = if (palette.isDark) 0.85f else 0.88f),
                    topLeft = Offset(cx - capW / 2f, 0f),
                    size = Size(capW, capH),
                    cornerRadius = capCorner
                )
                drawRoundRect(
                    color = palette.inkPrimary.copy(alpha = if (palette.isDark) 0.85f else 0.88f),
                    topLeft = Offset(cx - capW / 2f, h - capH),
                    size = Size(capW, capH),
                    cornerRadius = capCorner
                )
            }
        }
    }
}

private fun buildBulbPath(
    cx: Float,
    neckY: Float,
    halfH: Float,
    maxHalfW: Float,
    isTop: Boolean
): Path {
    val path = Path()
    val steps = 48
    if (isTop) {
        val topY = neckY - halfH
        path.moveTo(cx - maxHalfW, topY)
        path.lineTo(cx + maxHalfW, topY)
        for (i in steps downTo 0) {
            val u = i / steps.toFloat()
            val y = neckY - u * halfH
            val hw = HourglassGeometry.halfWidthNorm(u) * maxHalfW
            path.lineTo(cx + hw, y)
        }
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            val y = neckY - u * halfH
            val hw = HourglassGeometry.halfWidthNorm(u) * maxHalfW
            path.lineTo(cx - hw, y)
        }
        path.close()
    } else {
        val botY = neckY + halfH
        path.moveTo(cx - HourglassGeometry.halfWidthNorm(0f) * maxHalfW, neckY)
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            val y = neckY + u * halfH
            val hw = HourglassGeometry.halfWidthNorm(u) * maxHalfW
            path.lineTo(cx + hw, y)
        }
        path.lineTo(cx - maxHalfW, botY)
        for (i in steps downTo 0) {
            val u = i / steps.toFloat()
            val y = neckY + u * halfH
            val hw = HourglassGeometry.halfWidthNorm(u) * maxHalfW
            path.lineTo(cx - hw, y)
        }
        path.close()
    }
    return path
}

private fun buildFullGlassPath(
    cx: Float,
    neckY: Float,
    halfH: Float,
    maxHalfW: Float
): Path {
    val path = Path()
    val steps = 40
    path.moveTo(cx - maxHalfW, neckY - halfH)
    path.lineTo(cx + maxHalfW, neckY - halfH)
    for (i in steps downTo 0) {
        val u = i / steps.toFloat()
        path.lineTo(cx + HourglassGeometry.halfWidthNorm(u) * maxHalfW, neckY - u * halfH)
    }
    for (i in 1..steps) {
        val u = i / steps.toFloat()
        path.lineTo(cx + HourglassGeometry.halfWidthNorm(u) * maxHalfW, neckY + u * halfH)
    }
    path.lineTo(cx - maxHalfW, neckY + halfH)
    for (i in steps downTo 0) {
        val u = i / steps.toFloat()
        path.lineTo(cx - HourglassGeometry.halfWidthNorm(u) * maxHalfW, neckY + u * halfH)
    }
    for (i in 1..steps) {
        val u = i / steps.toFloat()
        path.lineTo(cx - HourglassGeometry.halfWidthNorm(u) * maxHalfW, neckY - u * halfH)
    }
    path.close()
    return path
}

private fun buildSheenPath(
    cx: Float,
    neckY: Float,
    halfH: Float,
    maxHalfW: Float,
    isTop: Boolean
): Path {
    val path = Path()
    val uStart = 0.88f
    val uEnd = 0.42f
    val steps = 16
    for (i in 0..steps) {
        val u = uStart + (uEnd - uStart) * (i / steps.toFloat())
        val y = if (isTop) neckY - u * halfH else neckY + u * halfH
        val x = cx - HourglassGeometry.halfWidthNorm(u) * maxHalfW * 0.80f
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

private fun computeOptimalGrainRadius(totalUnits: Int, maxHalfW: Float, halfH: Float): Float {
    val approxArea = maxHalfW * 1.15f * halfH
    val perGrainArea = approxArea / totalUnits.coerceAtLeast(1)
    return (sqrt(perGrainArea.toDouble()).toFloat() * 0.36f)
        .coerceIn(1.05f, 11.5f)
}

/**
 * Deterministic packing of `count` grains conforming neatly to the curved bulb cavity.
 * Bottom bulb fills upward from flat cap; top bulb rests downward above neck.
 */
private fun packGrainsInBulb(
    count: Int,
    cx: Float,
    neckY: Float,
    halfH: Float,
    maxHalfW: Float,
    isTop: Boolean,
    startUnitIndex: Int
): List<GrainPoint> {
    if (count <= 0) return emptyList()
    // Cap rendered visual dots for 4,000+ life-week grains only if needed for crisp readability
    val displayCount = count.coerceAtMost(1400)
    val indexStep = count.toFloat() / displayCount.toFloat()
    val result = ArrayList<GrainPoint>(displayCount)

    // Choose row spacing so grains fill proportional bulb volume harmoniously
    val areaFactor = (maxHalfW * halfH * 1.05f) / displayCount.coerceAtLeast(1)
    val pitch = sqrt(areaFactor.toDouble()).toFloat().coerceIn(2.6f, 24f)

    var placed = 0
    var row = 0
    val maxRows = ((halfH * 0.96f) / pitch).toInt().coerceAtLeast(1)

    while (placed < displayCount && row < maxRows) {
        val u = if (isTop) {
            // Start slightly above neck and expand upward
            ((row + 0.65f) * pitch / halfH).coerceIn(0.06f, 0.96f)
        } else {
            // Start resting at bottom flat cap and stack upward
            (1f - (row + 0.55f) * pitch / halfH).coerceIn(0.08f, 0.97f)
        }
        val availHalfW = (HourglassGeometry.halfWidthNorm(u) * maxHalfW - pitch * 0.45f).coerceAtLeast(0f)
        val cols = ((availHalfW * 2f) / pitch).toInt().coerceAtLeast(1)
        val y = if (isTop) neckY - u * halfH else neckY + u * halfH
        val rowWidth = (cols - 1) * pitch
        val startX = cx - rowWidth / 2f

        for (c in 0 until cols) {
            if (placed >= displayCount) break
            // Slight stagger on alternating rows for organic quiet texture
            val stagger = if (row % 2 == 1 && cols > 2) pitch * 0.16f else 0f
            val x = (startX + c * pitch + stagger).coerceIn(cx - availHalfW, cx + availHalfW)
            val jitterY = (abs(sin((placed * 12.9898 + row * 78.233))) * pitch * 0.08f).toFloat()
            val mappedUnit = (startUnitIndex + (placed * indexStep).toInt())
            result.add(GrainPoint(x, y + if (isTop) -jitterY else jitterY, mappedUnit))
            placed++
        }
        row++
    }
    return result
}
