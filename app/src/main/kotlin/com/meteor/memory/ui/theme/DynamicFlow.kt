package com.meteor.memory.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

/**
 * 动态流光: the palette's hues drift instead of sitting still.
 *
 * The mechanism is a hue rotation applied to every role of the active palette.
 * Two properties make it safe to run over the whole theme:
 *
 * 1. **Luminance is preserved exactly.** Relative luminance is what decides
 *    contrast, so a colour rotated to a new hue and then walked back to its
 *    original luminance keeps every contrast ratio the palette was solved for.
 *    A plain HSL hue rotation would not: yellow and blue at the same saturation
 *    and lightness differ a lot in luminance, so the guarantees in
 *    [MeteorPalette] would quietly stop holding.
 * 2. **Achromatic roles do not move.** White, greys and the near-black
 *    surfaces have no hue to rotate, so pages, cards and ink stay put and only
 *    the accents travel. A drifting background would be unreadable.
 *
 * The rotation is quantised to [FLOW_STEP_DEGREES] rather than applied every
 * frame: the theme feeds every composable in the app, so a new value on every
 * frame would recompose the whole tree at 60 Hz. At one step per quarter second
 * the drift still reads as continuous motion.
 */
object DynamicFlow {

    /** One full trip through the hue wheel. Slow enough to read as ambience. */
    const val CYCLE_MILLIS = 40_000

    /**
     * Degrees between two recompositions. 2.25° on a 40 s cycle is one update
     * every 250 ms, which is smooth to the eye and cheap for the composition.
     */
    const val FLOW_STEP_DEGREES = 2.25f
}

/**
 * The current hue offset in degrees, or 0f when flow is off.
 *
 * Stops with the lifecycle and with the animation gate, so a backgrounded app
 * spends nothing on it — the same rule the decorative backdrops follow.
 */
@Composable
fun rememberFlowShift(enabled: Boolean, animationsEnabled: Boolean): Float {
    val lifecycleOwner = LocalLifecycleOwner.current
    var started by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> started = true
                Lifecycle.Event.ON_STOP -> started = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose {
            lifecycle.removeObserver(observer)
            started = false
        }
    }

    if (!enabled || !animationsEnabled || !started) return 0f

    val transition = rememberInfiniteTransition(label = "flow")
    val raw by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = DynamicFlow.CYCLE_MILLIS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "flow-hue",
    )
    // Quantise so the value only changes when the step is crossed; without this
    // every frame would hand the theme a new scheme.
    return remember(raw) {
        (raw / DynamicFlow.FLOW_STEP_DEGREES).toInt() * DynamicFlow.FLOW_STEP_DEGREES
    }
}

/**
 * Rotates [this] hue by [degrees] while keeping its relative luminance.
 *
 * Returns the receiver unchanged for a neutral colour (nothing to rotate) and
 * for a zero shift, so an idle theme costs no allocations.
 */
fun Color.rotateHueKeepingLuminance(degrees: Float): Color {
    if (degrees == 0f) return this
    val argb = toArgb()
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(argb, hsl)
    // Saturation ~0 means the colour is a grey: white surfaces, hairlines and
    // ink all land here, and leaving them alone is what keeps pages readable.
    if (hsl[1] < NEUTRAL_SATURATION) return this

    val targetLuminance = ColorUtils.calculateLuminance(argb)
    hsl[0] = ((hsl[0] + degrees) % 360f + 360f) % 360f

    // Luminance rises monotonically with lightness at a fixed hue and
    // saturation, so a bisection finds the lightness that restores it.
    var low = 0f
    var high = 1f
    var candidate = ColorUtils.HSLToColor(hsl)
    repeat(BISECTION_STEPS) {
        val mid = (low + high) / 2f
        hsl[2] = mid
        candidate = ColorUtils.HSLToColor(hsl)
        if (ColorUtils.calculateLuminance(candidate) < targetLuminance) {
            low = mid
        } else {
            high = mid
        }
    }
    hsl[2] = (low + high) / 2f
    candidate = ColorUtils.HSLToColor(hsl)
    // Round-tripping through 8-bit channels can land a hair off; the error is
    // far below what a contrast check can see, so it is accepted rather than
    // iterated further.
    return Color(candidate).copy(alpha = alpha)
}

/** Below this saturation a colour counts as neutral and is left alone. */
private const val NEUTRAL_SATURATION = 0.06f

/** 12 bisection steps resolve lightness to ~0.0002, well under 8-bit precision. */
private const val BISECTION_STEPS = 12

/** Applies [shift] to every role of the scheme. */
fun ColorScheme.rotateHues(shift: Float): ColorScheme = if (shift == 0f) {
    this
} else {
    copy(
        primary = primary.rotateHueKeepingLuminance(shift),
        onPrimary = onPrimary.rotateHueKeepingLuminance(shift),
        primaryContainer = primaryContainer.rotateHueKeepingLuminance(shift),
        onPrimaryContainer = onPrimaryContainer.rotateHueKeepingLuminance(shift),
        secondary = secondary.rotateHueKeepingLuminance(shift),
        onSecondary = onSecondary.rotateHueKeepingLuminance(shift),
        secondaryContainer = secondaryContainer.rotateHueKeepingLuminance(shift),
        onSecondaryContainer = onSecondaryContainer.rotateHueKeepingLuminance(shift),
        tertiary = tertiary.rotateHueKeepingLuminance(shift),
        onTertiary = onTertiary.rotateHueKeepingLuminance(shift),
        tertiaryContainer = tertiaryContainer.rotateHueKeepingLuminance(shift),
        onTertiaryContainer = onTertiaryContainer.rotateHueKeepingLuminance(shift),
        error = error.rotateHueKeepingLuminance(shift),
        onError = onError.rotateHueKeepingLuminance(shift),
        errorContainer = errorContainer.rotateHueKeepingLuminance(shift),
        onErrorContainer = onErrorContainer.rotateHueKeepingLuminance(shift),
        outline = outline.rotateHueKeepingLuminance(shift),
        outlineVariant = outlineVariant.rotateHueKeepingLuminance(shift),
    )
}

/** Applies [shift] to the palette's accent roles. */
fun MeteorAccents.rotateHues(shift: Float): MeteorAccents = if (shift == 0f) {
    this
} else {
    MeteorAccents(
        sky = sky.rotate(shift),
        teal = teal.rotate(shift),
        sage = sage.rotate(shift),
        amber = amber.rotate(shift),
        coral = coral.rotate(shift),
        iris = iris.rotate(shift),
    )
}

private fun Accent.rotate(shift: Float) = Accent(
    base = base.rotateHueKeepingLuminance(shift),
    container = container.rotateHueKeepingLuminance(shift),
    onContainer = onContainer.rotateHueKeepingLuminance(shift),
)

/** True when [shift] would actually change anything. */
internal fun flowIsActive(shift: Float): Boolean = abs(shift) > 0f
