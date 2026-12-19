package com.meteor.memory.feature.settings

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 更多外观与交互设置：二级页把「外观」与「交互」分成两个独立分块。
 * 外观负责动态取色、配色、流光、动画、阴影与状态栏；交互负责触感反馈与
 * 震动强度（应用独立控制，不跟随系统触感开关）。
 */
@Composable
fun AppearanceSettingsScreen(
    settings: AppSettings,
    onDynamicColorChanged: (Boolean) -> Unit,
    onAnimationsChanged: (Boolean) -> Unit,
    onShadowsChanged: (Boolean) -> Unit = {},
    onBlurChanged: (Boolean) -> Unit = {},
    onFloatingTabBarChanged: (Boolean) -> Unit = {},
    onHapticsChanged: (Boolean) -> Unit = {},
    onHapticsStrengthChanged: (HapticStrength) -> Unit = {},
    onHideStatusBarChanged: (Boolean) -> Unit,
    /** The palettes to offer, with the swatches to preview each one. */
    paletteOptions: List<PaletteOption> = emptyList(),
    onPaletteChanged: (String) -> Unit = {},
    onDynamicFlowChanged: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        SettingsHeader(
            onBack = onBack,
            title = stringResource(R.string.settings_more_appearance),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            SettingsSection(title = stringResource(R.string.settings_section_appearance)) {
                // Dynamic colour is an Android 12+ capability; older releases
                // fall back to the built-in palette, so the switch would lie.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ToggleRow(
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = stringResource(R.string.settings_dynamic_color_desc),
                        checked = settings.dynamicColor,
                        onCheckedChange = onDynamicColorChanged,
                    )
                    Hairline()
                }
                // The palette stays selectable under dynamic colour: choosing one
                // turns the wallpaper colours off, which is the only way back
                // from a wallpaper the user dislikes. The previous "disabled
                // while dynamic colour is on" behaviour left no way out.
                if (paletteOptions.isNotEmpty()) {
                    PaletteChoiceRow(
                        options = paletteOptions,
                        selectedId = settings.paletteId,
                        dynamicColor = settings.dynamicColor,
                        animationsEnabled = settings.animationsEnabled,
                        onSelect = onPaletteChanged,
                    )
                    Hairline()
                }
                ToggleRow(
                    title = stringResource(R.string.settings_dynamic_flow),
                    subtitle = stringResource(R.string.settings_dynamic_flow_desc),
                    checked = settings.dynamicFlowEnabled,
                    onCheckedChange = onDynamicFlowChanged,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_animations),
                    subtitle = stringResource(R.string.settings_animations_desc),
                    checked = settings.animationsEnabled,
                    onCheckedChange = onAnimationsChanged,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_shadows),
                    subtitle = stringResource(R.string.settings_shadows_desc),
                    checked = settings.shadowsEnabled,
                    onCheckedChange = onShadowsChanged,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_blur),
                    subtitle = stringResource(R.string.settings_blur_desc),
                    checked = settings.blurEnabled,
                    onCheckedChange = onBlurChanged,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_floating_tab_bar),
                    subtitle = stringResource(R.string.settings_floating_tab_bar_desc),
                    checked = settings.floatingTabBar,
                    onCheckedChange = onFloatingTabBarChanged,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_hide_status_bar),
                    subtitle = stringResource(R.string.settings_hide_status_bar_desc),
                    checked = settings.hideStatusBar,
                    onCheckedChange = onHideStatusBarChanged,
                )
                Hairline()
            }
            SettingsSection(title = stringResource(R.string.settings_section_interaction)) {
                ToggleRow(
                    title = stringResource(R.string.settings_haptics),
                    subtitle = stringResource(R.string.settings_haptics_desc),
                    checked = settings.hapticsEnabled,
                    onCheckedChange = onHapticsChanged,
                )
                Hairline()
                HapticStrengthRow(
                    selected = settings.hapticsStrength,
                    enabled = settings.hapticsEnabled,
                    onSelect = onHapticsStrengthChanged,
                )
                Hairline()
            }
        }
    }
}

/** 震动强度三档选择：轻触 / 适中 / 强烈。关闭触感反馈时整行禁用。 */
@Composable
private fun HapticStrengthRow(
    selected: HapticStrength,
    enabled: Boolean,
    onSelect: (HapticStrength) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SettingsRow {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_haptics_strength),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) scheme.onSurface else scheme.outline,
            )
            Text(
                text = stringResource(R.string.settings_haptics_strength_desc),
                modifier = Modifier.padding(top = 2.dp),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = scheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HapticStrength.entries.forEach { option ->
                    val isSelected = option == selected
                    val label = stringResource(
                        when (option) {
                            HapticStrength.LIGHT -> R.string.settings_haptics_light
                            HapticStrength.MEDIUM -> R.string.settings_haptics_medium
                            HapticStrength.STRONG -> R.string.settings_haptics_strong
                        },
                    )
                    val shape = RoundedCornerShape(999.dp)
                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(
                                if (enabled && isSelected) scheme.primaryContainer else Color.Transparent,
                            )
                            .border(
                                width = 1.dp,
                                color = when {
                                    !enabled -> scheme.outlineVariant.copy(alpha = 0.5f)
                                    isSelected -> scheme.primary
                                    else -> scheme.outlineVariant
                                },
                                shape = shape,
                            )
                            .clickable(enabled = enabled) { onSelect(option) }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                !enabled -> scheme.outline
                                isSelected -> scheme.onPrimaryContainer
                                else -> scheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 更多通知设置（1.7.4）: the main page keeps only the master switch; the
 * per-reminder switches and the system-permission guidance live here.
 */
@Composable
fun NotificationSettingsScreen(
    settings: AppSettings,
    notificationsAllowed: Boolean,
    dailyReminderAllowed: Boolean,
    questionReminderAllowed: Boolean,
    canScheduleExactAlarms: Boolean,
    onHeadsUpNotificationsEnabledChanged: (Boolean) -> Unit,
    onDiaryReminderEnabledChanged: (Boolean) -> Unit,
    onQuestionReminderEnabledChanged: (Boolean) -> Unit,
    onUpdateNotificationEnabledChanged: (Boolean) -> Unit,
    onOpenDailyReminderSettings: () -> Unit,
    onOpenQuestionReminderSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenBackgroundRestrictionSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = settings.notificationsEnabled
    Column(modifier = modifier.fillMaxSize()) {
        SettingsHeader(
            onBack = onBack,
            title = stringResource(R.string.settings_more_notifications),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            if (!enabled) {
                Text(
                    text = stringResource(R.string.settings_notifications_detail_off),
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingsSection(title = stringResource(R.string.settings_section_notifications)) {
                ToggleRow(
                    title = stringResource(R.string.settings_heads_up_notifications),
                    subtitle = stringResource(R.string.settings_heads_up_notifications_desc),
                    checked = settings.headsUpNotificationsEnabled,
                    onCheckedChange = onHeadsUpNotificationsEnabledChanged,
                    enabled = enabled,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_diary_reminder),
                    subtitle = stringResource(R.string.settings_diary_reminder_desc),
                    checked = settings.diaryReminderEnabled,
                    onCheckedChange = onDiaryReminderEnabledChanged,
                    enabled = enabled,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_question_reminder),
                    subtitle = stringResource(R.string.settings_question_reminder_desc),
                    checked = settings.questionReminderEnabled,
                    onCheckedChange = onQuestionReminderEnabledChanged,
                    enabled = enabled,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_update_notification),
                    subtitle = stringResource(R.string.settings_update_notification_desc),
                    checked = settings.updateNotificationEnabled,
                    onCheckedChange = onUpdateNotificationEnabledChanged,
                    enabled = enabled,
                )
                if (enabled) {
                    if (!notificationsAllowed) {
                        Hairline()
                        StatusActionRow(
                            text = stringResource(R.string.settings_notifications_unavailable),
                            action = stringResource(R.string.settings_open_notification_settings),
                            onAction = onOpenNotificationSettings,
                        )
                    } else {
                        // Channel checks are only meaningful once app-level
                        // notifications are allowed. Each reminder opens its own
                        // currently selected channel page (heads-up or quiet).
                        if (!dailyReminderAllowed) {
                            Hairline()
                            StatusActionRow(
                                text = stringResource(R.string.settings_daily_channel_unavailable),
                                action = stringResource(R.string.settings_open_daily_channel_settings),
                                onAction = onOpenDailyReminderSettings,
                            )
                        }
                        if (!questionReminderAllowed) {
                            Hairline()
                            StatusActionRow(
                                text = stringResource(R.string.settings_question_channel_unavailable),
                                action = stringResource(R.string.settings_open_question_channel_settings),
                                onAction = onOpenQuestionReminderSettings,
                            )
                        }
                    }
                    // Exact alarms are only surfaced when the system withholds
                    // them; reminders still fire with inexact precision.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExactAlarms) {
                        Hairline()
                        StatusActionRow(
                            text = stringResource(R.string.settings_exact_alarm_unavailable),
                            action = stringResource(R.string.settings_request_exact_alarm_settings),
                            onAction = onOpenExactAlarmSettings,
                        )
                    }
                    Hairline()
                    StatusActionRow(
                        text = stringResource(R.string.settings_background_restrictions_hint),
                        action = stringResource(R.string.settings_open_background_settings),
                        onAction = onOpenBackgroundRestrictionSettings,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusActionRow(
    text: String,
    action: String,
    onAction: () -> Unit,
) {
    SettingsRow {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = onAction,
                // Align the button's label with the sentence above instead of
                // letting the default 12dp content padding indent it.
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .heightIn(min = 34.dp),
            ) {
                Text(
                    text = action,
                    fontSize = 14.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * One selectable palette, as the picker needs to draw it.
 *
 * The palettes themselves live in `:app` (they are `ColorScheme`s), and a
 * feature module must not depend on the app (R1). So the host resolves each
 * palette into this plain description — an id to persist, a label to show, and
 * the swatches to preview it with — and passes it in.
 */
data class PaletteOption(
    val id: String,
    val label: String,
    /** The lead hue, used for the selection ring and the first swatch. */
    val primary: Color,
    /** The two partner hues that follow it. */
    val secondary: Color,
    val tertiary: Color,
)

/**
 * The palette row: a title, the current palette's name with its three swatches,
 * and an anchored dropdown — the same interaction the theme and file-picker rows
 * use, so the appearance page reads as one control family.
 *
 * A palette is a mood rather than a single colour, so the swatches are the
 * point: someone choosing between them is comparing combinations, and three
 * dots answer that faster than a name would.
 */
@Composable
private fun PaletteChoiceRow(
    options: List<PaletteOption>,
    selectedId: String,
    dynamicColor: Boolean,
    animationsEnabled: Boolean,
    onSelect: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val selected = options.firstOrNull { it.id == selectedId } ?: options.firstOrNull()

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_palette),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                )
                Text(
                    text = stringResource(
                        if (dynamicColor) {
                            R.string.settings_palette_desc_dynamic
                        } else {
                            R.string.settings_palette_desc
                        },
                    ),
                    modifier = Modifier.padding(top = 2.dp),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = scheme.onSurfaceVariant,
                )
            }
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { expanded = true }
                        .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    selected?.let { PaletteSwatches(it, swatchSize = 18.dp) }
                    Text(
                        text = selected?.label.orEmpty(),
                        modifier = Modifier.padding(start = 8.dp),
                        fontSize = 14.sp,
                        color = scheme.primary,
                    )
                    ChevronUpDownIcon(
                        expanded = expanded,
                        tint = scheme.primary,
                        animationsEnabled = animationsEnabled,
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    offset = DpOffset(0.dp, 4.dp),
                    modifier = Modifier.widthIn(min = 220.dp),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            // `DropdownMenuItem` hard-codes a bounded ripple and
                            // does not clip, so its press feedback is a rectangle.
                            // Clipping to the same shape the menu uses keeps it
                            // inside the panel.
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PaletteSwatches(option, swatchSize = 20.dp)
                                    Text(
                                        text = option.label,
                                        modifier = Modifier.padding(start = 12.dp),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            },
                            trailingIcon = if (option.id == selectedId) {
                                {
                                    Text(text = "✓", color = scheme.primary)
                                }
                            } else {
                                null
                            },
                            onClick = {
                                onSelect(option.id)
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Three overlapping dots: the lead hue on top, its two partners behind. */
@Composable
private fun PaletteSwatches(option: PaletteOption, swatchSize: Dp) {
    val scheme = MaterialTheme.colorScheme
    // Each dot sits two thirds of a swatch further right, so the three overlap
    // and the row is two swatches wide rather than three.
    val step = swatchSize * 0.68f
    Box(Modifier.size(width = swatchSize + step * 2, height = swatchSize)) {
        listOf(option.tertiary, option.secondary, option.primary).forEachIndexed { index, color ->
            Box(
                Modifier
                    .padding(start = step * index)
                    .size(swatchSize)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.5.dp, scheme.surface, CircleShape),
            )
        }
    }
}
