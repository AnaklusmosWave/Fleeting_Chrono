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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.engine.TimeCalendarEngine
import com.example.model.CustomDurationConfig
import com.example.model.LifeConfig
import com.example.model.PercentDisplayMode
import com.example.model.SimpleDate
import com.example.model.ThemeMode
import com.example.model.TimePreferences
import com.example.model.WeekStartDay
import com.example.notification.ProgressNotificationManager
import com.example.ui.theme.LocalSuiShiPalette
import com.example.ui.theme.NumericTextStyles
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifeSettingsDialog(
    preferences: TimePreferences,
    currentYear: Int,
    nowMillis: Long,
    onDismiss: () -> Unit,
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasNotifPermission by remember {
        mutableStateOf(ProgressNotificationManager.hasNotificationPermission(context))
    }
    var showPermissionHint by remember { mutableStateOf(false) }
    var showBirthDatePicker by remember { mutableStateOf(false) }

    // Local slider preview state so dragging stays silky smooth; commits on release.
    var sliderExpectancy by remember(preferences.lifeConfig.clampedExpectancy) {
        mutableIntStateOf(preferences.lifeConfig.clampedExpectancy)
    }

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
            onSetPersistentNotificationEnabled(true)
            showPermissionHint = false
        } else {
            onSetPersistentNotificationEnabled(false)
            showPermissionHint = true
        }
    }

    val birth = preferences.lifeConfig.birthDate
    val minBirthYear = 1920
    val maxBirthYear = currentYear.coerceAtLeast(2020)

    fun updateBirth(year: Int = birth.year, month: Int = birth.month, day: Int = birth.day) {
        val y = year.coerceIn(minBirthYear, maxBirthYear)
        val m = month.coerceIn(1, 12)
        val d = day.coerceIn(1, TimeCalendarEngine.daysInMonth(y, m))
        onUpdateLifeConfig(
            preferences.lifeConfig.copy(
                birthDate = SimpleDate(y, m, d)
            )
        )
    }

    val custom = preferences.customDuration
    val (customPreviewStart, customPreviewEnd) = remember(custom, nowMillis / 60_000L) {
        TimeCalendarEngine.computeCustomRange(custom, nowMillis)
    }
    val customRangePreview = remember(customPreviewStart, customPreviewEnd) {
        TimeCalendarEngine.formatDateTimeRange(customPreviewStart, customPreviewEnd)
    }

    fun updateCustom(
        years: Int = custom.clampedYears,
        months: Int = custom.clampedMonths,
        days: Int = custom.clampedDays,
        hours: Int = custom.clampedHours,
        minutes: Int = custom.clampedMinutes
    ) {
        val next = custom.copy(
            years = years.coerceIn(0, CustomDurationConfig.MAX_YEARS),
            months = months.coerceIn(0, CustomDurationConfig.MAX_MONTHS),
            days = days.coerceIn(0, CustomDurationConfig.MAX_DAYS),
            hours = hours.coerceIn(0, CustomDurationConfig.MAX_HOURS),
            minutes = minutes.coerceIn(0, CustomDurationConfig.MAX_MINUTES)
        )
        if (!next.hasPositiveDuration) return
        onUpdateCustomDuration(next)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = palette.inkPrimary.copy(alpha = if (palette.isDark) 0.45f else 0.18f),
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle(color = palette.hairline) },
        contentWindowInsets = { WindowInsets(0) },
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(top = 4.dp, bottom = 22.dp)
        ) {
                Text(
                    text = "設定",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.inkPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_auto_save_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )

                // Theme mode (System / Light / Dark)
                Spacer(modifier = Modifier.height(18.dp))
                SectionLabel("外觀主題")
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        OptionChip(
                            label = mode.label,
                            selected = mode == preferences.themeMode,
                            onClick = { onSetThemeMode(mode) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                SettingsDivider()

                // Week start day (Monday / Sunday)
                SectionLabel("每週起始日")
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WeekStartDay.entries.forEach { day ->
                        OptionChip(
                            label = day.label,
                            selected = day == preferences.weekStartDay,
                            onClick = { onSetWeekStartDay(day) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("week_start_${day.name.lowercase()}")
                        )
                    }
                }

                SettingsDivider()

                // Percent display mode (Elapsed / Remaining)
                SectionLabel(stringResource(R.string.percent_display_mode_title))
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PercentDisplayMode.entries.forEach { mode ->
                        OptionChip(
                            label = mode.label,
                            selected = mode == preferences.percentDisplayMode,
                            onClick = { onSetPercentDisplayMode(mode) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("percent_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Percentage decimal places (0..6, truncated downward)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionLabel(stringResource(R.string.percent_decimals_title))
                    Text(
                        text = stringResource(
                            R.string.percent_decimals_preview,
                            TimeCalendarEngine.formatPercentForMode(
                                progress = if (preferences.percentDisplayMode == PercentDisplayMode.REMAINING) 0.00000001 else 0.99999999,
                                mode = preferences.percentDisplayMode,
                                decimals = preferences.percentDecimals
                            )
                        ),
                        style = NumericTextStyles.inspectorMeta,
                        color = if (palette.isDark) palette.sand else palette.sandDeep
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                DateStepperRow(
                    label = "小數位數",
                    valueText = stringResource(R.string.percent_decimals_value, preferences.percentDecimals),
                    canDec = preferences.percentDecimals > TimePreferences.MIN_PERCENT_DECIMALS,
                    canInc = preferences.percentDecimals < TimePreferences.MAX_PERCENT_DECIMALS,
                    onDec = {
                        onSetPercentDecimals(
                            (preferences.percentDecimals - 1).coerceAtLeast(
                                TimePreferences.MIN_PERCENT_DECIMALS
                            )
                        )
                    },
                    onInc = {
                        onSetPercentDecimals(
                            (preferences.percentDecimals + 1).coerceAtMost(
                                TimePreferences.MAX_PERCENT_DECIMALS
                            )
                        )
                    },
                    testTagPrefix = "percent_decimals"
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
                Spacer(modifier = Modifier.height(12.dp))

                // Show / hide elapsed & remaining time toggle
                SettingsSwitchRow(
                    title = stringResource(R.string.show_elapsed_remaining_title),
                    description = stringResource(R.string.show_elapsed_remaining_desc),
                    checked = preferences.showElapsedRemaining,
                    onCheckedChange = onSetShowElapsedRemaining,
                    testTag = "show_elapsed_remaining_switch"
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Keep screen on toggle (FLAG_KEEP_SCREEN_ON)
                SettingsSwitchRow(
                    title = stringResource(R.string.keep_screen_on_title),
                    description = stringResource(R.string.keep_screen_on_desc),
                    checked = preferences.keepScreenOn,
                    onCheckedChange = onSetKeepScreenOn,
                    testTag = "keep_screen_on_switch"
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Persistent progress bar notification toggle
                val toggleNotification: (Boolean) -> Unit = { checked ->
                    if (!checked) {
                        onSetPersistentNotificationEnabled(false)
                        showPermissionHint = false
                    } else if (ProgressNotificationManager.hasNotificationPermission(context)) {
                        hasNotifPermission = true
                        onSetPersistentNotificationEnabled(true)
                        showPermissionHint = false
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onSetPersistentNotificationEnabled(false)
                        showPermissionHint = true
                    }
                }

                SettingsSwitchRow(
                    title = stringResource(R.string.notif_setting_title),
                    description = stringResource(R.string.notif_setting_desc),
                    checked = preferences.persistentNotificationEnabled,
                    onCheckedChange = toggleNotification,
                    testTag = "persistent_notification_switch"
                )

                if (showPermissionHint || (preferences.persistentNotificationEnabled && !hasNotifPermission)) {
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

                SettingsDivider()

                // Custom duration scope settings (Y / M / D / H / min)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.custom_scope_settings_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkPrimary
                    )
                    Text(
                        text = custom.formatDurationLabel(),
                        style = NumericTextStyles.inspectorMeta,
                        color = if (palette.isDark) palette.sand else palette.sandDeep
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = customRangePreview,
                    style = NumericTextStyles.inspectorMeta,
                    color = palette.inkMuted
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateStepperRow(
                        label = "年",
                        valueText = "${custom.clampedYears}",
                        canDec = custom.clampedYears > 0 && custom.copy(years = custom.clampedYears - 1).hasPositiveDuration,
                        canInc = custom.clampedYears < CustomDurationConfig.MAX_YEARS,
                        onDec = { updateCustom(years = custom.clampedYears - 1) },
                        onInc = { updateCustom(years = custom.clampedYears + 1) },
                        testTagPrefix = "custom_years"
                    )
                    DateStepperRow(
                        label = "月",
                        valueText = "${custom.clampedMonths}",
                        canDec = custom.clampedMonths > 0 && custom.copy(months = custom.clampedMonths - 1).hasPositiveDuration,
                        canInc = custom.clampedMonths < CustomDurationConfig.MAX_MONTHS,
                        onDec = { updateCustom(months = custom.clampedMonths - 1) },
                        onInc = { updateCustom(months = custom.clampedMonths + 1) },
                        testTagPrefix = "custom_months"
                    )
                    DateStepperRow(
                        label = "日",
                        valueText = "${custom.clampedDays}",
                        canDec = custom.clampedDays > 0 && custom.copy(days = custom.clampedDays - 1).hasPositiveDuration,
                        canInc = custom.clampedDays < CustomDurationConfig.MAX_DAYS,
                        onDec = { updateCustom(days = custom.clampedDays - 1) },
                        onInc = { updateCustom(days = custom.clampedDays + 1) },
                        testTagPrefix = "custom_days"
                    )
                    DateStepperRow(
                        label = "時",
                        valueText = "${custom.clampedHours}",
                        canDec = custom.clampedHours > 0 && custom.copy(hours = custom.clampedHours - 1).hasPositiveDuration,
                        canInc = custom.clampedHours < CustomDurationConfig.MAX_HOURS,
                        onDec = { updateCustom(hours = custom.clampedHours - 1) },
                        onInc = { updateCustom(hours = custom.clampedHours + 1) },
                        testTagPrefix = "custom_hours"
                    )
                    DateStepperRow(
                        label = "分",
                        valueText = "${custom.clampedMinutes}",
                        canDec = custom.clampedMinutes > 0 && custom.copy(minutes = custom.clampedMinutes - 1).hasPositiveDuration,
                        canInc = custom.clampedMinutes < CustomDurationConfig.MAX_MINUTES,
                        onDec = { updateCustom(minutes = custom.clampedMinutes - 1) },
                        onInc = { updateCustom(minutes = custom.clampedMinutes + 1) },
                        testTagPrefix = "custom_minutes"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onResetCustomStartToNow,
                        modifier = Modifier.testTag("custom_restart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (palette.isDark) palette.sand else palette.sandDeep
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.custom_scope_restart),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (palette.isDark) palette.sand else palette.sandDeep
                        )
                    }
                }

                SettingsDivider()

                // Life settings
                Text(
                    text = "人生時間設定",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.canvasBg)
                        .border(0.75.dp, palette.hairline, RoundedCornerShape(10.dp))
                        .clickable { showBirthDatePicker = true }
                        .padding(horizontal = 14.dp)
                        .testTag("birth_date_picker_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "出生日期",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = birth.formatSlash(),
                            style = NumericTextStyles.metricValue,
                            color = palette.inkPrimary
                        )
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = "選擇出生日期",
                            modifier = Modifier.size(16.dp),
                            tint = palette.inkMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Life expectancy slider + fine +/- steppers (40 - 122 years)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SectionLabel("預期壽命")
                    Text(
                        text = "$sliderExpectancy 歲",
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
                        onClick = {
                            val next = (sliderExpectancy - 1).coerceAtLeast(LifeConfig.MIN_EXPECTANCY)
                            sliderExpectancy = next
                            onUpdateLifeConfig(preferences.lifeConfig.copy(expectancyYears = next))
                        },
                        enabled = sliderExpectancy > LifeConfig.MIN_EXPECTANCY,
                        modifier = Modifier.testTag("expectancy_dec")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "減少預期壽命",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Slider(
                        value = sliderExpectancy.toFloat(),
                        onValueChange = {
                            sliderExpectancy = it.roundToInt().coerceIn(
                                LifeConfig.MIN_EXPECTANCY,
                                LifeConfig.MAX_EXPECTANCY
                            )
                        },
                        onValueChangeFinished = {
                            onUpdateLifeConfig(
                                preferences.lifeConfig.copy(expectancyYears = sliderExpectancy)
                            )
                        },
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
                        onClick = {
                            val next = (sliderExpectancy + 1).coerceAtMost(LifeConfig.MAX_EXPECTANCY)
                            sliderExpectancy = next
                            onUpdateLifeConfig(preferences.lifeConfig.copy(expectancyYears = next))
                        },
                        enabled = sliderExpectancy < LifeConfig.MAX_EXPECTANCY,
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
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.inkPrimary,
                            contentColor = palette.canvasBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("settings_done_button")
                    ) {
                        Text(stringResource(R.string.settings_done))
                    }
                }
        }
    }

    if (showBirthDatePicker) {
        BirthDatePickerDialog(
            initialDate = birth,
            minYear = minBirthYear,
            maxYear = maxBirthYear,
            nowMillis = nowMillis,
            onDismiss = { showBirthDatePicker = false },
            onConfirm = { picked ->
                updateBirth(year = picked.year, month = picked.month, day = picked.day)
                showBirthDatePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthDatePickerDialog(
    initialDate: SimpleDate,
    minYear: Int,
    maxYear: Int,
    nowMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (SimpleDate) -> Unit
) {
    val palette = LocalSuiShiPalette.current
    val utc = remember { TimeZone.getTimeZone("UTC") }
    val initialUtcMillis = remember(initialDate) {
        TimeCalendarEngine.startOfDayMillis(initialDate, utc)
    }
    val maxUtcMillis = remember(nowMillis / 60_000L) {
        val localCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val today = SimpleDate(
            year = localCal.get(Calendar.YEAR),
            month = localCal.get(Calendar.MONTH) + 1,
            day = localCal.get(Calendar.DAY_OF_MONTH)
        )
        TimeCalendarEngine.startOfDayMillis(today, utc)
    }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialUtcMillis.coerceAtMost(maxUtcMillis),
        yearRange = minYear..maxYear,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= maxUtcMillis
            override fun isSelectableYear(year: Int): Boolean = year in minYear..maxYear
        }
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis ?: return@TextButton
                    val cal = Calendar.getInstance(utc).apply { timeInMillis = millis }
                    onConfirm(
                        SimpleDate(
                            year = cal.get(Calendar.YEAR),
                            month = cal.get(Calendar.MONTH) + 1,
                            day = cal.get(Calendar.DAY_OF_MONTH)
                        )
                    )
                },
                modifier = Modifier.testTag("birth_date_picker_confirm")
            ) {
                Text(
                    text = "確定",
                    color = if (palette.isDark) palette.sand else palette.sandDeep
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("birth_date_picker_cancel")
            ) {
                Text("取消", color = palette.inkSecondary)
            }
        },
        colors = DatePickerDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        DatePicker(
            state = datePickerState,
            colors = DatePickerDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                titleContentColor = palette.inkSecondary,
                headlineContentColor = palette.inkPrimary,
                weekdayContentColor = palette.inkMuted,
                subheadContentColor = palette.inkSecondary,
                yearContentColor = palette.inkPrimary,
                currentYearContentColor = if (palette.isDark) palette.sand else palette.sandDeep,
                selectedYearContentColor = palette.canvasBg,
                selectedYearContainerColor = palette.inkPrimary,
                dayContentColor = palette.inkPrimary,
                disabledDayContentColor = palette.inkMuted.copy(alpha = 0.35f),
                selectedDayContentColor = palette.canvasBg,
                selectedDayContainerColor = palette.inkPrimary,
                todayContentColor = if (palette.isDark) palette.sand else palette.sandDeep,
                todayDateBorderColor = palette.sand
            )
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val palette = LocalSuiShiPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = palette.inkSecondary
    )
}

@Composable
private fun SettingsDivider() {
    val palette = LocalSuiShiPalette.current
    Spacer(modifier = Modifier.height(20.dp))
    HorizontalDivider(thickness = 0.75.dp, color = palette.hairline)
    Spacer(modifier = Modifier.height(18.dp))
}

@Composable
private fun OptionChip(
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
            .clickable(onClick = onClick),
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

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val palette = LocalSuiShiPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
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
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.canvasBg,
                checkedTrackColor = palette.sand,
                checkedBorderColor = palette.sand,
                uncheckedThumbColor = palette.inkSecondary,
                uncheckedTrackColor = palette.canvasBg,
                uncheckedBorderColor = palette.hairline
            ),
            modifier = Modifier.testTag(testTag)
        )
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
