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
import com.example.model.DisplayDensity
import com.example.model.TimeScope
import com.example.model.VisualizationMode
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
    onSaveSettings: (com.example.model.LifeConfig, com.example.model.WeekStartDay, Boolean, com.example.model.ThemeMode, Int) -> Unit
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
                            percentDecimals = prefs.percentDecimals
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
                        CoreMetricsRow(
                            snapshot = snapshot,
                            includePercent = prefs.mode != VisualizationMode.RING,
                            percentDecimals = prefs.percentDecimals
                        )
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
                                percentDecimals = prefs.percentDecimals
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
                                top = if (prefs.mode == VisualizationMode.GRID) 2.dp else 8.dp,
                                bottom = 8.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        VisualizationStage(
                            mode = prefs.mode,
                            snapshot = snapshot,
                            showScaleLabels = prefs.showScaleLabels,
                            percentDecimals = prefs.percentDecimals,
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
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                        Spacer(modifier = Modifier.height(12.dp))

                        // Core Metrics Strip (tabular numerals ticking every second)
                        CoreMetricsRow(
                            snapshot = snapshot,
                            includePercent = false,
                            percentDecimals = prefs.percentDecimals
                        )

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
            initialConfig = prefs.lifeConfig,
            initialWeekStartDay = prefs.weekStartDay,
            initialPersistentNotificationEnabled = prefs.persistentNotificationEnabled,
            initialThemeMode = prefs.themeMode,
            initialPercentDecimals = prefs.percentDecimals,
            currentYear = snapshot.nowYear,
            onDismiss = onCloseLifeSettings,
            onSave = onSaveSettings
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
    percentDecimals: Int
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
            text = TimeCalendarEngine.formatPercent(snapshot.overallProgress, decimals = percentDecimals),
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
                percentDecimals = percentDecimals
            )
            VisualizationMode.HOURGLASS -> HourglassVisualization(
                snapshot = snapshot,
                inspectedSegmentIndex = inspectedSegmentIndex,
                onSelectSegment = onSelectSegment,
                showScaleLabels = showScaleLabels,
                percentDecimals = percentDecimals
            )
            VisualizationMode.GRID -> GridVisualization(
                snapshot = snapshot,
                inspectedSegmentIndex = inspectedSegmentIndex,
                onSelectSegment = onSelectSegment,
                showScaleLabels = showScaleLabels,
                percentDecimals = percentDecimals
            )
        }
    }
}

@Composable
private fun CoreMetricsRow(
    snapshot: com.example.model.TimeSnapshot,
    includePercent: Boolean,
    percentDecimals: Int
) {
    val palette = LocalSuiShiPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (includePercent) {
            MetricCell(
                label = "已過進度",
                value = TimeCalendarEngine.formatPercent(snapshot.overallProgress, decimals = percentDecimals),
                modifier = Modifier.weight(0.8f)
            )
            Spacer(
                modifier = Modifier
                    .width(0.75.dp)
                    .height(28.dp)
                    .background(palette.hairline)
            )
        }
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
