package com.meteor.memory.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth

/**
 * Settings screen: appearance / profile / security / AI / notifications /
 * backup / updates / diagnostics / about.
 *
 * Holds no business logic — it renders [AppSettings] and emits intents upward.
 * Sections that need a service (backup, log export) are injected as slots so
 * this module never depends on Hilt or on `:app`.
 *
 * Visual language follows the settings design sheet: a 28dp pastel icon tile
 * in front of each 13sp section caption, white 20dp cards, 14×16 rows separated
 * by a single hairline, and 48dp pill buttons.
 *
 * Colour: each section wears one of the scheme's three hues ([SettingsHue]),
 * never a literal and never `:app`'s accent types — a feature module colours
 * with `MaterialTheme.colorScheme` roles only (docs/DEVELOPMENT.md §15.1.1).
 * Captions and icon tiles carry the hue; the cards stay `surface` so the page
 * does not turn into a stack of tinted boxes.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    versionName: String,
    onDarkModeChanged: (DarkMode) -> Unit,
    onAppLockChanged: (Boolean) -> Unit,
    onScreenshotProtectionChanged: (Boolean) -> Unit,
    onMediaPickerModeChanged: (MediaPickerMode) -> Unit,
    onVerboseLoggingChanged: (Boolean) -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDonate: () -> Unit,
    onOpenBirthDate: () -> Unit,
    onAutoCheckForUpdatesChanged: (Boolean) -> Unit,
    onUpdateChannelChanged: (UpdateChannel) -> Unit,
    updateStatusText: String,
    updateBusy: Boolean,
    /** Version shown by the install row: the pending release, or the current one when none. */
    updateVersionName: String,
    updateCanInstall: Boolean,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    logSizeBytes: Long,
    notificationPermissionDenied: Boolean,
    onNotificationsEnabledChanged: (Boolean) -> Unit,
    onOpenNotificationDetail: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onDismissNotificationPermissionDenied: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    /** Debug-only extra entry; `null` keeps the section clean in release builds. */
    onOpenDiagnostics: (() -> Unit)? = null,
    backupActions: @Composable () -> Unit = {},
    logActions: @Composable () -> Unit = {},
    aiActions: @Composable () -> Unit = {},
    appLockUnavailable: Boolean = false,
    onDismissAppLockUnavailable: () -> Unit = {},
    onOpenSecuritySettings: () -> Unit = {},
) {
    // Read off the settings snapshot rather than taken as a parameter: the screen
    // already receives it, so honouring the animation switch costs no signature.
    val animationsEnabled = settings.animationsEnabled
    Column(modifier = modifier.fillMaxSize()) {
        SettingsHeader(
            onBack = onBack,
            title = stringResource(R.string.settings_title),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            SettingsSection(
                title = stringResource(R.string.settings_section_appearance),
                hue = SettingsHue.PRIMARY,
                glyph = SettingsGlyph.THEME,
            ) {
                SettingsChoiceRow(
                    title = stringResource(R.string.settings_dark_mode),
                    options = listOf(
                        ChoiceOption(
                            value = DarkMode.FOLLOW_SYSTEM,
                            label = stringResource(R.string.settings_dark_follow_system),
                        ),
                        ChoiceOption(
                            value = DarkMode.DARK,
                            label = stringResource(R.string.settings_dark_dark),
                        ),
                        ChoiceOption(
                            value = DarkMode.LIGHT,
                            label = stringResource(R.string.settings_dark_light),
                        ),
                    ),
                    selected = settings.darkMode,
                    icon = { mode -> ThemeChoiceGlyph(mode) },
                    onSelect = onDarkModeChanged,
                    hue = SettingsHue.PRIMARY,
                    animationsEnabled = animationsEnabled,
                )
                Hairline()
                ChevronRow(
                    title = stringResource(R.string.settings_more_appearance),
                    subtitle = stringResource(R.string.settings_more_appearance_desc),
                    onClick = onOpenAppearanceSettings,
                    hue = SettingsHue.PRIMARY,
                )
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_profile),
                hue = SettingsHue.SECONDARY,
                glyph = SettingsGlyph.PROFILE,
            ) {
                ChevronRow(
                    title = stringResource(R.string.settings_birth_date),
                    subtitle = stringResource(R.string.settings_birth_date_desc),
                    onClick = onOpenBirthDate,
                    hue = SettingsHue.SECONDARY,
                )
            }

            // Which picker the editors open (ADR-059). The in-app picker keeps
            // source metadata, which the album's "by source date" ordering needs.
            SettingsSection(
                title = stringResource(R.string.settings_section_media),
                hue = SettingsHue.SECONDARY,
                glyph = SettingsGlyph.MEDIA,
            ) {
                SettingsChoiceRow(
                    title = stringResource(R.string.settings_media_picker),
                    options = listOf(
                        ChoiceOption(
                            value = MediaPickerMode.IN_APP,
                            label = stringResource(R.string.settings_media_picker_in_app),
                            description = stringResource(R.string.settings_media_picker_in_app_desc),
                        ),
                        ChoiceOption(
                            value = MediaPickerMode.SYSTEM,
                            label = stringResource(R.string.settings_media_picker_system),
                            description = stringResource(R.string.settings_media_picker_system_desc),
                        ),
                    ),
                    selected = settings.mediaPickerMode,
                    onSelect = onMediaPickerModeChanged,
                    hue = SettingsHue.SECONDARY,
                    animationsEnabled = animationsEnabled,
                )
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_security),
                hue = SettingsHue.TERTIARY,
                glyph = SettingsGlyph.LOCK,
            ) {
                ToggleRow(
                    title = stringResource(R.string.settings_app_lock),
                    subtitle = stringResource(R.string.settings_app_lock_desc),
                    checked = settings.appLockEnabled,
                    onCheckedChange = onAppLockChanged,
                    hue = SettingsHue.TERTIARY,
                    animationsEnabled = animationsEnabled,
                )
                Hairline()
                ToggleRow(
                    title = stringResource(R.string.settings_screenshot_protection),
                    subtitle = stringResource(R.string.settings_screenshot_protection_desc),
                    checked = settings.screenshotProtectionEnabled,
                    onCheckedChange = onScreenshotProtectionChanged,
                    hue = SettingsHue.TERTIARY,
                    animationsEnabled = animationsEnabled,
                )
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_ai),
                hue = SettingsHue.PRIMARY,
                glyph = SettingsGlyph.SPARK,
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        aiActions()
                    }
                }
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_notifications),
                hue = SettingsHue.SECONDARY,
                glyph = SettingsGlyph.BELL,
            ) {
                ToggleRow(
                    title = stringResource(R.string.settings_notifications_enabled),
                    subtitle = stringResource(R.string.settings_notifications_desc),
                    checked = settings.notificationsEnabled,
                    onCheckedChange = onNotificationsEnabledChanged,
                    hue = SettingsHue.SECONDARY,
                    animationsEnabled = animationsEnabled,
                )
                Hairline()
                ChevronRow(
                    title = stringResource(R.string.settings_more_notifications),
                    subtitle = stringResource(R.string.settings_more_notifications_desc),
                    onClick = onOpenNotificationDetail,
                    hue = SettingsHue.SECONDARY,
                )
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_backup),
                hue = SettingsHue.TERTIARY,
                glyph = SettingsGlyph.ARCHIVE,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    backupActions()
                }
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_updates),
                hue = SettingsHue.PRIMARY,
                glyph = SettingsGlyph.DOWNLOAD,
            ) {
                ToggleRow(
                    title = stringResource(R.string.settings_auto_check_updates),
                    subtitle = stringResource(R.string.settings_update_note_short),
                    checked = settings.autoCheckForUpdates,
                    onCheckedChange = onAutoCheckForUpdatesChanged,
                    hue = SettingsHue.PRIMARY,
                    animationsEnabled = animationsEnabled,
                )
                Hairline()
                // The channel sits above the manual check: it decides what that
                // button is even asking GitHub for (ADR-079).
                SettingsChoiceRow(
                    title = stringResource(R.string.settings_update_channel),
                    options = listOf(
                        ChoiceOption(
                            value = UpdateChannel.STABLE,
                            label = stringResource(R.string.settings_update_channel_stable),
                            description = stringResource(R.string.settings_update_channel_stable_desc),
                        ),
                        ChoiceOption(
                            value = UpdateChannel.PRERELEASE,
                            label = stringResource(R.string.settings_update_channel_prerelease),
                            description = stringResource(R.string.settings_update_channel_prerelease_desc),
                        ),
                    ),
                    selected = settings.updateChannel,
                    onSelect = onUpdateChannelChanged,
                    hue = SettingsHue.PRIMARY,
                    animationsEnabled = animationsEnabled,
                )
                Hairline()
                SettingsRow {
                    TitleBlock(
                        title = updateStatusText,
                        subtitle = stringResource(R.string.settings_update_install_note),
                    )
                    PillButton(
                        text = stringResource(R.string.settings_check_updates),
                        onClick = onCheckUpdates,
                        enabled = !updateBusy,
                        hue = SettingsHue.PRIMARY,
                        animationsEnabled = animationsEnabled,
                    )
                }
                // The install row arrives when the download finishes, so it
                // unfolds in place instead of shoving the page down at once.
                AnimatedVisibility(
                    visible = updateCanInstall,
                    enter = if (animationsEnabled) {
                        fadeIn(SettingsMotion.enter<Float>()) +
                            expandVertically(animationSpec = SettingsMotion.soft<IntSize>())
                    } else {
                        EnterTransition.None
                    },
                    exit = if (animationsEnabled) {
                        fadeOut(SettingsMotion.exit<Float>()) +
                            shrinkVertically(animationSpec = SettingsMotion.soft<IntSize>())
                    } else {
                        ExitTransition.None
                    },
                ) {
                    Column {
                        Hairline()
                        SettingsRow {
                            TitleBlock(
                                title = stringResource(R.string.settings_update_ready_title),
                                subtitle = stringResource(
                                    R.string.settings_update_ready_body,
                                    updateVersionName,
                                ),
                            )
                            Button(
                                onClick = onInstallUpdate,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_install_update),
                                    fontSize = 15.sp,
                                )
                            }
                        }
                    }
                }
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_diagnostics),
                hue = SettingsHue.TERTIARY,
                glyph = SettingsGlyph.PULSE,
            ) {
                ToggleRow(
                    title = stringResource(R.string.settings_verbose_logging),
                    subtitle = stringResource(R.string.settings_verbose_logging_desc_short),
                    checked = settings.verboseLogging,
                    onCheckedChange = onVerboseLoggingChanged,
                    hue = SettingsHue.TERTIARY,
                    animationsEnabled = animationsEnabled,
                )
                Hairline()
                SettingsRow {
                    Text(
                        text = stringResource(R.string.settings_log_size, formatBytes(logSizeBytes)),
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    logActions()
                }
                // Debug builds only: the entry lives here now that the old home screen
                // (which owned it) is gone. ADR-016 needs the manual index rebuild.
                onOpenDiagnostics?.let { open ->
                    Hairline()
                    ChevronRow(
                        title = stringResource(R.string.settings_open_diagnostics),
                        onClick = open,
                        hue = SettingsHue.TERTIARY,
                    )
                }
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_about),
                hue = SettingsHue.PRIMARY,
                glyph = SettingsGlyph.INFO,
            ) {
                ChevronRow(
                    title = stringResource(R.string.settings_about_version, versionName),
                    onClick = onOpenAbout,
                    hue = SettingsHue.PRIMARY,
                )
                Hairline()
                ChevronRow(
                    title = stringResource(R.string.settings_about_donate),
                    onClick = onOpenDonate,
                    hue = SettingsHue.PRIMARY,
                )
            }
        }
    }

    if (notificationPermissionDenied) {
        AlertDialog(
            onDismissRequest = onDismissNotificationPermissionDenied,
            title = { Text(text = stringResource(R.string.settings_notification_permission_denied_title)) },
            text = { Text(text = stringResource(R.string.settings_notification_permission_denied_body)) },
            confirmButton = {
                TextButton(onClick = onDismissNotificationPermissionDenied) {
                    Text(text = stringResource(R.string.settings_notification_permission_dismiss))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDismissNotificationPermissionDenied()
                        onOpenNotificationSettings()
                    },
                ) {
                    Text(text = stringResource(R.string.settings_open_notification_settings))
                }
            },
        )
    }

    // Shown when the switch was refused: the app lock delegates to the system
    // and a device with no credential at all could never pass its own gate.
    if (appLockUnavailable) {
        AlertDialog(
            onDismissRequest = onDismissAppLockUnavailable,
            title = { Text(text = stringResource(R.string.settings_app_lock_unavailable_title)) },
            text = { Text(text = stringResource(R.string.settings_app_lock_unavailable_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissAppLockUnavailable()
                        onOpenSecuritySettings()
                    },
                ) {
                    Text(text = stringResource(R.string.settings_open_security_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAppLockUnavailable) {
                    Text(text = stringResource(R.string.settings_app_lock_unavailable_dismiss))
                }
            },
        )
    }
}

@Composable
internal fun SettingsHeader(
    onBack: () -> Unit,
    title: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            ChevronIcon(previous = true, tint = MaterialTheme.colorScheme.onSurface)
        }
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun SettingsSection(
    title: String,
    /** Which hue the caption and its icon tile wear. */
    hue: SettingsHue = SettingsHue.PRIMARY,
    /** The line-art glyph in the tile; `null` keeps the caption on its own. */
    glyph: SettingsGlyph? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val role = hue.role()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (glyph != null) {
                Box(
                    modifier = Modifier
                        .size(SECTION_ICON_SIZE)
                        .clip(RoundedCornerShape(SECTION_ICON_RADIUS))
                        .background(role.container),
                    contentAlignment = Alignment.Center,
                ) {
                    SectionGlyph(glyph = glyph, tint = role.base)
                }
            }
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = role.base,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                // Every section is a card resting on the page, and each carries
                // its own hue into the shadow, so the sections read as separate
                // objects instead of as one long white sheet.
                .meteorDepth(
                    level = MeteorDepthLevel.Card,
                    shape = RoundedCornerShape(20.dp),
                    tint = role.base,
                )
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp))
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(20.dp),
                ),
            content = content,
        )
    }
}

@Composable
internal fun Hairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

@Composable
internal fun SettingsRow(
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        content = content,
    )
}

@Composable
private fun RowScope.TitleBlock(
    title: String,
    subtitle: String? = null,
) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        RowLabel(text = title)
        subtitle?.let {
            Text(
                text = it,
                modifier = Modifier.padding(top = 2.dp),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RowLabel(text: String) {
    Text(
        text = text,
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    /** The hue the switch's checked track wears; matches its section. */
    hue: SettingsHue = SettingsHue.PRIMARY,
    animationsEnabled: Boolean = true,
) {
    SettingsRow {
        TitleBlock(title = title, subtitle = subtitle)
        MeteorSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            hue = hue,
            animationsEnabled = animationsEnabled,
        )
    }
}

@Composable
private fun ChevronRow(
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    /** The hue the chevron wears, so the affordance belongs to its section. */
    hue: SettingsHue = SettingsHue.PRIMARY,
) {
    val role = hue.role()
    SettingsRow(onClick = onClick) {
        TitleBlock(title = title, subtitle = subtitle)
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            ChevronIcon(previous = false, tint = role.base)
        }
    }
}

@Composable
private fun MeteorSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    hue: SettingsHue = SettingsHue.PRIMARY,
    animationsEnabled: Boolean = true,
) {
    val role = hue.role()
    // Colour changes use the state() tween: a hue that overshoots reads as a
    // rendering bug (docs/DEVELOPMENT.md §15.2). The thumb's travel is the
    // switch's own spring.
    val track by animateColorAsState(
        targetValue = if (checked) role.base else Color.Transparent,
        animationSpec = if (animationsEnabled) SettingsMotion.state() else snap(),
        label = "settingsSwitchTrack",
    )
    val border by animateColorAsState(
        targetValue = if (checked) role.base else MaterialTheme.colorScheme.outline,
        animationSpec = if (animationsEnabled) SettingsMotion.state() else snap(),
        label = "settingsSwitchBorder",
    )
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = track,
            checkedBorderColor = border,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = track,
            uncheckedBorderColor = border,
        ),
    )
}

/** One option in the popup selection block. */
internal data class ChoiceOption<T>(
    val value: T,
    val label: String,
    val description: String? = null,
)

/**
 * The theme / file-picker row with an anchored dropdown menu (1.7.4).
 *
 * Deliberately not an AlertDialog: the current value and the up/down chevrons
 * stay in place, and the compact menu opens directly under that value, the way
 * the interface-settings screen does.
 */
@Composable
private fun <T> SettingsChoiceRow(
    title: String,
    options: List<ChoiceOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    icon: (@Composable (T) -> Unit)? = null,
    /** The hue of the current value, its chevrons and the selected tick. */
    hue: SettingsHue = SettingsHue.PRIMARY,
    animationsEnabled: Boolean = true,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.value == selected }?.label.orEmpty()
    val role = hue.role()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { expanded = true }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Box(Modifier.weight(1f))
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = true }
                    .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = selectedLabel,
                    fontSize = 14.sp,
                    color = role.base,
                )
                ChevronUpDownIcon(
                    expanded = expanded,
                    tint = role.base,
                    animationsEnabled = animationsEnabled,
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                offset = DpOffset(0.dp, 4.dp),
                modifier = Modifier.widthIn(min = 190.dp),
                // The 1.7.4 menu reused Material's 4dp default, which read as a
                // hard rectangle next to the app's 20–24dp cards. Round it to
                // match the paper surfaces around it.
                shape = RoundedCornerShape(22.dp),
            ) {
                options.forEach { option ->
                    val glyph = icon
                    DropdownMenuItem(
                        // `DropdownMenuItem` hard-codes a bounded ripple and does
                        // not clip, so its press feedback is a rectangle. Clipping
                        // to the same shape the menu uses keeps it inside the panel.
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                        text = {
                            Column {
                                Text(
                                    text = option.label,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                option.description?.let { description ->
                                    Text(
                                        text = description,
                                        modifier = Modifier.padding(top = 2.dp),
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        leadingIcon = if (glyph != null) {
                            { glyph(option.value) }
                        } else {
                            null
                        },
                        trailingIcon = if (selected == option.value) {
                            {
                                Text(
                                    text = "✓",
                                    color = role.base,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            onSelect(option.value)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChevronUpDownIcon(
    expanded: Boolean,
    tint: Color,
    animationsEnabled: Boolean,
) {
    // Rotation is motion, so it takes a spring (bouncy: small and crisp).
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (animationsEnabled) SettingsMotion.bouncy() else snap(),
        label = "settingsChevronRotation",
    )
    Canvas(
        Modifier
            .padding(start = 4.dp)
            .size(16.dp)
            .rotate(rotation),
    ) {
        val stroke = 1.5.dp.toPx()
        val unit = size.width / 16f
        val up = Path().apply {
            moveTo(4f * unit, 6.5f * unit)
            lineTo(8f * unit, 2.5f * unit)
            lineTo(12f * unit, 6.5f * unit)
        }
        val down = Path().apply {
            moveTo(4f * unit, 9.5f * unit)
            lineTo(8f * unit, 13.5f * unit)
            lineTo(12f * unit, 9.5f * unit)
        }
        drawPath(up, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(down, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Small line-art equivalents of the system / light / dark options. */
@Composable
private fun ThemeChoiceGlyph(mode: DarkMode) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val menuSurface = MaterialTheme.colorScheme.surfaceContainer
    Canvas(Modifier.size(20.dp)) {
        val unit = size.width / 20f
        val cx = size.width / 2f
        val cy = size.height / 2f
        when (mode) {
            DarkMode.FOLLOW_SYSTEM -> {
                val stroke = 1.5.dp.toPx()
                drawCircle(
                    color = tint,
                    radius = 5.5f * unit,
                    center = Offset(cx, cy),
                    style = Stroke(width = stroke),
                )
                for (index in 0 until 8) {
                    val angle = Math.toRadians((index * 45).toDouble())
                    drawLine(
                        color = tint,
                        start = Offset(
                            cx + (7f * unit * kotlin.math.cos(angle)).toFloat(),
                            cy + (7f * unit * kotlin.math.sin(angle)).toFloat(),
                        ),
                        end = Offset(
                            cx + (8.8f * unit * kotlin.math.cos(angle)).toFloat(),
                            cy + (8.8f * unit * kotlin.math.sin(angle)).toFloat(),
                        ),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }

            DarkMode.LIGHT -> {
                drawCircle(color = tint, radius = 3.6f * unit, center = Offset(cx, cy))
                val stroke = 1.5.dp.toPx()
                for (index in 0 until 8) {
                    val angle = Math.toRadians((index * 45).toDouble())
                    drawLine(
                        color = tint,
                        start = Offset(
                            cx + (6f * unit * kotlin.math.cos(angle)).toFloat(),
                            cy + (6f * unit * kotlin.math.sin(angle)).toFloat(),
                        ),
                        end = Offset(
                            cx + (8.8f * unit * kotlin.math.cos(angle)).toFloat(),
                            cy + (8.8f * unit * kotlin.math.sin(angle)).toFloat(),
                        ),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }

            DarkMode.DARK -> {
                drawCircle(color = tint, radius = 6.4f * unit, center = Offset(cx, cy))
                drawCircle(
                    color = menuSurface,
                    radius = 5.5f * unit,
                    center = Offset(cx + 3.2f * unit, cy - 2.4f * unit),
                )
            }
        }
    }
}

@Composable
private fun PillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    /** The hue of the label; the outline stays neutral. */
    hue: SettingsHue = SettingsHue.PRIMARY,
    animationsEnabled: Boolean = true,
) {
    val role = hue.role()
    // A disabled pill keeps the label but drops to the muted ink, so it reads as
    // unavailable without losing its place in the row.
    val ink by animateColorAsState(
        targetValue = if (enabled) role.base else MaterialTheme.colorScheme.outline,
        animationSpec = if (animationsEnabled) SettingsMotion.state() else snap(),
        label = "settingsPillInk",
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = ink,
        )
    }
}

@Composable
private fun ChevronIcon(previous: Boolean, tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        val path = Path().apply {
            if (previous) {
                moveTo(15f * unit, 6f * unit)
                lineTo(9f * unit, 12f * unit)
                lineTo(15f * unit, 18f * unit)
            } else {
                moveTo(9f * unit, 6f * unit)
                lineTo(15f * unit, 12f * unit)
                lineTo(9f * unit, 18f * unit)
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Byte counts are units, not prose, so they stay out of string resources. */
private fun formatBytes(bytes: Long): String {
    val locale = java.util.Locale.getDefault()
    return when {
        bytes >= 1024L * 1024L -> String.format(locale, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(locale, "%.1f KB", bytes / 1024.0)
        else -> String.format(locale, "%d B", bytes)
    }
}

// ---------------------------------------------------------------------------
// Colour roles
// ---------------------------------------------------------------------------

/**
 * One of the three hues a section may wear.
 *
 * Every shipped palette gives `primary` / `secondary` / `tertiary` **different
 * hues** (晨雾蓝: blue / teal / terracotta), so a section picks a hue rather than
 * a colour, and the screen never names a palette. A feature module colours with
 * `MaterialTheme.colorScheme` roles only — `:app`'s `Accent` types are off
 * limits (docs/DEVELOPMENT.md §15.1.1, AGENTS §3).
 */
internal enum class SettingsHue { PRIMARY, SECONDARY, TERTIARY }

/**
 * The two scheme colours one hue contributes.
 *
 * [base] tints glyphs, captions and the switch track; [container] is the soft
 * fill behind an icon. Nothing on this page draws text on a container — captions
 * sit on the background — so the pair is all a call site needs.
 */
internal data class SettingsRole(
    val base: Color,
    val container: Color,
)

/** Resolves [hue] against the active scheme; call from a composable. */
@Composable
internal fun SettingsHue.role(): SettingsRole {
    val scheme = MaterialTheme.colorScheme
    return when (this) {
        SettingsHue.PRIMARY -> SettingsRole(
            base = scheme.primary,
            container = scheme.primaryContainer,
        )

        SettingsHue.SECONDARY -> SettingsRole(
            base = scheme.secondary,
            container = scheme.secondaryContainer,
        )

        SettingsHue.TERTIARY -> SettingsRole(
            base = scheme.tertiary,
            container = scheme.tertiaryContainer,
        )
    }
}

// ---------------------------------------------------------------------------
// Motion
// ---------------------------------------------------------------------------

/**
 * Motion specs, **same values** as `:app`'s `ui/theme/MotionTokens.kt`.
 *
 * `MotionTokens` lives in `:app` and `:feature-settings` must not depend on it
 * (docs/DEVELOPMENT.md §15.2, AGENTS §3), so the specs it needs are copied here
 * as constants. When the app-level tokens are retuned, update these too.
 *
 * Springs are for anything that moves or resizes; opacity and colour take the
 * tween specs, because an overshooting colour looks like a rendering bug.
 */
internal object SettingsMotion {

    /** MotionTokens.bouncy(): small and crisp — a chevron turning. */
    fun <T> bouncy(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** MotionTokens.soft(): a large surface — a row unfolding. */
    fun <T> soft(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow,
    )

    /** MotionTokens.state(): an on-screen control changing colour, 200 ms. */
    fun <T> state(): TweenSpec<T> = tween(durationMillis = 200, easing = FastOutSlowInEasing)

    /** MotionTokens.enter(): something appearing, 200 ms. */
    fun <T> enter(): TweenSpec<T> = tween(durationMillis = 200, easing = FastOutSlowInEasing)

    /** MotionTokens.exit(): the matching exit, 150 ms — always shorter. */
    fun <T> exit(): TweenSpec<T> = tween(durationMillis = 150, easing = FastOutLinearInEasing)
}

// ---------------------------------------------------------------------------
// Section glyphs
// ---------------------------------------------------------------------------

/** The line-art glyph a section's icon tile carries. */
internal enum class SettingsGlyph {
    THEME,
    PROFILE,
    MEDIA,
    LOCK,
    SPARK,
    BELL,
    ARCHIVE,
    DOWNLOAD,
    PULSE,
    INFO,
}

/** The icon tile: 28dp, rounded like the cards it sits above. */
private val SECTION_ICON_SIZE = 28.dp
private val SECTION_ICON_RADIUS = 9.dp

/**
 * Draws [glyph] in [tint] on a 24-unit grid.
 *
 * Line art rather than Material icons: `:feature-settings` depends on
 * `compose-material3` only, and these match the chevrons and theme glyphs
 * already drawn here, so the page keeps one hand. Purely decorative — the
 * caption beside the tile is the accessible name, so the canvas adds no
 * semantics node (docs/DEVELOPMENT.md §15.1.3).
 */
@Composable
private fun SectionGlyph(glyph: SettingsGlyph, tint: Color) {
    Canvas(Modifier.size(18.dp)) {
        val unit = size.minDimension / 24f
        val stroke = Stroke(
            width = 1.8f * unit,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(
                color = tint,
                start = point(x1, y1),
                end = point(x2, y2),
                strokeWidth = stroke.width,
                cap = StrokeCap.Round,
            )

        when (glyph) {
            SettingsGlyph.THEME -> {
                drawCircle(
                    color = tint,
                    radius = 4.2f * unit,
                    center = point(12f, 12f),
                    style = stroke,
                )
                for (index in 0 until 8) {
                    val angle = Math.toRadians((index * 45).toDouble())
                    val cos = kotlin.math.cos(angle).toFloat()
                    val sin = kotlin.math.sin(angle).toFloat()
                    line(12f + 7f * cos, 12f + 7f * sin, 12f + 9.4f * cos, 12f + 9.4f * sin)
                }
            }

            SettingsGlyph.PROFILE -> {
                drawCircle(
                    color = tint,
                    radius = 3.6f * unit,
                    center = point(12f, 8.5f),
                    style = stroke,
                )
                val shoulders = Path().apply {
                    moveTo(5f * unit, 19.5f * unit)
                    cubicTo(
                        5f * unit, 15.5f * unit,
                        19f * unit, 15.5f * unit,
                        19f * unit, 19.5f * unit,
                    )
                }
                drawPath(shoulders, tint, style = stroke)
            }

            SettingsGlyph.MEDIA -> {
                val frame = Path().apply {
                    moveTo(4f * unit, 6.5f * unit)
                    lineTo(20f * unit, 6.5f * unit)
                    lineTo(20f * unit, 17.5f * unit)
                    lineTo(4f * unit, 17.5f * unit)
                    close()
                }
                drawPath(frame, tint, style = stroke)
                line(4.8f * unit, 16.6f * unit, 9.5f * unit, 11.8f * unit)
                line(9.5f * unit, 11.8f * unit, 13.4f * unit, 15.2f * unit)
                line(13.4f * unit, 15.2f * unit, 15.6f * unit, 13.2f * unit)
                drawCircle(
                    color = tint,
                    radius = 1.2f * unit,
                    center = point(15.8f, 9.8f),
                )
            }

            SettingsGlyph.LOCK -> {
                val body = Path().apply {
                    moveTo(5.5f * unit, 11f * unit)
                    lineTo(18.5f * unit, 11f * unit)
                    lineTo(18.5f * unit, 19.5f * unit)
                    lineTo(5.5f * unit, 19.5f * unit)
                    close()
                }
                drawPath(body, tint, style = stroke)
                val shackle = Path().apply {
                    moveTo(8.5f * unit, 11f * unit)
                    lineTo(8.5f * unit, 8.2f * unit)
                    cubicTo(
                        8.5f * unit, 4.6f * unit,
                        15.5f * unit, 4.6f * unit,
                        15.5f * unit, 8.2f * unit,
                    )
                    lineTo(15.5f * unit, 11f * unit)
                }
                drawPath(shackle, tint, style = stroke)
            }

            SettingsGlyph.SPARK -> {
                val star = Path().apply {
                    moveTo(12f * unit, 4.5f * unit)
                    lineTo(13.9f * unit, 10.1f * unit)
                    lineTo(19.5f * unit, 12f * unit)
                    lineTo(13.9f * unit, 13.9f * unit)
                    lineTo(12f * unit, 19.5f * unit)
                    lineTo(10.1f * unit, 13.9f * unit)
                    lineTo(4.5f * unit, 12f * unit)
                    lineTo(10.1f * unit, 10.1f * unit)
                    close()
                }
                drawPath(star, tint, style = stroke)
            }

            SettingsGlyph.BELL -> {
                val dome = Path().apply {
                    moveTo(6f * unit, 16.5f * unit)
                    lineTo(6f * unit, 11f * unit)
                    cubicTo(
                        6f * unit, 5.2f * unit,
                        18f * unit, 5.2f * unit,
                        18f * unit, 11f * unit,
                    )
                    lineTo(18f * unit, 16.5f * unit)
                    close()
                }
                drawPath(dome, tint, style = stroke)
                line(10.2f * unit, 19.2f * unit, 13.8f * unit, 19.2f * unit)
            }

            SettingsGlyph.ARCHIVE -> {
                drawRoundRect(
                    color = tint,
                    topLeft = point(4f, 5f),
                    size = Size(16f * unit, 4.5f * unit),
                    cornerRadius = CornerRadius(1.2f * unit, 1.2f * unit),
                    style = stroke,
                )
                val box = Path().apply {
                    moveTo(5.5f * unit, 9.5f * unit)
                    lineTo(5.5f * unit, 19f * unit)
                    lineTo(18.5f * unit, 19f * unit)
                    lineTo(18.5f * unit, 9.5f * unit)
                }
                drawPath(box, tint, style = stroke)
                line(10f * unit, 13f * unit, 14f * unit, 13f * unit)
            }

            SettingsGlyph.DOWNLOAD -> {
                line(12f * unit, 4.5f * unit, 12f * unit, 15f * unit)
                val arrow = Path().apply {
                    moveTo(7.5f * unit, 10.8f * unit)
                    lineTo(12f * unit, 15.4f * unit)
                    lineTo(16.5f * unit, 10.8f * unit)
                }
                drawPath(arrow, tint, style = stroke)
                line(5f * unit, 19.2f * unit, 19f * unit, 19.2f * unit)
            }

            SettingsGlyph.PULSE -> {
                val wave = Path().apply {
                    moveTo(3.5f * unit, 12f * unit)
                    lineTo(7.5f * unit, 12f * unit)
                    lineTo(10f * unit, 6.5f * unit)
                    lineTo(14f * unit, 17.5f * unit)
                    lineTo(16.5f * unit, 12f * unit)
                    lineTo(20.5f * unit, 12f * unit)
                }
                drawPath(wave, tint, style = stroke)
            }

            SettingsGlyph.INFO -> {
                drawCircle(
                    color = tint,
                    radius = 8.5f * unit,
                    center = point(12f, 12f),
                    style = stroke,
                )
                line(12f * unit, 11f * unit, 12f * unit, 16.4f * unit)
                drawCircle(
                    color = tint,
                    radius = 1.05f * unit,
                    center = point(12f, 7.9f),
                )
            }
        }
    }
}
