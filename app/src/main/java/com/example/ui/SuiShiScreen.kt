package com.example.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.TimeCalendarEngine
import com.example.model.CustomDurationConfig
import com.example.model.DisplayDensity
import com.example.model.LifeConfig
import com.example.model.PercentDisplayMode
import com.example.model.ThemeMode
import com.example.model.TimeScope
import com.example.model.VisualizationMode
import com.example.model.WeekStartDay
import com.example.ui.components.ControlBottomSheet
import com.example.ui.components.ControlDock
import com.example.ui.components.ControlSheetTrigger
import com.example.ui.components.InspectorBar
import com.example.ui.components.LifeSettingsDialog
import com.example.ui.theme.LocalSuiShiPalette
import com.example.ui.theme.NumericTextStyles
import com.example.ui.visualizations.GridVisualization
import com.example.ui.visualizations.HourglassVisualization
import com.example.ui.visualizations.RingVisualization

@Composable
fun SuiShiScreen(
    uiState: SuiShiUiState,
    onSelectMode: (VisualizationMode) -> Unit,
    onSelectScope: (TimeScope) -> Unit,
    onSelectDensity: (DisplayDensity) -> Unit,
    onSetShowScaleLabels: (Boolean) -> Unit,
    onSelectSegment: (Int?) -> Unit,
    onToggleControls: () -> Unit,
    onOpenLifeSettings: () -> Unit,
    onCloseLifeSettings: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetWeekStartDay: (WeekStartDay) -> Unit,
    onSetPercentDecimals: (Int) -> Unit,
    onSetPercentDisplayMode: (PercentDisplayMode) -> Unit,
    onSetShowElapsedRemaining: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetPersistentNotificationEnabled: (Boolean) -> Unit,
    onUpdateCustomDuration: (CustomDurationConfig) -> Unit,
    onResetCustomStartToNow: () -> Unit,
    onUpdateLifeConfig: (LifeConfig) -> Unit
) {
    val palette = LocalSuiShiPalette.current
    val prefs = uiState.preferences
    val snapshot = uiState.snapshot

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvasBg)
    ) {
        val isExpanded = maxWidth >= 720.dp

        if (isExpanded) {
            // Adaptive two-pane serene layout for tablets / foldables
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.3f)
                        .fillMaxHeight()
                        .padding(horizontal = 28.dp, vertical = 20.dp)
                ) {
                    TopQuietHeader(
                        subtitle = formatHeaderSubtitle(snapshot, prefs.density),
                        onOpenSettings = onOpenLifeSettings
                    )
                    if (prefs.mode == VisualizationMode.GRID) {
                        Spacer(modifier = Modifier.height(10.dp))
                        GridHeadlineSummary(
                            snapshot = snapshot,
                            percentDecimals = prefs.percentDecimals,
                            percentDisplayMode = prefs.percentDisplayMode
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        VisualizationStage(
                            mode = prefs.mode,
                            snapshot = snapshot,
                            showScaleLabels = prefs.showScaleLabels,
                            percentDecimals = prefs.percentDecimals,
                            percentDisplayMode = prefs.percentDisplayMode,
                            showElapsedRemaining = prefs.showElapsedRemaining,
                            inspectedSegmentIndex = uiState.inspectedSegmentIndex,
                            onSelectSegment = onSelectSegment
                        )
                    }
                }

                VerticalDivider(thickness = 0.75.dp, color = palette.hairline)

                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .widthIn(max = 420.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        val showExpandedMetrics = prefs.showElapsedRemaining || prefs.mode != VisualizationMode.RING
                        if (showExpandedMetrics) {
                            CoreMetricsRow(
                                snapshot = snapshot,
                                includePercent = prefs.mode != VisualizationMode.RING,
                                includeElapsedRemaining = prefs.showElapsedRemaining,
                                percentDecimals = prefs.percentDecimals,
                                percentDisplayMode = prefs.percentDisplayMode
                            )
                        }
                        InspectorBar(
                            snapshot = snapshot,
                            inspectedSegmentIndex = uiState.inspectedSegmentIndex,
                            onClear = { onSelectSegment(null) },
                            percentDecimals = prefs.percentDecimals
                        )
                    }

                    ControlDock(
                        preferences = prefs,
                        availableDensities = uiState.availableDensities,
                        densityCounts = uiState.densityCounts,
                        onSelectMode = onSelectMode,
                        onSelectScope = onSelectScope,
                        onSelectDensity = onSelectDensity,
                        onSelectShowScaleLabels = onSetShowScaleLabels,
                        onOpenLifeSettings = onOpenLifeSettings
                    )
                }
            }
        } else {
            // Vertical handheld serene layout
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Top bar + plain summary + generous canvas
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TopQuietHeader(
                            subtitle = formatHeaderSubtitle(snapshot, prefs.density),
                            onOpenSettings = onOpenLifeSettings
                        )

                        if (prefs.mode == VisualizationMode.GRID) {
                            Spacer(modifier = Modifier.height(10.dp))
                            GridHeadlineSummary(
                                snapshot = snapshot,
                                percentDecimals = prefs.percentDecimals,
                                percentDisplayMode = prefs.percentDisplayMode
                            )
                        }
                    }

                    // Generous serene visualization canvas (full-bleed width available for Grid)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(
                                start = if (prefs.mode == VisualizationMode.GRID) 0.dp else 20.dp,
                                end = if (prefs.mode == VisualizationMode.GRID) 0.dp else 20.dp,
                                top = 8.dp,
                                bottom = 8.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        VisualizationStage(
                            mode = prefs.mode,
                            snapshot = snapshot,
                            showScaleLabels = prefs.showScaleLabels,
                            percentDecimals = prefs.percentDecimals,
                            percentDisplayMode = prefs.percentDisplayMode,
                            showElapsedRemaining = prefs.showElapsedRemaining,
                            inspectedSegmentIndex = uiState.inspectedSegmentIndex,
                            onSelectSegment = onSelectSegment
                        )
                    }

                    // Fixed-height Inspector Bar sitting flush against the left edge of the menu button's circular area
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 7.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        InspectorBar(
                            snapshot = snapshot,
                            inspectedSegmentIndex = uiState.inspectedSegmentIndex,
                            onClear = { onSelectSegment(null) },
                            percentDecimals = prefs.percentDecimals,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 44.dp)
                        )
                        ControlSheetTrigger(onClick = onToggleControls)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        if (prefs.showElapsedRemaining) {
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                            Spacer(modifier = Modifier.height(12.dp))

                            // Core Metrics Strip (tabular numerals ticking every second)
                            CoreMetricsRow(
                                snapshot = snapshot,
                                includePercent = false,
                                includeElapsedRemaining = true,
                                percentDecimals = prefs.percentDecimals,
                                percentDisplayMode = prefs.percentDisplayMode
                            )
                        }

                        Spacer(
                            modifier = Modifier
                                .navigationBarsPadding()
                                .height(16.dp)
                        )
                    }
                }
            }
        }

        if (!isExpanded && uiState.controlsExpanded) {
            ControlBottomSheet(
                preferences = prefs,
                availableDensities = uiState.availableDensities,
                densityCounts = uiState.densityCounts,
                onDismiss = {
                    if (uiState.controlsExpanded) {
                        onToggleControls()
                    }
                },
                onSelectMode = onSelectMode,
                onSelectScope = onSelectScope,
                onSelectDensity = onSelectDensity,
                onSelectShowScaleLabels = onSetShowScaleLabels,
                onOpenLifeSettings = onOpenLifeSettings
            )
        }
    }

    if (uiState.showLifeDialog) {
        LifeSettingsDialog(
            preferences = prefs,
            currentYear = snapshot.nowYear,
            nowMillis = snapshot.nowMillis,
            onDismiss = onCloseLifeSettings,
            onSetThemeMode = onSetThemeMode,
            onSetWeekStartDay = onSetWeekStartDay,
            onSetPercentDecimals = onSetPercentDecimals,
            onSetPercentDisplayMode = onSetPercentDisplayMode,
            onSetShowElapsedRemaining = onSetShowElapsedRemaining,
            onSetKeepScreenOn = onSetKeepScreenOn,
            onSetPersistentNotificationEnabled = onSetPersistentNotificationEnabled,
            onUpdateCustomDuration = onUpdateCustomDuration,
            onResetCustomStartToNow = onResetCustomStartToNow,
            onUpdateLifeConfig = onUpdateLifeConfig
        )
    }
}

private fun formatHeaderSubtitle(
    snapshot: com.example.model.TimeSnapshot,
    density: DisplayDensity
): String = when {
    snapshot.scope == TimeScope.LIFE && density == DisplayDensity.YEAR -> snapshot.scopeTitle
    snapshot.scope == TimeScope.LIFE && density != DisplayDensity.CONTINUOUS ->
        "${snapshot.scopeTitle} ${snapshot.totalUnitCount} ${density.label}"
    else -> "${snapshot.scopeTitle} ${density.label}"
}

@Composable
private fun TopQuietHeader(
    subtitle: String,
    onOpenSettings: () -> Unit
) {
    val palette = LocalSuiShiPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "歲時",
                style = MaterialTheme.typography.headlineSmall,
                color = palette.inkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkMuted,
                modifier = Modifier.padding(bottom = 3.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("top_settings_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = "設定",
                modifier = Modifier.size(20.dp),
                tint = palette.inkSecondary
            )
        }
    }
}

@Composable
private fun GridHeadlineSummary(
    snapshot: com.example.model.TimeSnapshot,
    percentDecimals: Int,
    percentDisplayMode: PercentDisplayMode
) {
    val palette = LocalSuiShiPalette.current
    val baseStyle = NumericTextStyles.heroPercentCompact
    val scaledStyle = when {
        percentDecimals >= 6 -> baseStyle.copy(fontSize = 24.sp, lineHeight = 30.sp)
        percentDecimals == 5 -> baseStyle.copy(fontSize = 28.sp, lineHeight = 34.sp)
        else -> baseStyle
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.Start
    ) {
        Text(
            text = TimeCalendarEngine.formatPercentForMode(
                snapshot.overallProgress,
                percentDisplayMode,
                decimals = percentDecimals
            ),
            style = scaledStyle,
            color = palette.inkPrimary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun VisualizationStage(
    mode: VisualizationMode,
    snapshot: com.example.model.TimeSnapshot,
    showScaleLabels: Boolean,
    percentDecimals: Int,
    percentDisplayMode: PercentDisplayMode,
    showElapsedRemaining: Boolean,
    inspectedSegmentIndex: Int?,
    onSelectSegment: (Int?) -> Unit
) {
    Crossfade(
        targetState = mode,
        animationSpec = tween(durationMillis = 280),
        label = "viz_crossfade"
    ) { activeMode ->
        when (activeMode) {
            VisualizationMode.RING -> RingVisualization(
                snapshot = snapshot,
                inspectedSegmentIndex = inspectedSegmentIndex,
                onSelectSegment = onSelectSegment,
                showScaleLabels = showScaleLabels,
                percentDecimals = percentDecimals,
                percentDisplayMode = percentDisplayMode,
                showElapsedRemaining = showElapsedRemaining
            )
            VisualizationMode.HOURGLASS -> HourglassVisualization(
                snapshot = snapshot,
                inspectedSegmentIndex = inspectedSegmentIndex,
                onSelectSegment = onSelectSegment,
                showScaleLabels = showScaleLabels,
                percentDecimals = percentDecimals,
                percentDisplayMode = percentDisplayMode
            )
            VisualizationMode.GRID -> GridVisualization(
                snapshot = snapshot,
                inspectedSegmentIndex = inspectedSegmentIndex,
                onSelectSegment = onSelectSegment,
                showScaleLabels = showScaleLabels,
                percentDecimals = percentDecimals,
                percentDisplayMode = percentDisplayMode
            )
        }
    }
}

@Composable
private fun CoreMetricsRow(
    snapshot: com.example.model.TimeSnapshot,
    includePercent: Boolean,
    includeElapsedRemaining: Boolean,
    percentDecimals: Int,
    percentDisplayMode: PercentDisplayMode
) {
    val palette = LocalSuiShiPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (includePercent) {
            MetricCell(
                label = if (percentDisplayMode == PercentDisplayMode.REMAINING) "剩餘進度" else "已過進度",
                value = TimeCalendarEngine.formatPercentForMode(
                    snapshot.overallProgress,
                    percentDisplayMode,
                    decimals = percentDecimals
                ),
                modifier = Modifier.weight(0.8f)
            )
            if (includeElapsedRemaining) {
                Spacer(
                    modifier = Modifier
                        .width(0.75.dp)
                        .height(28.dp)
                        .background(palette.hairline)
                )
            }
        }
        if (includeElapsedRemaining) {
            MetricCell(
                label = "經過時間",
                value = snapshot.elapsedFormatted,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (includePercent) 12.dp else 0.dp)
            )
            Spacer(
                modifier = Modifier
                    .width(0.75.dp)
                    .height(28.dp)
                    .background(palette.hairline)
            )
            MetricCell(
                label = "剩餘時間",
                value = snapshot.remainingFormatted,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp)
            )
        }
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSuiShiPalette.current
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.inkMuted,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = NumericTextStyles.metricValue,
            color = palette.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
