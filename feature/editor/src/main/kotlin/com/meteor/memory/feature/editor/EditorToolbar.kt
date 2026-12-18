package com.meteor.memory.feature.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meteor.memory.core.storage.MediaKind
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth

/*
 * Motion values duplicated rather than imported: `MotionTokens` lives in `:app`
 * and a feature module must not depend on it (docs/DEVELOPMENT.md §15.2). The
 * values match the app-wide scale, so the toolbar moves on the same rhythm as
 * every other control.
 */
private const val STATE_MS = 200

/**
 * Critically damped spring, matching `MotionTokens.glide()`.
 *
 * Used for the values that travel or resize — the selected pill growing in, an
 * icon settling after a tap. Colours stay on a tween: a colour that overshoots
 * reads as a rendering bug (§15.2).
 */
private fun <T> glide(): SpringSpec<T> =
    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

/**
 * The hue a toolbar control is drawn in.
 *
 * The three roles carry three different hues, so a group is recognisable by
 * colour alone — the same rule the rest of the app follows (§15.1). Only roles
 * from `MaterialTheme.colorScheme` are used: `:feature-editor` cannot depend on
 * `:app` (R1), so there is no palette or accent object to read here.
 */
private enum class ToolbarRole { FORMAT, INSERT, ATTACH, VIEW }

/** The `base` colour of a role: icons and text. */
private fun ToolbarRole.tint(scheme: ColorScheme): Color = when (this) {
    ToolbarRole.FORMAT -> scheme.primary
    ToolbarRole.INSERT -> scheme.secondary
    ToolbarRole.ATTACH -> scheme.tertiary
    ToolbarRole.VIEW -> scheme.onSurfaceVariant
}

/** The soft `container` fill of a role: backgrounds behind an active control. */
private fun ToolbarRole.container(scheme: ColorScheme): Color = when (this) {
    ToolbarRole.FORMAT -> scheme.primaryContainer
    ToolbarRole.INSERT -> scheme.secondaryContainer
    ToolbarRole.ATTACH -> scheme.tertiaryContainer
    ToolbarRole.VIEW -> scheme.surfaceVariant
}

/**
 * Formatting bar: what the editor can insert (links, media, bold, colour) plus an
 * optional preview toggle.
 *
 * Everything here **inserts Markdown syntax** into the plain-text field; nothing
 * is hidden while editing (ADR-021, ADR-048). The preview renders the markers.
 *
 * Styled after the design sheet: a white 16dp card with 44dp icon targets.
 * No horizontal scrolling: every action must stay on screen, so the colour
 * palette opens as a second row inside the same card instead of widening the
 * first one.
 */
@Composable
fun EditorToolbar(
    isPreviewing: Boolean,
    onLink: () -> Unit,
    onImage: () -> Unit,
    onTogglePreview: () -> Unit,
    modifier: Modifier = Modifier,
    showPreviewAction: Boolean = true,
    /** False hides the image entry entirely (a host without a media import path). */
    showImageAction: Boolean = true,
    onBold: () -> Unit = {},
    onColor: (String) -> Unit = { },
    colors: List<String> = MarkdownInlineFormat.COLORS,
    /**
     * The format mode currently switched on, if any.
     *
     * ADR-051: the buttons are **toggles**, not one-shot commands, so they have
     * to show what is active. The bold button tints, and the colour button
     * becomes a filled dot in the chosen colour.
     */
    activeFormat: InlineFormat? = null,
    /**
     * Host-supplied media insert, i.e. ADR-052 §5 D's `onPickMedia(kinds)`.
     *
     * Null — the default — keeps the pre-ADR-052 single image button wired to
     * [onImage]: a host that has not adopted the media archive keeps working
     * unchanged (R2). Non-null replaces that one button with **three** insert
     * actions (image / video / audio), each reporting the kinds it wants the
     * host to let the user choose from. The editor never imports anything
     * itself: ownership (`personId` / `_self`) is decided by the host.
     */
    onPickMedia: ((Set<MediaKind>) -> Unit)? = null,
    /** True while an import is running: repeat taps are disabled (ADR-052 §5 D). */
    mediaInserting: Boolean = false,
) {
    var paletteOpen by remember { mutableStateOf(false) }
    var mediaOpen by remember { mutableStateOf(false) }
    // Jumping to preview hides the palette anyway; closing the state keeps the
    // flag from staying "open" behind the preview.
    LaunchedEffect(isPreviewing) {
        if (isPreviewing) {
            paletteOpen = false
            mediaOpen = false
        }
    }

    val bold = activeFormat as? InlineFormat.Bold
    val activeColor = (activeFormat as? InlineFormat.Color)?.hex

    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            // A strip of controls resting on the page: it lifts by the tightest
            // rung, while the writing surface beside it stays flat.
            .meteorDepth(
                level = MeteorDepthLevel.Control,
                shape = shape,
                tint = MaterialTheme.colorScheme.primary,
            )
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val linkLabel = stringResource(R.string.editor_link)
            ToolbarAction(
                label = linkLabel,
                enabled = !isPreviewing,
                onClick = onLink,
                role = ToolbarRole.INSERT,
            ) { LinkIcon(tint = ToolbarRole.INSERT.tint(MaterialTheme.colorScheme)) }

            if (showImageAction) {
                if (onPickMedia == null) {
                    val imageLabel = stringResource(R.string.editor_image)
                    ToolbarAction(
                        label = imageLabel,
                        enabled = !isPreviewing,
                        onClick = onImage,
                        role = ToolbarRole.ATTACH,
                    ) { ImageIcon(tint = ToolbarRole.ATTACH.tint(MaterialTheme.colorScheme)) }
                } else {
                    // Three insert actions do not fit beside link/bold/colour/preview
                    // on a 360dp screen, so they live in a second row of the same
                    // card — the shape the colour palette already established. The
                    // row keeps the toolbar height stable and nothing scrolls away.
                    val insertLabel = stringResource(R.string.editor_insert_media)
                    ToolbarAction(
                        label = insertLabel,
                        enabled = !isPreviewing && !mediaInserting,
                        role = ToolbarRole.ATTACH,
                        // The row is open: the control that owns it stays lit, so
                        // the second row reads as belonging to this button.
                        selected = mediaOpen,
                        onClick = {
                            paletteOpen = false
                            mediaOpen = !mediaOpen
                        },
                    ) { InsertMediaIcon(tint = ToolbarRole.ATTACH.tint(MaterialTheme.colorScheme)) }
                }
            }

            val boldLabel = stringResource(R.string.editor_fmt_bold)
            ToolbarAction(
                label = boldLabel,
                enabled = !isPreviewing,
                onClick = onBold,
                selected = bold != null,
                role = ToolbarRole.FORMAT,
            ) { BoldIcon(tint = ToolbarRole.FORMAT.tint(MaterialTheme.colorScheme)) }

            val colorLabel = stringResource(R.string.editor_fmt_color)
            ToolbarAction(
                label = colorLabel,
                enabled = !isPreviewing,
                onClick = {
                    mediaOpen = false
                    paletteOpen = !paletteOpen
                },
                selected = activeColor != null,
                role = ToolbarRole.FORMAT,
            ) {
                ColorIcon(
                    paletteOpen = paletteOpen,
                    activeColor = activeColor,
                    tint = ToolbarRole.FORMAT.tint(MaterialTheme.colorScheme),
                )
            }

            if (showPreviewAction) {
                val previewLabel = stringResource(
                    if (isPreviewing) R.string.editor_edit else R.string.editor_preview,
                )
                ToolbarAction(
                    label = previewLabel,
                    enabled = true,
                    onClick = onTogglePreview,
                    role = ToolbarRole.VIEW,
                ) {
                    PreviewIcon(
                        isPreviewing = isPreviewing,
                        tint = ToolbarRole.VIEW.tint(MaterialTheme.colorScheme),
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))
        }

        if (onPickMedia != null && mediaOpen && !isPreviewing) {
            MediaInsertRow(
                enabled = !mediaInserting,
                onPick = { kinds ->
                    mediaOpen = false
                    onPickMedia(kinds)
                },
            )
        }

        if (paletteOpen && !isPreviewing && colors.isNotEmpty()) {
            ColorPalette(
                colors = colors,
                activeColor = activeColor,
                onPick = { hex ->
                    paletteOpen = false
                    onColor(hex)
                },
            )
        }
    }
}

/**
 * One row of swatches, drawn inline rather than in a popup so the toolbar keeps
 * its height while open and the palette can never end up off-screen.
 */
@Composable
private fun ColorPalette(
    colors: List<String>,
    activeColor: String?,
    onPick: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        colors.forEach { hex ->
            // A bad hex falls back to the format group's hue rather than a
            // neutral grey: the palette belongs to the colour button.
            val swatch = swatchColor(hex) ?: ToolbarRole.FORMAT.tint(MaterialTheme.colorScheme)
            val label = swatchLabel(hex)
            val active = activeColor != null && activeColor.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(SWATCH_TOUCH)
                    .clickable { onPick(hex) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(SWATCH_DOT)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            // The active swatch gets a heavy ring so "on" is
                            // visible without relying on colour alone.
                            BorderStroke(
                                if (active) ACTIVE_RING else 1.dp,
                                if (active) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                            CircleShape,
                        ),
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

/**
 * Spoken name of a swatch.
 *
 * The palette is a data list, so a colour added there without a string of its
 * own must not crash the toolbar: those fall back to the hex value instead of a
 * hard-coded name or an unresolved id.
 */
@Composable
private fun swatchLabel(hex: String): String {
    val name = when (hex.uppercase()) {
        "#E53935" -> R.string.editor_fmt_color_red
        "#FB8C00" -> R.string.editor_fmt_color_orange
        "#43A047" -> R.string.editor_fmt_color_green
        "#1E88E5" -> R.string.editor_fmt_color_blue
        "#8E24AA" -> R.string.editor_fmt_color_purple
        else -> null
    }
    return if (name != null) {
        stringResource(name)
    } else {
        stringResource(R.string.editor_fmt_color_swatch, hex)
    }
}

/**
 * `#RRGGBB` to a drawable colour, or null when the value is not that shape.
 *
 * Parsed here rather than through `android.graphics.Color` so a bad value only
 * costs a neutral swatch, never a crash while the toolbar composes.
 */
private fun swatchColor(hex: String): Color? {
    val digits = hex.removePrefix("#")
    if (digits.length != 6) return null
    if (digits.any { it.digitToIntOrNull(16) == null }) return null
    return Color(digits.toLong(16) or 0xFF000000L)
}

@Composable
private fun ToolbarAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    selected: Boolean = false,
    role: ToolbarRole = ToolbarRole.FORMAT,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Active state reads through both channels at once: the container fills
    // behind the pill and the glyph goes to the role's base colour, so "on" is
    // never a faint tint of the same hue. Colour stays on a tween; the pill's
    // scale is a spring, because that is the value that travels (§15.2).
    val fill by animateColorAsState(
        targetValue = if (selected) role.container(scheme) else Color.Transparent,
        animationSpec = tween(durationMillis = STATE_MS, easing = FastOutSlowInEasing),
        label = "toolbarActionFill",
    )
    val press by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = glide(),
        label = "toolbarActionLift",
    )
    Box(
        modifier = Modifier
            .size(44.dp)
            // Scale sits outside the clip so the whole pill — corners included —
            // grows together instead of the fill being cut at the unscaled edge.
            .graphicsLayer {
                // A selected action swells by 4%: the toggle has to be visible at
                // a glance, since it changes what typing does (ADR-051).
                scaleX = 1f + 0.04f * press
                scaleY = 1f + 0.04f * press
            }
            .clip(RoundedCornerShape(12.dp))
            .background(fill)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** A bold "B", drawn as two stacked bowls so no font is required. */
@Composable
private fun BoldIcon(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 2.2.dp.toPx()
        val unit = size.width / 24f
        val path = Path().apply {
            moveTo(7.5f * unit, 4.5f * unit)
            lineTo(7.5f * unit, 19.5f * unit)
            moveTo(7.5f * unit, 4.5f * unit)
            lineTo(13.5f * unit, 4.5f * unit)
            cubicTo(
                16.4f * unit, 4.5f * unit,
                18f * unit, 6.1f * unit,
                18f * unit, 8.7f * unit,
            )
            cubicTo(
                18f * unit, 11f * unit,
                16.4f * unit, 12f * unit,
                13.5f * unit, 12f * unit,
            )
            lineTo(7.5f * unit, 12f * unit)
            moveTo(7.5f * unit, 12f * unit)
            lineTo(14.4f * unit, 12f * unit)
            cubicTo(
                17.4f * unit, 12f * unit,
                19f * unit, 13.6f * unit,
                19f * unit, 15.8f * unit,
            )
            cubicTo(
                19f * unit, 18f * unit,
                17.4f * unit, 19.5f * unit,
                14.4f * unit, 19.5f * unit,
            )
            lineTo(7.5f * unit, 19.5f * unit)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * An "A" with a colour bar underneath: the glyph says "text", the bar says
 * "colour". While a colour mode is on the bar becomes a filled dot **in that
 * colour**, so the active format is readable at a glance (ADR-051).
 */
@Composable
private fun ColorIcon(paletteOpen: Boolean, activeColor: String?, tint: Color) {
    val selected = activeColor != null
    val markColor = activeColor?.let(::swatchColor) ?: tint

    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        val glyph = Path().apply {
            moveTo(6f * unit, 15.5f * unit)
            lineTo(12f * unit, 5f * unit)
            lineTo(18f * unit, 15.5f * unit)
            moveTo(8.6f * unit, 12f * unit)
            lineTo(15.4f * unit, 12f * unit)
        }
        drawPath(
            path = glyph,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        if (paletteOpen || selected) {
            // Filled dot: either the palette is open, or a colour is active.
            drawCircle(
                color = markColor,
                radius = 2.6f * unit,
                center = Offset(12f * unit, 19f * unit),
            )
        } else {
            val bar = Path().apply {
                moveTo(7f * unit, 19f * unit)
                lineTo(17f * unit, 19f * unit)
            }
            drawPath(
                path = bar,
                color = tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun LinkIcon(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        val path = Path().apply {
            moveTo(10f * unit, 14f * unit)
            cubicTo(
                11.6f * unit, 15.6f * unit,
                14.2f * unit, 15.6f * unit,
                15.7f * unit, 14f * unit,
            )
            lineTo(18.7f * unit, 11f * unit)
            cubicTo(
                20.2f * unit, 9.4f * unit,
                20.2f * unit, 6.9f * unit,
                18.7f * unit, 5.3f * unit,
            )
            cubicTo(
                17.1f * unit, 3.7f * unit,
                14.6f * unit, 3.7f * unit,
                13f * unit, 5.3f * unit,
            )
            lineTo(12f * unit, 6.3f * unit)
            moveTo(14f * unit, 10f * unit)
            cubicTo(
                12.4f * unit, 8.4f * unit,
                9.8f * unit, 8.4f * unit,
                8.3f * unit, 10f * unit,
            )
            lineTo(5.3f * unit, 13f * unit)
            cubicTo(
                3.7f * unit, 14.6f * unit,
                3.7f * unit, 17.1f * unit,
                5.3f * unit, 18.7f * unit,
            )
            cubicTo(
                6.9f * unit, 20.2f * unit,
                9.4f * unit, 20.2f * unit,
                11f * unit, 18.7f * unit,
            )
            lineTo(12f * unit, 17.7f * unit)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun ImageIcon(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(3f * unit, 4f * unit),
            size = Size(18f * unit, 16f * unit),
            cornerRadius = CornerRadius(3f * unit),
            style = Stroke(width = stroke),
        )
        drawCircle(
            color = tint,
            radius = 1.6f * unit,
            center = Offset(9f * unit, 10f * unit),
            style = Stroke(width = stroke),
        )
        val path = Path().apply {
            moveTo(4f * unit, 18f * unit)
            lineTo(9f * unit, 13f * unit)
            lineTo(13f * unit, 17f * unit)
            lineTo(16f * unit, 14f * unit)
            lineTo(20f * unit, 18f * unit)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun PreviewIcon(isPreviewing: Boolean, tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        if (isPreviewing) {
            // Pencil: "back to editing".
            val path = Path().apply {
                moveTo(4f * unit, 20f * unit)
                lineTo(4.8f * unit, 15.6f * unit)
                lineTo(15.6f * unit, 4.8f * unit)
                lineTo(19.2f * unit, 8.4f * unit)
                lineTo(8.4f * unit, 19.2f * unit)
                close()
                moveTo(13.6f * unit, 6.8f * unit)
                lineTo(17.2f * unit, 10.4f * unit)
            }
            drawPath(
                path = path,
                color = tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        } else {
            val eye = Path().apply {
                moveTo(2.5f * unit, 12f * unit)
                cubicTo(
                    5f * unit, 7.5f * unit,
                    8.3f * unit, 5.5f * unit,
                    12f * unit, 5.5f * unit,
                )
                cubicTo(
                    15.7f * unit, 5.5f * unit,
                    19f * unit, 7.5f * unit,
                    21.5f * unit, 12f * unit,
                )
                cubicTo(
                    19f * unit, 16.5f * unit,
                    15.7f * unit, 18.5f * unit,
                    12f * unit, 18.5f * unit,
                )
                cubicTo(
                    8.3f * unit, 18.5f * unit,
                    5f * unit, 16.5f * unit,
                    2.5f * unit, 12f * unit,
                )
                close()
            }
            drawPath(path = eye, color = tint, style = Stroke(width = stroke))
            drawCircle(
                color = tint,
                radius = 2.6f * unit,
                center = Offset(12f * unit, 12f * unit),
                style = Stroke(width = stroke),
            )
        }
    }
}

/**
 * The three insert actions of ADR-052 §5 D, as a second row inside the same card.
 *
 * Each one reports **the kinds it wants the user to choose from**; the host opens
 * the picker, imports, and appends the Markdown. Keeping this row inside the card
 * (rather than a popup) means it cannot end up off-screen and the toolbar height
 * never jumps while the user is aiming at a button.
 */
@Composable
private fun MediaInsertRow(
    enabled: Boolean,
    onPick: (Set<MediaKind>) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MediaInsertAction(
            label = stringResource(R.string.editor_insert_image),
            enabled = enabled,
            onClick = { onPick(setOf(MediaKind.IMAGE)) },
        ) { tint -> ImageIcon(tint = tint) }

        MediaInsertAction(
            label = stringResource(R.string.editor_insert_video),
            enabled = enabled,
            onClick = { onPick(setOf(MediaKind.VIDEO)) },
        ) { tint -> VideoIcon(tint = tint) }

        MediaInsertAction(
            label = stringResource(R.string.editor_insert_audio),
            enabled = enabled,
            onClick = { onPick(setOf(MediaKind.AUDIO)) },
        ) { tint -> AudioIcon(tint = tint) }

        Spacer(modifier = Modifier.weight(1f))
    }
}

/**
 * A labelled insert chip: same 44dp target, but with the word next to the glyph.
 *
 * The chip hands its resolved tint to the glyph, so a disabled chip greys out
 * icon and word together instead of pairing a coloured icon with a grey label.
 */
@Composable
private fun MediaInsertAction(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // Attachment group: tertiary base for the label, tertiary container for the
    // chip's fill — the same hue the toolbar's insert entry uses, so the row
    // reads as belonging to it.
    val tint = if (enabled) {
        ToolbarRole.ATTACH.tint(scheme)
    } else {
        scheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ToolbarRole.ATTACH.container(scheme))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        content(tint)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
        )
    }
}

/**
 * A "＋" over a small frame: "insert media", opening the second row.
 *
 * `Icons.Default` is not on `:feature-editor`'s dependency list (the module draws
 * its own glyphs), so this is drawn like every other toolbar icon.
 */
@Composable
private fun InsertMediaIcon(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(3f * unit, 5f * unit),
            size = Size(12f * unit, 12f * unit),
            cornerRadius = CornerRadius(2.5f * unit),
            style = Stroke(width = stroke),
        )
        val plus = Path().apply {
            moveTo(18f * unit, 13f * unit)
            lineTo(18f * unit, 21f * unit)
            moveTo(14f * unit, 17f * unit)
            lineTo(22f * unit, 17f * unit)
        }
        drawPath(
            path = plus,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/** A rounded rectangle with a play triangle: "video". */
@Composable
private fun VideoIcon(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.6.dp.toPx()
        val unit = size.width / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(2f * unit, 5f * unit),
            size = Size(20f * unit, 14f * unit),
            cornerRadius = CornerRadius(3f * unit),
            style = Stroke(width = stroke),
        )
        val triangle = Path().apply {
            moveTo(10f * unit, 9f * unit)
            lineTo(15.5f * unit, 12f * unit)
            lineTo(10f * unit, 15f * unit)
            close()
        }
        drawPath(path = triangle, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
    }
}

/** Two stacked note bars with a dot: "audio". */
@Composable
private fun AudioIcon(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.6.dp.toPx()
        val unit = size.width / 24f
        val notes = Path().apply {
            moveTo(10f * unit, 16f * unit)
            lineTo(10f * unit, 6f * unit)
            lineTo(18f * unit, 4.5f * unit)
            lineTo(18f * unit, 14f * unit)
        }
        drawPath(path = notes, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawCircle(color = tint, radius = 2.4f * unit, center = Offset(7.6f * unit, 16.4f * unit))
        drawCircle(color = tint, radius = 2.4f * unit, center = Offset(15.6f * unit, 14.6f * unit))
    }
}

/** Small dot, but a full-size tap target: 5 swatches fit a 360dp-wide toolbar. */
private val SWATCH_TOUCH = 44.dp
private val SWATCH_DOT = 26.dp
private val ACTIVE_RING = 2.5.dp
