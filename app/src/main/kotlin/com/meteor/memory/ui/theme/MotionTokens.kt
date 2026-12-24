package com.meteor.memory.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * One place for every motion value in the app.
 *
 * Before this existed the same "fade a panel in" idea was spelled with ten
 * different hardcoded durations (90/100/120/140/150/160/170/180/190/200ms) and
 * two different exit easings, so panels of the same kind moved at visibly
 * different speeds depending on which screen you were on.
 *
 * The durations follow the Material 3 duration scale; the semantic helpers
 * ([enter], [exit], [pageIn], …) are what call sites should use, so a future
 * retune only has to touch this file.
 */
object MotionTokens {

    // --- durations (ms), M3 scale -------------------------------------------
    const val Short2 = 100
    const val Short3 = 150
    const val Short4 = 200
    const val Medium1 = 250
    const val Medium2 = 300
    const val Medium3 = 350

    // --- ambient loops (ms) -------------------------------------------------
    /** One front mood stays readable before the stacked day-cell carousel advances. */
    const val MoodCarouselMillis = 2_800L

    // --- easings ------------------------------------------------------------
    /** In-place state change: symmetric, no overshoot. */
    val Standard: Easing = FastOutSlowInEasing

    /** Element arriving on screen: starts fast, settles. */
    val Decelerate: Easing = FastOutSlowInEasing

    /** Element leaving: starts slow, accelerates out. */
    val Accelerate: Easing = FastOutLinearInEasing

    /** Emphasised page entrance, slightly longer than a panel. */
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    // --- semantic specs -----------------------------------------------------

    /** Small panel / chip / overlay appearing. */
    fun <T> enter(): TweenSpec<T> =
        tween(durationMillis = Short4, easing = Decelerate)

    /** The matching exit; always shorter than [enter]. */
    fun <T> exit(): TweenSpec<T> =
        tween(durationMillis = Short3, easing = Accelerate)

    /**
     * Whole-screen push/pop.
     *
     * [delayMillis] lets a page wait for the outgoing one to finish leaving.
     * Pages sit on the shared aurora without an opaque backing of their own, so
     * two of them fading at the same time would show through each other; a
     * fade-through therefore enters with `delayMillis = Short4`, the length of
     * [pageOut]. The same tween is seeked by predictive back, so the delay also
     * keeps the parent invisible until the outgoing page has faded away.
     */
    fun <T> pageIn(delayMillis: Int = 0): TweenSpec<T> =
        tween(
            durationMillis = Medium3,
            delayMillis = delayMillis,
            easing = EmphasizedDecelerate,
        )

    /** Whole-screen exit; equal to the enter delay a fade-through waits for. */
    fun <T> pageOut(): TweenSpec<T> =
        tween(durationMillis = Short4, easing = Accelerate)

    /** Lateral slide used by settings detail pages. */
    fun <T> slide(): TweenSpec<T> =
        tween(durationMillis = Medium2, easing = EmphasizedDecelerate)

    /** Height/colour/offset change of a widget that stays on screen. */
    fun <T> state(): TweenSpec<T> =
        tween(durationMillis = Short4, easing = Standard)

    /** List item insertion / removal / move. */
    fun <T> item(): TweenSpec<T> =
        tween(durationMillis = Medium1, easing = Decelerate)

    // --- springs ------------------------------------------------------------
    //
    // Tween specs are the right shape for opacity and colour: those cannot
    // overshoot without looking like a rendering bug. Anything that *moves* or
    // *resizes* reads as more physical with a spring, because the settle is
    // what tells the eye the element has mass. The three specs below are the
    // whole vocabulary — no call site should build its own.

    /**
     * Small, snappy: a chip, a checkbox, an icon that reacts to a tap.
     *
     * High stiffness with a touch of bounce, so it settles in roughly 200 ms
     * and never rings.
     */
    fun <T> bouncy(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)

    /**
     * The default for a value that travels: a pill indicator, a progress
     * fill, a card that lifts.
     *
     * Critically damped on purpose — a diary's chrome should glide, not wobble.
     */
    fun <T> glide(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    /**
     * Large surfaces: a bottom sheet, a full-width card, a page-level
     * container. Softer and slower than [glide] so a big move does not snap.
     */
    fun <T> soft(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
}
