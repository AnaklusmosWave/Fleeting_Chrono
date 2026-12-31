package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.TimeCalendarEngine
import com.example.model.SegmentStatus
import com.example.model.TimeSegment
import com.example.model.TimeSnapshot
import com.example.ui.theme.LocalSuiShiPalette
import com.example.ui.theme.NumericTextStyles

/**
 * Fixed-height detail inspector slot. Stays completely blank when idle to preserve
 * calm whitespace without shifting layout when a segment is tapped.
 */
@Composable
fun InspectorBar(
    snapshot: TimeSnapshot,
    inspectedSegmentIndex: Int?,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    percentDecimals: Int = 2
) {
    val palette = LocalSuiShiPalette.current
    val inspected = inspectedSegmentIndex?.let { snapshot.segments.getOrNull(it) }
    var lastShown by remember { mutableStateOf<TimeSegment?>(null) }
    if (inspected != null) {
        lastShown = inspected
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        AnimatedVisibility(
            visible = inspected != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val item = inspected ?: lastShown ?: return@AnimatedVisibility
            val statusLabel = when (item.status) {
                SegmentStatus.PAST -> "已度過"
                SegmentStatus.FUTURE -> "尚未到來"
                SegmentStatus.CURRENT -> "進行中 ${TimeCalendarEngine.formatPercent(item.progress, percentDecimals)}"
            }
            val badgeBg = when (item.status) {
                SegmentStatus.PAST -> palette.sand.copy(alpha = 0.20f)
                SegmentStatus.CURRENT -> palette.sand.copy(alpha = 0.30f)
                SegmentStatus.FUTURE -> palette.hairline.copy(alpha = 0.55f)
            }
            val badgeText = when (item.status) {
                SegmentStatus.PAST -> if (palette.isDark) palette.sand else palette.sandDeep
                SegmentStatus.CURRENT -> palette.inkPrimary
                SegmentStatus.FUTURE -> palette.inkSecondary
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.sandSoft.copy(alpha = if (palette.isDark) 0.55f else 0.72f))
                    .border(
                        width = 0.75.dp,
                        color = palette.sand.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(start = 14.dp, end = 2.dp),
                contentAlignment = Alignment.CenterStart
            ) {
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
                                text = item.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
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
                            text = item.rangeText,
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
            }
        }
    }
}
