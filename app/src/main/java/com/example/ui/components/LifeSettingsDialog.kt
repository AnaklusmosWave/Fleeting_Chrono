package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.engine.TimeCalendarEngine
import com.example.model.LifeConfig
import com.example.model.SimpleDate
import com.example.model.ThemeMode
import com.example.model.TimePreferences
import com.example.model.WeekStartDay
import com.example.notification.ProgressNotificationManager
import com.example.ui.theme.LocalSuiShiPalette
import com.example.ui.theme.NumericTextStyles
import kotlin.math.roundToInt

@Composable
fun LifeSettingsDialog(
    initialConfig: LifeConfig,
    initialWeekStartDay: WeekStartDay,
    initialPersistentNotificationEnabled: Boolean,
    initialThemeMode: ThemeMode,
    initialPercentDecimals: Int,
    currentYear: Int,
    onDismiss: () -> Unit,
    onSave: (LifeConfig, WeekStartDay, Boolean, ThemeMode, Int) -> Unit
) {
    val palette = LocalSuiShiPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var themeMode by remember(initialThemeMode) { mutableStateOf(initialThemeMode) }
    var weekStartDay by remember(initialWeekStartDay) { mutableStateOf(initialWeekStartDay) }
    var percentDecimals by remember(initialPercentDecimals) {
        mutableIntStateOf(
            initialPercentDecimals.coerceIn(
                TimePreferences.MIN_PERCENT_DECIMALS,
                TimePreferences.MAX_PERCENT_DECIMALS
            )
        )
    }
    var persistentNotification by remember(initialPersistentNotificationEnabled) {
        mutableStateOf(initialPersistentNotificationEnabled)
    }
    var hasNotifPermission by remember {
        mutableStateOf(ProgressNotificationManager.hasNotificationPermission(context))
    }
    var showPermissionHint by remember { mutableStateOf(false) }

    var birthYear by remember(initialConfig) { mutableIntStateOf(initialConfig.birthDate.year) }
    var birthMonth by remember(initialConfig) { mutableIntStateOf(initialConfig.birthDate.month) }
    var birthDay by remember(initialConfig) { mutableIntStateOf(initialConfig.birthDate.day) }
    var expectancy by remember(initialConfig) { mutableIntStateOf(initialConfig.clampedExpectancy) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = ProgressNotificationManager.hasNotificationPermission(context)
                if (hasNotifPermission) {
                    showPermissionHint = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val enabledNow = granted && ProgressNotificationManager.hasNotificationPermission(context)
        hasNotifPermission = enabledNow
        if (enabledNow) {
            persistentNotification = true
            showPermissionHint = false
        } else {
            persistentNotification = false
            showPermissionHint = true
        }
    }

    val maxDayInMonth = TimeCalendarEngine.daysInMonth(birthYear, birthMonth)
    if (birthDay > maxDayInMonth) {
        birthDay = maxDayInMonth
    }

    val minBirthYear = 1920
    val maxBirthYear = currentYear.coerceAtLeast(2020)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                Text(
                    text = "設定",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.inkPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "設定將儲存於本機。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )

                // Theme mode (System / Light / Dark)
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "外觀主題",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = mode == themeMode
                        val shape = RoundedCornerShape(10.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(shape)
                                .background(if (selected) palette.sandSoft else palette.canvasBg)
                                .border(
                                    width = 0.85.dp,
                                    color = if (selected) palette.sand else palette.hairline,
                                    shape = shape
                                )
                                .clickable { themeMode = mode }
                                .testTag("theme_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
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
                }

                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                Spacer(modifier = Modifier.height(18.dp))

                // Week start day (Monday / Sunday)
                Text(
                    text = "每週起始日",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeekStartDay.entries.forEach { day ->
                        val selected = day == weekStartDay
                        val shape = RoundedCornerShape(10.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(shape)
                                .background(if (selected) palette.sandSoft else palette.canvasBg)
                                .border(
                                    width = 0.85.dp,
                                    color = if (selected) palette.sand else palette.hairline,
                                    shape = shape
                                )
                                .clickable { weekStartDay = day }
                                .testTag("week_start_${day.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = day.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) {
                                    if (palette.isDark) palette.sand else palette.sandDeep
                                } else {
                                    palette.inkSecondary
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                Spacer(modifier = Modifier.height(18.dp))

                // Percentage decimal places (0..6, truncated downward)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.percent_decimals_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkSecondary
                    )
                    Text(
                        text = stringResource(
                            R.string.percent_decimals_preview,
                            TimeCalendarEngine.formatPercent(0.99999999, percentDecimals)
                        ),
                        style = NumericTextStyles.inspectorMeta,
                        color = if (palette.isDark) palette.sand else palette.sandDeep
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                DateStepperRow(
                    label = "小數位數",
                    valueText = stringResource(R.string.percent_decimals_value, percentDecimals),
                    canDec = percentDecimals > TimePreferences.MIN_PERCENT_DECIMALS,
                    canInc = percentDecimals < TimePreferences.MAX_PERCENT_DECIMALS,
                    onDec = {
                        percentDecimals = (percentDecimals - 1).coerceAtLeast(
                            TimePreferences.MIN_PERCENT_DECIMALS
                        )
                    },
                    onInc = {
                        percentDecimals = (percentDecimals + 1).coerceAtMost(
                            TimePreferences.MAX_PERCENT_DECIMALS
                        )
                    },
                    testTagPrefix = "percent_decimals"
                )

                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                Spacer(modifier = Modifier.height(16.dp))

                // Persistent progress bar notification toggle
                val toggleNotification: (Boolean) -> Unit = { checked ->
                    if (!checked) {
                        persistentNotification = false
                        showPermissionHint = false
                    } else if (ProgressNotificationManager.hasNotificationPermission(context)) {
                        hasNotifPermission = true
                        persistentNotification = true
                        showPermissionHint = false
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        persistentNotification = false
                        showPermissionHint = true
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { toggleNotification(!persistentNotification) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.notif_setting_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.inkPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.notif_setting_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    }
                    Switch(
                        checked = persistentNotification,
                        onCheckedChange = toggleNotification,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.canvasBg,
                            checkedTrackColor = palette.sand,
                            checkedBorderColor = palette.sand,
                            uncheckedThumbColor = palette.inkSecondary,
                            uncheckedTrackColor = palette.canvasBg,
                            uncheckedBorderColor = palette.hairline
                        ),
                        modifier = Modifier.testTag("persistent_notification_switch")
                    )
                }

                if (showPermissionHint || (persistentNotification && !hasNotifPermission)) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.notif_permission_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                } else {
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.testTag("open_notification_settings_button")
                        ) {
                            Text(
                                text = stringResource(R.string.notif_open_system_settings),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (palette.isDark) palette.sand else palette.sandDeep
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "人生時間設定",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "出生日期",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Compact steppers for Year / Month / Day
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateStepperRow(
                        label = "年",
                        valueText = "$birthYear",
                        canDec = birthYear > minBirthYear,
                        canInc = birthYear < maxBirthYear,
                        onDec = { birthYear = (birthYear - 1).coerceAtLeast(minBirthYear) },
                        onInc = { birthYear = (birthYear + 1).coerceAtMost(maxBirthYear) },
                        testTagPrefix = "birth_year"
                    )
                    DateStepperRow(
                        label = "月",
                        valueText = "%02d".format(birthMonth),
                        canDec = birthMonth > 1,
                        canInc = birthMonth < 12,
                        onDec = { birthMonth = (birthMonth - 1).coerceAtLeast(1) },
                        onInc = { birthMonth = (birthMonth + 1).coerceAtMost(12) },
                        testTagPrefix = "birth_month"
                    )
                    DateStepperRow(
                        label = "日",
                        valueText = "%02d".format(birthDay),
                        canDec = birthDay > 1,
                        canInc = birthDay < maxDayInMonth,
                        onDec = { birthDay = (birthDay - 1).coerceAtLeast(1) },
                        onInc = { birthDay = (birthDay + 1).coerceAtMost(maxDayInMonth) },
                        testTagPrefix = "birth_day"
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                Spacer(modifier = Modifier.height(18.dp))

                // Life expectancy slider + fine +/- steppers (40 - 122 years)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "預期壽命",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkSecondary
                    )
                    Text(
                        text = "$expectancy 歲",
                        style = NumericTextStyles.metricValue,
                        color = if (palette.isDark) palette.sand else palette.sandDeep
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { expectancy = (expectancy - 1).coerceAtLeast(LifeConfig.MIN_EXPECTANCY) },
                        enabled = expectancy > LifeConfig.MIN_EXPECTANCY,
                        modifier = Modifier.testTag("expectancy_dec")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "減少預期壽命",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Slider(
                        value = expectancy.toFloat(),
                        onValueChange = { expectancy = it.roundToInt().coerceIn(LifeConfig.MIN_EXPECTANCY, LifeConfig.MAX_EXPECTANCY) },
                        valueRange = LifeConfig.MIN_EXPECTANCY.toFloat()..LifeConfig.MAX_EXPECTANCY.toFloat(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("expectancy_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = palette.sand,
                            activeTrackColor = palette.sand,
                            inactiveTrackColor = palette.track
                        )
                    )
                    IconButton(
                        onClick = { expectancy = (expectancy + 1).coerceAtMost(LifeConfig.MAX_EXPECTANCY) },
                        enabled = expectancy < LifeConfig.MAX_EXPECTANCY,
                        modifier = Modifier.testTag("expectancy_inc")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "增加預期壽命",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "40 歲",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkMuted
                    )
                    Text(
                        text = "${LifeConfig.MAX_EXPECTANCY} 歲",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkMuted
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("life_cancel_button")
                    ) {
                        Text("取消", color = palette.inkSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val clampedDay = birthDay.coerceIn(1, TimeCalendarEngine.daysInMonth(birthYear, birthMonth))
                            onSave(
                                LifeConfig(
                                    birthDate = SimpleDate(birthYear, birthMonth, clampedDay),
                                    expectancyYears = expectancy
                                ),
                                weekStartDay,
                                persistentNotification,
                                themeMode,
                                percentDecimals
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.inkPrimary,
                            contentColor = palette.canvasBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("life_save_button")
                    ) {
                        Text("儲存設定")
                    }
                }
            }
        }
    }
}

@Composable
private fun DateStepperRow(
    label: String,
    valueText: String,
    canDec: Boolean,
    canInc: Boolean,
    onDec: () -> Unit,
    onInc: () -> Unit,
    testTagPrefix: String
) {
    val palette = LocalSuiShiPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.canvasBg)
            .border(0.75.dp, palette.hairline, RoundedCornerShape(10.dp))
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.inkMuted
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDec,
                enabled = canDec,
                modifier = Modifier.testTag("${testTagPrefix}_dec")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = "減少$label",
                    modifier = Modifier.size(18.dp),
                    tint = if (canDec) palette.inkPrimary else palette.inkMuted.copy(alpha = 0.4f)
                )
            }
            Text(
                text = valueText,
                style = NumericTextStyles.metricValue,
                color = palette.inkPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(52.dp)
            )
            IconButton(
                onClick = onInc,
                enabled = canInc,
                modifier = Modifier.testTag("${testTagPrefix}_inc")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "增加$label",
                    modifier = Modifier.size(18.dp),
                    tint = if (canInc) palette.inkPrimary else palette.inkMuted.copy(alpha = 0.4f)
                )
            }
        }
    }
}
