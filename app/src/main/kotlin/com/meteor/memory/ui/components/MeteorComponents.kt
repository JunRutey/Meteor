package com.meteor.memory.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.core.ui.meteorOpaqueFill
import com.meteor.memory.ui.decor.BackdropVariant
import com.meteor.memory.ui.decor.MeteorBackdrop
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import com.meteor.memory.ui.theme.LocalMeteorHapticFeedback
import com.meteor.memory.ui.theme.MeteorHapticKind
import com.meteor.memory.ui.theme.MotionTokens

/**
 * The shared visual vocabulary every screen is built from.
 *
 * Before this file each screen spelled its own card radius, its own hairline
 * colour and its own empty state, so the app read as a dozen products. These
 * components are the skeleton: a screen composes them and gets the app's
 * surfaces, spacing and motion for free, and a change here re-skins everything.
 *
 * Every component takes its colour from the theme — [MaterialTheme] for the
 * Material roles and [LocalAccents] for category tints — so a palette switch
 * needs no change here.
 */

/** Corner radii, so a card never invents its own. */
object MeteorRadii {
    /** Chips, icon tiles, small inline blocks. */
    val chip: Dp = 12.dp

    /** List rows and inner cards. */
    val card: Dp = 18.dp

    /** Page-level containers and sheets. */
    val sheet: Dp = 26.dp

    /** A pill: the radius is half the height, so it is a full circle. */
    val pill: Dp = 999.dp
}

/** Spacing steps. A screen should not use values between these. */
object MeteorSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
}

/**
 * A page: the decorative backdrop plus the content, with the content's
 * entrance animation.
 *
 * [variant] is normally `BackdropVariant.forKey(route)`, which gives each
 * destination its own composition that stays the same across recompositions
 * and process restarts.
 *
 * The backdrop is drawn *behind* [content] and is not interactive, so it never
 * changes what the screen announces or where its touch targets are.
 */
@Composable
fun MeteorPage(
    variant: BackdropVariant,
    modifier: Modifier = Modifier,
    /** How strongly the backdrop tints the page; 0f turns it off. */
    backdropIntensity: Float = 0.7f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        if (backdropIntensity > 0f) {
            MeteorBackdrop(
                variant = variant,
                intensity = backdropIntensity,
                modifier = Modifier.fillMaxSize(),
            )
        }
        content()
    }
}

/**
 * A surface that holds content: the app's card.
 *
 * [accent] tints the hairline and adds a faint wash of that hue, which is how a
 * list of rows gets its colour without every row inventing a background. Pass
 * `null` for a neutral card.
 *
 * [depth] is the card's rung on the elevation ladder. The default lifts the
 * card off the backdrop; a card *inside* another card passes
 * [MeteorDepthLevel.Flat], because a shadow cast onto the card it already sits
 * on only darkens that card — the nested shadows are exactly what made the
 * birth-date page read as smudged.
 */
@Composable
fun MeteorCard(
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    /** Tints the card with [accent]'s pastel; false keeps it a plain surface. */
    tinted: Boolean = false,
    /** How far the card sits off the page; [MeteorDepthLevel.Flat] for nested tiles. */
    depth: MeteorDepthLevel = MeteorDepthLevel.Card,
    shape: Shape = RoundedCornerShape(MeteorRadii.card),
    contentPadding: Dp = MeteorSpacing.lg,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val wash = if (tinted && accent != null) {
        // Composited over the page rather than painted translucent: the card
        // carries a shadow, and a translucent wash let that shadow show through
        // the middle of the card — the smudge the birth-date page used to have.
        meteorOpaqueFill(accent.container.copy(alpha = 0.55f))
    } else {
        scheme.surface
    }
    val depthTint = accent?.base ?: scheme.primary
    Surface(
        modifier = modifier.meteorDepth(level = depth, shape = shape, tint = depthTint),
        shape = shape,
        color = wash,
        border = BorderStroke(
            width = 1.dp,
            color = accent?.base?.copy(alpha = 0.28f) ?: scheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

/**
 * A section heading: a small accent dot, the title, and an optional trailing
 * action.
 *
 * The dot is what ties a heading to its section's colour; the title itself stays
 * in ink so the hierarchy is not carried by hue alone.
 */
@Composable
fun MeteorSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val dotAccent = accent ?: LocalAccents.current.sky
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotAccent.base),
        )
        Spacer(Modifier.width(MeteorSpacing.sm))
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        trailing?.invoke(this)
    }
}

/**
 * A pill-shaped tag tinted with one accent.
 *
 * [selected] cross-fades to the solid accent, so a filter row animates between
 * states instead of snapping.
 */
@Composable
fun MeteorChip(
    label: String,
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = accent ?: LocalAccents.current.sky
    val haptics = LocalMeteorHapticFeedback.current
    val shape = RoundedCornerShape(MeteorRadii.pill)
    val background by animateColorAsStateCompat(
        targetValue = if (selected) tint.base else tint.container,
        label = "chip-background",
    )
    val foreground by animateColorAsStateCompat(
        targetValue = if (selected) Color.White else tint.onContainer,
        label = "chip-foreground",
    )
    Box(
        modifier = modifier
            // Only the selected chip is lifted: a filter row of ten chips that
            // all cast a shadow is noise, while one lifted chip says "this is
            // the active filter" without spending a colour on it.
            .meteorDepth(
                level = if (selected) MeteorDepthLevel.Control else MeteorDepthLevel.Flat,
                shape = shape,
                tint = tint.base,
            )
            .heightIn(min = 30.dp)
            .clip(shape)
            .background(background)
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        haptics.perform(
                            if (selected) MeteorHapticKind.Toggle else MeteorHapticKind.Tick,
                        )
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = MeteorSpacing.md, vertical = MeteorSpacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = foreground,
        )
    }
}

/**
 * A rounded icon tile: the pastel square every glyph sits in.
 *
 * [accent] decides the hue, which is how a drawer or a settings row gets its
 * colour; the glyph itself is passed as content so this file stays free of
 * icon knowledge.
 */
@Composable
fun MeteorIconTile(
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    size: Dp = 40.dp,
    content: @Composable () -> Unit,
) {
    val tint = accent ?: LocalAccents.current.sky
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        modifier = modifier
            .meteorDepth(level = MeteorDepthLevel.Control, shape = shape, tint = tint.base)
            .size(size)
            .clip(shape)
            .background(tint.container),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * An empty / error / first-run state: an accent-tinted halo, a title, a body
 * and an optional action.
 *
 * [accent] tints the halo so an empty album and a failed search do not look
 * like the same screen.
 */
@Composable
fun MeteorEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = accent ?: LocalAccents.current.sky
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MeteorSpacing.xl, vertical = MeteorSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MeteorSpacing.sm),
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(tint.container, tint.base.copy(alpha = 0f)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(tint.base.copy(alpha = 0.55f)),
            )
        }
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(MeteorSpacing.xs))
            action()
        }
    }
}

/**
 * A horizontal gradient that fades in from the leading edge, used behind
 * headings and at the top of a scrollable page.
 *
 * The colour comes from [accent], so a page header carries the same hue as the
 * section it introduces.
 */
@Composable
fun MeteorHeaderWash(
    accent: Accent? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = accent ?: LocalAccents.current.sky
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    tint.container.copy(alpha = 0.7f),
                    lerp(tint.container, scheme.background, 0.6f).copy(alpha = 0.25f),
                    Color.Transparent,
                ),
            ),
        ),
    ) {
        content()
    }
}

/**
 * Fades and lifts [content] into place when [visible] becomes true.
 *
 * Used for sections that appear after data loads, so a page never pops a whole
 * block in at once. Honours the animation gate: with animations off the content
 * simply appears.
 */
@Composable
fun MeteorReveal(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (animationsEnabled) {
            fadeIn(MotionTokens.enter()) +
                slideInVertically(animationSpec = MotionTokens.enter()) { it / 6 }
        } else {
            EnterTransition.None
        },
        exit = if (animationsEnabled) fadeOut(MotionTokens.exit()) else ExitTransition.None,
    ) {
        content()
    }
}

/**
 * A progress track whose fill glides to its new value.
 *
 * The spring is what makes a value that updates every second (a countdown, a
 * year-progress bar) read as motion rather than as a flicker.
 */
@Composable
fun MeteorProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    height: Dp = 8.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = accent ?: LocalAccents.current.sky
    val animationsEnabled = LocalAnimationsEnabled.current
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (animationsEnabled) MotionTokens.glide() else MotionTokens.state(),
        label = "progress",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(scheme.surfaceContainerHighest),
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .height(height)
                .clip(RoundedCornerShape(height / 2))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(tint.base, lerp(tint.base, tint.container, 0.45f)),
                    ),
                ),
        )
    }
}

/**
 * `animateColorAsState` that collapses to the target value when animations are
 * off, so a chip never waits on a tween the user asked not to see.
 */
@Composable
private fun animateColorAsStateCompat(
    targetValue: Color,
    label: String,
): androidx.compose.runtime.State<Color> {
    val animationsEnabled = LocalAnimationsEnabled.current
    return animateColorAsState(
        targetValue = targetValue,
        animationSpec = if (animationsEnabled) MotionTokens.state() else snap(),
        label = label,
    )
}

/**
 * A soft, rounded, accent-tinted glow behind a selected control.
 *
 * The app's selected state used to lean on the platform elevation shadow,
 * which is a dark rectangle cast by the view's outline: on a pill-shaped tab or
 * a circular mood button its corners show as hard edges, and it is black, so
 * it darkens the page instead of carrying the accent's hue. This replaces it
 * with a blurred copy of the control's own outline in [accent].
 *
 * **A halo is drawn outside the control's bounds, so its edge is the thing to
 * check.** The radial falloff reaches zero at `maxOf(width, height) / 2` from
 * the control's centre, but the expanded outline is a *rectangle*: on a wide
 * control — a 56×28dp tab pill, say — the gradient has already faded out along
 * the short axis while the long axis is still mid-falloff, so what survives is
 * a box whose corners are visibly darker than its edges. Keep the reach small
 * relative to the control's shorter side, or use it only on near-square
 * controls. The home tab bar no longer uses this at all; its selection is a
 * flat [accent] container, which is what the rest of the app's selected states
 * look like.
 *
 * **Why not `Modifier.shadow`.** Two reasons. `shadow` only honours
 * `ambientColor` / `spotColor` from API 28, and this app's `minSdk` is 26, so
 * on older devices a tinted shadow silently degrades to black — exactly the
 * thing being fixed. And `shadow` is tied to elevation, which means a glow can
 * only be as strong as the dp value allows, while [strength] here is an
 * alpha the caller can tune per control.
 *
 * **Why a mask-filter blur rather than stacked translucent rects.** Two
 * blurred draws of the same outline give a falloff (a tight contact halo plus a
 * wide ambient one) that a stack of expanding rectangles approximates only with
 * visible banding. The blur is cheap at these sizes — the shape is a small pill
 * or circle and the mask filter runs once per layer; when [selected] is false
 * the modifier returns the receiver unchanged and draws nothing at all. On API
 * 31+ the blur is GPU-accelerated, and below that Skia does it on the CPU, which
 * is why the two layers are capped at two and the radius stays modest.
 *
 * **Placement.** Put this *before* `clip` / `background` on the control, and do
 * not put the control inside a parent that clips: the glow is drawn outside the
 * control's own bounds on purpose, and a clip in the chain would cut it back to
 * the hard edge this exists to avoid. The control's own background then paints
 * over the centre, leaving only the halo visible.
 *
 * @param accent whose hue the glow takes; only [Accent.base] is used, at low
 *   alpha, so the glow never becomes an opaque patch under text.
 * @param selected whether the control is currently selected; the glow fades in
 *   and out rather than switching.
 * @param shape the control's own outline — pass the same shape it clips to, so
 *   the halo follows its corners.
 * @param radius how far the halo reaches, in dp.
 * @param strength peak alpha of the halo at full selection.
 */
@Composable
fun Modifier.meteorGlow(
    accent: Accent,
    selected: Boolean,
    shape: Shape = CircleShape,
    radius: Dp = 12.dp,
    strength: Float = 0.5f,
): Modifier {
    val animationsEnabled = LocalAnimationsEnabled.current
    // A tween, not a spring: opacity cannot overshoot without reading as a
    // rendering glitch, which is the same rule MotionTokens documents.
    val glow by animateFloatAsState(
        targetValue = if (selected) strength.coerceIn(0f, 1f) else 0f,
        animationSpec = if (animationsEnabled) MotionTokens.state() else snap(),
        label = "glow",
    )
    if (glow <= 0.001f) return this
    return this.drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        val reach = radius.toPx()
        // The halo is the control's own outline, expanded by `reach` and filled
        // with a radial falloff, so its corners stay as round as the control's.
        val glowSize = Size(size.width + reach * 2, size.height + reach * 2)
        val glowOutline = shape.createOutline(glowSize, layoutDirection, this)
        val hue = accent.base
        when (glowOutline) {
            is Outline.Rounded -> drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        hue.copy(alpha = glow * 0.55f),
                        hue.copy(alpha = glow * 0.22f),
                        hue.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = maxOf(glowSize.width, glowSize.height) / 2f,
                ),
                topLeft = Offset(-reach, -reach),
                size = glowSize,
                cornerRadius = glowOutline.roundRect.topLeftCornerRadius,
            )

            is Outline.Generic -> drawPath(
                path = glowOutline.path,
                brush = Brush.radialGradient(
                    colors = listOf(
                        hue.copy(alpha = glow * 0.55f),
                        hue.copy(alpha = glow * 0.22f),
                        hue.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = maxOf(glowSize.width, glowSize.height) / 2f,
                ),
            )

            is Outline.Rectangle -> drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        hue.copy(alpha = glow * 0.55f),
                        hue.copy(alpha = glow * 0.22f),
                        hue.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = maxOf(glowSize.width, glowSize.height) / 2f,
                ),
                topLeft = Offset(-reach, -reach),
                size = glowSize,
            )
        }
    }
}
