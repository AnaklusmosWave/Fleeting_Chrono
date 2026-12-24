package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.TimeCalendarEngine
import com.example.model.DisplayDensity
import com.example.model.SegmentStatus
import com.example.model.TimeSnapshot
import com.example.ui.theme.LocalSuiShiPalette
import com.example.ui.theme.NumericTextStyles

/**
 * Fixed-height detail inspector strip preventing any layout jump during hover/tap exploration.
 */
@Composable
fun InspectorBar(
    snapshot: TimeSnapshot,
    inspectedSegmentIndex: Int?,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSuiShiPalette.current
    val inspected = inspectedSegmentIndex?.let { snapshot.segments.getOrNull(it) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (inspected != null) palette.sandSoft.copy(alpha = if (palette.isDark) 0.55f else 0.72f)
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .border(
                width = 0.75.dp,
                color = if (inspected != null) palette.sand.copy(alpha = 0.45f) else palette.hairline,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(start = 16.dp, end = if (inspected != null) 4.dp else 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (inspected != null) {
            val statusLabel = when (inspected.status) {
                SegmentStatus.PAST -> "已度過"
                SegmentStatus.FUTURE -> "尚未到來"
                SegmentStatus.CURRENT -> "進行中 ${TimeCalendarEngine.formatPercent(inspected.progress, 1)}"
            }
            val badgeBg = when (inspected.status) {
                SegmentStatus.PAST -> palette.sand.copy(alpha = 0.20f)
                SegmentStatus.CURRENT -> palette.sand.copy(alpha = 0.30f)
                SegmentStatus.FUTURE -> palette.hairline.copy(alpha = 0.55f)
            }
            val badgeText = when (inspected.status) {
                SegmentStatus.PAST -> if (palette.isDark) palette.sand else palette.sandDeep
                SegmentStatus.CURRENT -> palette.inkPrimary
                SegmentStatus.FUTURE -> palette.inkSecondary
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = inspected.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                style = NumericTextStyles.inspectorMeta,
                                color = badgeText,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = inspected.rangeText,
                        style = NumericTextStyles.inspectorMeta,
                        color = palette.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("clear_inspector_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "清除區段檢視",
                        modifier = Modifier.size(18.dp),
                        tint = palette.inkMuted
                    )
                }
            }
        } else {
            val currentClock = "%04d/%02d/%02d  %02d:%02d:%02d".format(
                snapshot.nowYear,
                snapshot.nowMonth,
                snapshot.nowDay,
                snapshot.nowHour,
                snapshot.nowMinute,
                snapshot.nowSecond
            )
            val secondaryText = if (snapshot.density == DisplayDensity.CONTINUOUS) {
                snapshot.scopeRangeText
            } else {
                "輕觸或滑動圖形檢視 · ${snapshot.completedUnitCount}/${snapshot.totalUnitCount} 已過"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentClock,
                        style = NumericTextStyles.metricValue,
                        color = palette.inkPrimary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = secondaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (snapshot.density != DisplayDensity.CONTINUOUS && snapshot.currentSegmentIndex >= 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val cur = snapshot.segments.getOrNull(snapshot.currentSegmentIndex)
                    if (cur != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.track)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = cur.shortLabel,
                                style = NumericTextStyles.inspectorMeta,
                                color = palette.inkSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
