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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.ui.decor.BackdropVariant
import com.meteor.memory.ui.decor.MeteorBackdrop
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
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
 */
@Composable
fun MeteorCard(
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    /** Tints the card with [accent]'s pastel; false keeps it a plain surface. */
    tinted: Boolean = false,
    shape: Shape = RoundedCornerShape(MeteorRadii.card),
    contentPadding: Dp = MeteorSpacing.lg,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val wash = if (tinted && accent != null) {
        accent.container.copy(alpha = 0.55f)
    } else {
        scheme.surface
    }
    Surface(
        modifier = modifier,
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
            .heightIn(min = 30.dp)
            .clip(RoundedCornerShape(MeteorRadii.pill))
            .background(background)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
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
