package com.meteor.memory.feature.settings

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 更多外观设置（1.7.4）: the appearance rows that do not need to be on the
 * first settings page. The theme choice stays on the main page; these are the
 * secondary switches the person rarely touches.
 */
@Composable
fun AppearanceSettingsScreen(
    settings: AppSettings,
    onDynamicColorChanged: (Boolean) -> Unit,
    onAnimationsChanged: (Boolean) -> Unit,
    onHideStatusBarChanged: (Boolean) -> Unit,
    /** The palettes to offer, with the swatches to preview each one. */
    paletteOptions: List<PaletteOption> = emptyList(),
    onPaletteChanged: (String) -> Unit = {},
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
                // The palette picker only means something while Material You is
                // off: with dynamic colour on, the wallpaper drives every role.
                if (paletteOptions.isNotEmpty()) {
                    PalettePicker(
                        options = paletteOptions,
                        selectedId = settings.paletteId,
                        enabled = !settings.dynamicColor,
                        onSelect = onPaletteChanged,
                    )
                    Hairline()
                }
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
                ToggleRow(
                    title = stringResource(R.string.settings_animations),
                    subtitle = stringResource(R.string.settings_animations_desc),
                    checked = settings.animationsEnabled,
                    onCheckedChange = onAnimationsChanged,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_hide_status_bar),
                    subtitle = stringResource(R.string.settings_hide_status_bar_desc),
                    checked = settings.hideStatusBar,
                    onCheckedChange = onHideStatusBarChanged,
                )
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
    canScheduleExactAlarms: Boolean,
    onDiaryReminderEnabledChanged: (Boolean) -> Unit,
    onQuestionReminderEnabledChanged: (Boolean) -> Unit,
    onUpdateNotificationEnabledChanged: (Boolean) -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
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
 * The palette picker: one card per palette, each showing its three scheme hues
 * plus the selection state.
 *
 * A palette is a mood rather than a single colour, so the swatches are the
 * point: someone choosing between them is comparing combinations, and a row of
 * three dots answers that faster than a name would. The selected card is marked
 * by a ring **and** a filled check dot, so the state does not depend on hue.
 */
@Composable
private fun PalettePicker(
    options: List<PaletteOption>,
    selectedId: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(
            text = stringResource(R.string.settings_palette),
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.settings_palette_desc),
            modifier = Modifier.padding(top = 2.dp),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!enabled) {
            Text(
                text = stringResource(R.string.settings_palette_disabled_by_dynamic),
                modifier = Modifier.padding(top = 6.dp),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            modifier = Modifier.padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                PaletteRow(
                    option = option,
                    selected = option.id == selectedId,
                    enabled = enabled,
                    onClick = { onSelect(option.id) },
                )
            }
        }
    }
}

@Composable
private fun PaletteRow(
    option: PaletteOption,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.outlineVariant,
        label = "palette-border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.dp else 1.dp,
        label = "palette-border-width",
    )
    val background by animateColorAsState(
        targetValue = if (selected) scheme.primaryContainer.copy(alpha = 0.5f) else scheme.surface,
        label = "palette-background",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .border(borderWidth, borderColor, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Three overlapping dots: the lead hue on top, its two partners behind.
        Box(Modifier.size(width = 62.dp, height = 28.dp)) {
            listOf(option.tertiary, option.secondary, option.primary).forEachIndexed { index, color ->
                Box(
                    Modifier
                        .padding(start = (index * 18).dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(2.dp, scheme.surface, CircleShape),
                )
            }
        }
        Text(
            text = option.label,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
        )
        // A filled dot for the selected row: the ring alone would be invisible
        // to anyone who cannot tell the accent from the hairline.
        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Canvas(Modifier.size(20.dp)) {
                    drawCircle(color = scheme.primary)
                    val unit = size.minDimension / 20f
                    val tick = androidx.compose.ui.graphics.Path().apply {
                        moveTo(5.6f * unit, 10.4f * unit)
                        lineTo(8.8f * unit, 13.6f * unit)
                        lineTo(14.6f * unit, 6.8f * unit)
                    }
                    drawPath(
                        path = tick,
                        color = scheme.onPrimary,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 2f * unit,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            join = androidx.compose.ui.graphics.StrokeJoin.Round,
                        ),
                    )
                }
            } else {
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, scheme.outline, CircleShape),
                )
            }
        }
    }
}
