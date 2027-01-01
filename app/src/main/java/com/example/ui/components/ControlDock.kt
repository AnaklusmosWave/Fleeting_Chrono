package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.IconButton
import com.example.model.DisplayDensity
import com.example.model.TimePreferences
import com.example.model.TimeScope
import com.example.model.VisualizationMode
import com.example.ui.theme.LocalSuiShiPalette

/**
 * Always-expanded side-pane control panel used on wide (tablet/foldable) layouts.
 */
@Composable
fun ControlDock(
    preferences: TimePreferences,
    availableDensities: List<DisplayDensity>,
    densityCounts: Map<DisplayDensity, Int>,
    onSelectMode: (VisualizationMode) -> Unit,
    onSelectScope: (TimeScope) -> Unit,
    onSelectDensity: (DisplayDensity) -> Unit,
    onSelectShowScaleLabels: (Boolean) -> Unit,
    onOpenLifeSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSuiShiPalette.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
            ControlPanelContent(
                preferences = preferences,
                availableDensities = availableDensities,
                densityCounts = densityCounts,
                onSelectMode = onSelectMode,
                onSelectScope = onSelectScope,
                onSelectDensity = onSelectDensity,
                onSelectShowScaleLabels = onSelectShowScaleLabels,
                onOpenLifeSettings = onOpenLifeSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp, bottom = 14.dp)
            )
        }
    }
}

/**
 * Minimal stacked-lines menu trigger for compact handheld screens.
 * Placed right-aligned above the metrics divider with no background bar or text summary.
 */
@Composable
fun ControlSheetTrigger(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSuiShiPalette.current
    IconButton(
        onClick = onClick,
        modifier = modifier.testTag("toggle_controls_bar")
    ) {
        Icon(
            imageVector = Icons.Outlined.Menu,
            contentDescription = "展開檢視控制選項",
            modifier = Modifier.size(22.dp),
            tint = palette.inkMuted.copy(alpha = 0.80f)
        )
    }
}

/**
 * Overlay floating bottom sheet containing the 3-dimension view selectors.
 * Opening and closing it never shifts or resizes the visualization behind it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlBottomSheet(
    preferences: TimePreferences,
    availableDensities: List<DisplayDensity>,
    densityCounts: Map<DisplayDensity, Int>,
    onDismiss: () -> Unit,
    onSelectMode: (VisualizationMode) -> Unit,
    onSelectScope: (TimeScope) -> Unit,
    onSelectDensity: (DisplayDensity) -> Unit,
    onSelectShowScaleLabels: (Boolean) -> Unit,
    onOpenLifeSettings: () -> Unit
) {
    val palette = LocalSuiShiPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = palette.inkPrimary.copy(alpha = if (palette.isDark) 0.45f else 0.18f),
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.hairline) },
        contentWindowInsets = { WindowInsets(0) }
    ) {
        ControlPanelContent(
            preferences = preferences,
            availableDensities = availableDensities,
            densityCounts = densityCounts,
            onSelectMode = onSelectMode,
            onSelectScope = onSelectScope,
            onSelectDensity = onSelectDensity,
            onSelectShowScaleLabels = onSelectShowScaleLabels,
            onOpenLifeSettings = {
                onDismiss()
                onOpenLifeSettings()
            },
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp)
        )
    }
}

@Composable
private fun ControlPanelContent(
    preferences: TimePreferences,
    availableDensities: List<DisplayDensity>,
    densityCounts: Map<DisplayDensity, Int>,
    onSelectMode: (VisualizationMode) -> Unit,
    onSelectScope: (TimeScope) -> Unit,
    onSelectDensity: (DisplayDensity) -> Unit,
    onSelectShowScaleLabels: (Boolean) -> Unit,
    onOpenLifeSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSuiShiPalette.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 視覺化方式 (Primary Category)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "視覺化方式",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VisualizationMode.entries.forEach { mode ->
                    val selected = mode == preferences.mode
                    QuietSegmentButton(
                        label = mode.label,
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_${mode.name.lowercase()}")
                    )
                }
            }
        }

        // 2. 時間範圍
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "時間範圍",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkMuted
                )
                if (preferences.scope == TimeScope.LIFE || preferences.scope == TimeScope.CUSTOM) {
                    val quickLabel = if (preferences.scope == TimeScope.CUSTOM) {
                        preferences.customDuration.formatDurationLabel()
                    } else {
                        "${preferences.lifeConfig.birthDate.year} · ${preferences.lifeConfig.clampedExpectancy}歲"
                    }
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenLifeSettings() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag(
                                if (preferences.scope == TimeScope.CUSTOM) "dock_custom_settings_button"
                                else "dock_life_settings_button"
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = if (preferences.scope == TimeScope.CUSTOM) "調整自訂時間" else "人生時間設定",
                            modifier = Modifier.size(14.dp),
                            tint = if (palette.isDark) palette.sand else palette.sandDeep
                        )
                        Text(
                            text = quickLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (palette.isDark) palette.sand else palette.sandDeep
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeScope.entries.forEach { scope ->
                    val selected = scope == preferences.scope
                    QuietChipButton(
                        label = scope.label,
                        selected = selected,
                        onClick = { onSelectScope(scope) },
                        modifier = Modifier.testTag("scope_${scope.name.lowercase()}")
                    )
                }
            }
        }

        // 3. 顯示密度 (Filtered dynamically by scope >= density and mode rules)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "顯示密度",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkMuted
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableDensities.forEach { density ->
                    val selected = density == preferences.density
                    val count = densityCounts[density]
                    val label = if (density == DisplayDensity.CONTINUOUS) {
                        density.label
                    } else if (count != null && count > 0) {
                        "${density.label} $count"
                    } else {
                        density.label
                    }
                    QuietChipButton(
                        label = label,
                        selected = selected,
                        onClick = { onSelectDensity(density) },
                        modifier = Modifier.testTag("density_${density.name.lowercase()}")
                    )
                }
            }
        }

        // 4. 刻度文字 (Show / Hide tick, row, and cell text labels across visualizations)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "刻度文字",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuietChipButton(
                    label = "顯示",
                    selected = preferences.showScaleLabels,
                    onClick = { onSelectShowScaleLabels(true) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scale_labels_show")
                )
                QuietChipButton(
                    label = "隱藏",
                    selected = !preferences.showScaleLabels,
                    onClick = { onSelectShowScaleLabels(false) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scale_labels_hide")
                )
            }
        }
    }
}

@Composable
private fun QuietSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSuiShiPalette.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) palette.inkPrimary else palette.canvasBg)
            .border(
                width = 0.75.dp,
                color = if (selected) palette.inkPrimary else palette.hairline,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) palette.canvasBg else palette.inkSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun QuietChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSuiShiPalette.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) palette.sandSoft else palette.canvasBg)
            .border(
                width = 0.85.dp,
                color = if (selected) palette.sand else palette.hairline,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                if (palette.isDark) palette.sand else palette.sandDeep
            } else {
                palette.inkSecondary
            },
            maxLines = 1
        )
    }
}
