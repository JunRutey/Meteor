package com.meteor.memory.ui.decor

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Decorative backdrops for the app: soft colour fields, geometric shapes and
 * function curves drawn behind content.
 *
 * Three rules hold everywhere in this file:
 *
 * 1. **Decoration never carries meaning.** Nothing here is a control, a label
 *    or a state indicator, so nothing here gets a semantics node — a screen can
 *    add a backdrop without changing what TalkBack announces.
 * 2. **Colour comes from [LocalAccents].** That palette is resolved from the
 *    active scheme, so a backdrop follows Material You as well as the
 *    hand-tuned theme and never has to branch on `LocalDynamicColorEnabled`.
 * 3. **Every pixel is tinted, never opaque.** Fills stay at low alpha so text
 *    contrast on top of a backdrop is decided by the surface, not by the
 *    decoration.
 *
 * Infinite motion is gated twice: [LocalAnimationsEnabled] (the user's own
 * switch) and the lifecycle, so a backdrop that is off screen or in the
 * background costs nothing.
 */
@Composable
fun MeteorBackdrop(
    variant: BackdropVariant,
    modifier: Modifier = Modifier,
    /** 0f = no tint at all, 1f = the designed strength. */
    intensity: Float = 1f,
    /** Seed for the scattered variants; same seed means same layout. */
    seed: Int = 7,
) {
    val accents = LocalAccents.current
    // The shower keeps its own clock — it has to spawn at random intervals
    // rather than loop — so it skips the shared phase entirely, which also
    // means it never composes an infinite transition it would not use.
    if (variant == BackdropVariant.Meteor) {
        val shower = rememberMeteorShower(seed)
        Canvas(modifier) { drawMeteorShower(accents.all, shower, intensity) }
        return
    }
    val phase by rememberDecorPhase(variant.cycleMillis)
    Canvas(modifier) {
        when (variant) {
            BackdropVariant.Aurora -> drawAurora(accents.all, phase, intensity)
            BackdropVariant.Curves -> drawCurves(accents.all, phase, intensity)
            BackdropVariant.Geometry -> drawGeometry(accents.all, phase, intensity, seed)
            BackdropVariant.Orbit -> drawOrbit(accents.all, phase, intensity)
            BackdropVariant.Bloom -> drawBloom(accents.all, phase, intensity)
            // Drawn above, on its own clock; listed so the `when` stays total.
            BackdropVariant.Meteor -> Unit
        }
    }
}

/** The compositions [MeteorBackdrop] can draw, and how long one cycle takes. */
enum class BackdropVariant(val cycleMillis: Int) {
    /** Three slowly drifting soft colour blobs. */
    Aurora(26_000),

    /** Overlapping function curves, each moving at its own rate. */
    Curves(22_000),

    /** A scattered field of geometric shapes, slowly rotating. */
    Geometry(30_000),

    /** Concentric rings with orbiting dots. */
    Orbit(24_000),

    /** A centred soft burst with slowly turning rays. */
    Bloom(28_000),

    /**
     * Sparse shooting stars: one soft head, one fading tail, one random accent
     * each, appearing at random intervals and random places.
     *
     * Unlike the other variants this does not loop a fixed cycle: it runs on
     * [MeteorShowerState]'s own clock and spawns a new star every 2–6 s, so
     * [cycleMillis] is only a nominal spacing kept for the enum's shape.
     */
    Meteor(20_000),
    ;

    companion object {
        /**
         * Picks a variant from a stable key, so a screen always gets the same
         * composition across recompositions and process restarts.
         */
        fun forKey(key: String): BackdropVariant {
            val variants = entries
            val hash = key.fold(0) { acc, char -> acc * 31 + char.code }
            return variants[((hash % variants.size) + variants.size) % variants.size]
        }
    }
}

/**
 * A curve a [BackdropVariant.Curves] backdrop can draw, in normalised space:
 * both axes run from -1f to 1f, so one definition fits any canvas size.
 *
 * Each curve takes a [phase] in radians, which is what makes the whole figure
 * travel rather than merely redraw.
 */
@Immutable
sealed interface FunctionCurve {

    /** Point at parameter [t] (0f..1f) for the given [phase]. */
    fun point(t: Float, phase: Float): Offset

    /** `y = sin(kx + phase)`: the plain wave. */
    data object Sine : FunctionCurve {
        override fun point(t: Float, phase: Float): Offset {
            val x = t * 2f - 1f
            return Offset(x, sin((x * 3f + phase) * PI.toFloat()) * 0.42f)
        }
    }

    /** `y = e^(-kx) · sin(… + phase)`: a wave that fades out, like a ripple. */
    data object Damped : FunctionCurve {
        override fun point(t: Float, phase: Float): Offset {
            val x = t * 2f - 1f
            val decay = exp(-2.2f * (x + 1f))
            return Offset(x, sin((x * 7f + phase * 2f) * PI.toFloat()) * 0.7f * decay)
        }
    }

    /** `r = cos(nθ)`: a rose curve, which closes on itself. */
    data object Rose : FunctionCurve {
        override fun point(t: Float, phase: Float): Offset {
            val angle = t * 2f * PI.toFloat() * 2f + phase
            val radius = 0.78f * cos(3f * (angle - phase))
            return Offset(cos(angle) * radius, sin(angle) * radius)
        }
    }

    /** `x = sin(at + δ), y = sin(bt)`: the classic Lissajous figure. */
    data object Lissajous : FunctionCurve {
        override fun point(t: Float, phase: Float): Offset {
            val angle = t * 2f * PI.toFloat()
            return Offset(
                x = sin(3f * angle + phase) * 0.74f,
                y = sin(2f * angle) * 0.56f,
            )
        }
    }

    /** `r = aθ`: an Archimedean spiral that keeps its distance between turns. */
    data object Spiral : FunctionCurve {
        override fun point(t: Float, phase: Float): Offset {
            val angle = t * 2f * PI.toFloat() * 2.5f + phase
            val radius = 0.84f * t
            return Offset(cos(angle) * radius, sin(angle) * radius)
        }
    }

    /** A closed petal built from two mirrored arcs; reads as a leaf. */
    data object Petal : FunctionCurve {
        override fun point(t: Float, phase: Float): Offset {
            val angle = t * 2f * PI.toFloat() + phase * 0.5f
            val radius = 0.8f * sin(2f * angle).let { it * it }
            return Offset(cos(angle) * radius, sin(angle) * radius)
        }
    }
}

/** Shapes [BackdropVariant.Geometry] scatters. */
private enum class GeoShape { Disc, Ring, Triangle, RoundedSquare, Diamond, Hexagon, Arc, Plus }

/**
 * Whether decoration is allowed to move right now: the user's own switch and
 * the lifecycle both have to agree.
 *
 * A plain boolean rather than the lifecycle's state flow: a backdrop only
 * needs to know "should I be running", and collecting the flow would
 * recompose the whole screen on every lifecycle transition.
 */
@Composable
private fun rememberDecorRunning(): Boolean {
    val animationsEnabled = LocalAnimationsEnabled.current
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
    return animationsEnabled && started
}

/**
 * The phase that drives every backdrop animation.
 *
 * Returns a frozen 0f when the user has turned animations off, or when the
 * lifecycle is not at least STARTED — which is what stops a backdrop from
 * animating behind a locked screen or in the background. The infinite
 * transition itself is only *composed* while running, so a stopped backdrop
 * has no animation clock at all.
 */
@Composable
private fun rememberDecorPhase(cycleMillis: Int): State<Float> {
    // Returning early *before* the transition is composed is what removes the
    // animation clock entirely while the backdrop is stopped.
    val frozen = remember { mutableFloatStateOf(0f) }
    if (!rememberDecorRunning()) return frozen

    val transition = rememberInfiniteTransition(label = "decor")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "decor-phase",
    )
}

// --- variant painters -------------------------------------------------------

private fun DrawScope.drawAurora(accents: List<Accent>, phase: Float, intensity: Float) {
    val w = size.width
    val h = size.height
    val blobs = listOf(
        Triple(accents[0], Offset(0.18f, 0.14f), 0.62f),
        Triple(accents[1], Offset(0.84f, 0.34f), 0.54f),
        Triple(accents[4], Offset(0.52f, 0.9f), 0.6f),
    )
    blobs.forEachIndexed { index, (accent, anchor, radiusFactor) ->
        // Each blob drifts on its own circle so the field never repeats
        // visibly inside one cycle.
        val drift = phase + index * 2.1f
        val center = Offset(
            x = (anchor.x + cos(drift) * 0.07f) * w,
            y = (anchor.y + sin(drift * 1.3f) * 0.06f) * h,
        )
        val radius = radiusFactor * maxOf(w, h)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.base.copy(alpha = 0.2f * intensity),
                    accent.container.copy(alpha = 0.12f * intensity),
                    accent.base.copy(alpha = 0f),
                ),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
}

private fun DrawScope.drawCurves(accents: List<Accent>, phase: Float, intensity: Float) {
    val curves = listOf(
        FunctionCurve.Sine to accents[0],
        FunctionCurve.Damped to accents[1],
        FunctionCurve.Lissajous to accents[5],
    )
    curves.forEachIndexed { index, (curve, accent) ->
        val scale = minOf(size.width, size.height) * 0.5f
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val path = Path()
        val steps = 96
        // Each curve advances at its own multiple of the shared phase, which
        // is what keeps the three from moving like a single rigid figure.
        val localPhase = phase * (0.6f + index * 0.45f)
        for (step in 0..steps) {
            val point = curve.point(step / steps.toFloat(), localPhase)
            val x = center.x + point.x * size.width * 0.5f
            val y = center.y + point.y * scale
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    accent.base.copy(alpha = 0f),
                    accent.base.copy(alpha = 0.34f * intensity),
                    accent.container.copy(alpha = 0.3f * intensity),
                    accent.base.copy(alpha = 0f),
                ),
                startX = 0f,
                endX = size.width,
            ),
            style = Stroke(
                width = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

private fun DrawScope.drawGeometry(
    accents: List<Accent>,
    phase: Float,
    intensity: Float,
    seed: Int,
) {
    val random = Random(seed)
    val minSide = minOf(size.width, size.height)
    repeat(14) { index ->
        val accent = accents[index % accents.size]
        val shape = GeoShape.entries[random.nextInt(GeoShape.entries.size)]
        val baseX = random.nextFloat() * size.width
        val baseY = random.nextFloat() * size.height
        val radius = minSide * (0.035f + random.nextFloat() * 0.075f)
        val spin = (random.nextFloat() - 0.5f) * 2f
        val offsetPhase = random.nextFloat() * 2f * PI.toFloat()

        val center = Offset(
            x = baseX + cos(phase + offsetPhase) * radius * 0.35f,
            y = baseY + sin(phase * 1.2f + offsetPhase) * radius * 0.35f,
        )
        val filled = random.nextFloat() < 0.45f
        drawGeoShape(
            shape = shape,
            center = center,
            radius = radius,
            rotation = (phase * 18f * spin) + offsetPhase * 57f,
            fill = if (filled) {
                Brush.radialGradient(
                    colors = listOf(
                        accent.container.copy(alpha = 0.5f * intensity),
                        accent.base.copy(alpha = 0.16f * intensity),
                    ),
                    center = center,
                    radius = radius * 1.2f,
                )
            } else {
                null
            },
            stroke = if (filled) {
                null
            } else {
                accent.base.copy(alpha = 0.3f * intensity)
            },
            strokeWidth = 1.6.dp.toPx(),
        )
    }
}

private fun DrawScope.drawOrbit(accents: List<Accent>, phase: Float, intensity: Float) {
    val center = Offset(size.width * 0.5f, size.height * 0.42f)
    val base = minOf(size.width, size.height) * 0.5f
    val rings = 4
    for (ring in 1..rings) {
        val radius = base * ring / rings
        val accent = accents[(ring - 1) % accents.size]
        drawCircle(
            color = accent.base.copy(alpha = 0.16f * intensity),
            radius = radius,
            center = center,
            style = Stroke(width = 1.2.dp.toPx()),
        )
        // Two satellites per ring, moving in opposite directions on alternate
        // rings, so the figure reads as an orbit rather than a clock.
        val direction = if (ring % 2 == 0) -1f else 1f
        repeat(2) { satellite ->
            val angle = phase * direction + satellite * PI.toFloat() + ring * 0.9f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.base.copy(alpha = 0.5f * intensity),
                        accent.base.copy(alpha = 0f),
                    ),
                    center = Offset(
                        center.x + cos(angle) * radius,
                        center.y + sin(angle) * radius,
                    ),
                    radius = base * 0.16f,
                ),
                radius = base * 0.16f,
                center = Offset(
                    center.x + cos(angle) * radius,
                    center.y + sin(angle) * radius,
                ),
            )
        }
    }
}

private fun DrawScope.drawBloom(accents: List<Accent>, phase: Float, intensity: Float) {
    val center = Offset(size.width * 0.5f, size.height * 0.4f)
    val reach = maxOf(size.width, size.height) * 0.6f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accents[0].container.copy(alpha = 0.6f * intensity),
                accents[4].container.copy(alpha = 0.28f * intensity),
                accents[1].base.copy(alpha = 0f),
            ),
            center = center,
            radius = reach,
        ),
        radius = reach,
        center = center,
    )
    val rays = 12
    rotate(degrees = phase * 8f, pivot = center) {
        for (ray in 0 until rays) {
            val angle = ray * 2f * PI.toFloat() / rays
            val accent = accents[ray % accents.size]
            val inner = reach * 0.34f
            val outer = reach * (0.62f + 0.1f * sin(phase + ray))
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        accent.base.copy(alpha = 0f),
                        accent.base.copy(alpha = 0.26f * intensity),
                        accent.base.copy(alpha = 0f),
                    ),
                    start = Offset(
                        center.x + cos(angle) * inner,
                        center.y + sin(angle) * inner,
                    ),
                    end = Offset(
                        center.x + cos(angle) * outer,
                        center.y + sin(angle) * outer,
                    ),
                ),
                start = Offset(
                    center.x + cos(angle) * inner,
                    center.y + sin(angle) * inner,
                ),
                end = Offset(
                    center.x + cos(angle) * outer,
                    center.y + sin(angle) * outer,
                ),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

// --- shape helpers ----------------------------------------------------------

private fun DrawScope.drawGeoShape(
    shape: GeoShape,
    center: Offset,
    radius: Float,
    rotation: Float,
    fill: Brush?,
    stroke: Color?,
    strokeWidth: Float,
) {
    translate(left = center.x, top = center.y) {
        rotate(degrees = rotation, pivot = Offset.Zero) {
            val strokeStyle = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (shape) {
                GeoShape.Disc -> {
                    fill?.let { drawCircle(brush = it, radius = radius, center = Offset.Zero) }
                    stroke?.let { drawCircle(color = it, radius = radius, center = Offset.Zero, style = strokeStyle) }
                }

                GeoShape.Ring -> {
                    stroke?.let {
                        drawCircle(
                            color = it,
                            radius = radius * 0.78f,
                            center = Offset.Zero,
                            style = Stroke(width = strokeWidth * 2.2f),
                        )
                    }
                }

                GeoShape.Arc -> {
                    stroke?.let {
                        drawArc(
                            color = it,
                            startAngle = 20f,
                            sweepAngle = 230f,
                            useCenter = false,
                            topLeft = Offset(-radius, -radius),
                            size = Size(radius * 2f, radius * 2f),
                            style = strokeStyle,
                        )
                    }
                }

                GeoShape.Plus -> {
                    stroke?.let {
                        drawLine(it, Offset(-radius, 0f), Offset(radius, 0f), strokeWidth, StrokeCap.Round)
                        drawLine(it, Offset(0f, -radius), Offset(0f, radius), strokeWidth, StrokeCap.Round)
                    }
                }

                GeoShape.Triangle -> drawPolygon(
                    sides = 3,
                    radius = radius,
                    fill = fill,
                    stroke = stroke,
                    strokeStyle = strokeStyle,
                )

                GeoShape.Diamond -> drawPolygon(
                    sides = 4,
                    radius = radius,
                    fill = fill,
                    stroke = stroke,
                    strokeStyle = strokeStyle,
                )

                GeoShape.Hexagon -> drawPolygon(
                    sides = 6,
                    radius = radius,
                    fill = fill,
                    stroke = stroke,
                    strokeStyle = strokeStyle,
                )

                GeoShape.RoundedSquare -> {
                    val half = radius * 0.86f
                    val corner = radius * 0.3f
                    fill?.let {
                        drawRoundRect(
                            brush = it,
                            topLeft = Offset(-half, -half),
                            size = Size(half * 2f, half * 2f),
                            cornerRadius = CornerRadius(corner, corner),
                        )
                    }
                    stroke?.let {
                        drawRoundRect(
                            color = it,
                            topLeft = Offset(-half, -half),
                            size = Size(half * 2f, half * 2f),
                            cornerRadius = CornerRadius(corner, corner),
                            style = strokeStyle,
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawPolygon(
    sides: Int,
    radius: Float,
    fill: Brush?,
    stroke: Color?,
    strokeStyle: Stroke,
) {
    val path = Path().apply {
        for (vertex in 0 until sides) {
            val angle = vertex * 2f * PI.toFloat() / sides - PI.toFloat() / 2f
            val x = cos(angle) * radius
            val y = sin(angle) * radius
            if (vertex == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    fill?.let { drawPath(path, it) }
    stroke?.let { drawPath(path, it, style = strokeStyle) }
}

// --- meteor shower ----------------------------------------------------------

/** Most stars on screen at once. More than this stops reading as a shower. */
private const val MaxMeteors = 3

/** Gap between two stars, in milliseconds — the brief asked for 2–6 s. */
private const val MinGapMillis = 2_000L
private const val MaxGapMillis = 6_000L

/** A frame delta longer than this is a pause, not motion, so it is ignored. */
private const val MaxFrameDeltaMillis = 64L

/**
 * One shooting star, in canvas-independent units: positions are fractions of
 * the canvas, lengths are fractions of its longer side. That keeps a star the
 * same shape on a phone and on a tablet without measuring anything here.
 */
@Immutable
private class Meteor(
    /** Index into `accents.all`, so the hue comes from the theme palette. */
    val accentIndex: Int,
    /** Where it enters, as a fraction of the canvas. */
    val startX: Float,
    val startY: Float,
    /** Radians away from straight down; the sign is the lean. */
    val lean: Float,
    /** How far it travels, as a fraction of the longer side. */
    val travel: Float,
    /** Tail length, as a fraction of the longer side. */
    val tail: Float,
    /** Head radius, as a fraction of the longer side. */
    val headRadius: Float,
    val startedAt: Long,
    val durationMillis: Long,
)

/**
 * The shower's own clock and its cast.
 *
 * [BackdropVariant.Meteor] cannot be a looping phase like the other variants:
 * a star that repeats every cycle looks like a pattern, not like weather. So
 * this holder advances on the frame clock and owns the spawn schedule.
 *
 * Time is accumulated from frame deltas rather than read from the wall clock,
 * so a stop (animations off, app backgrounded) does not leave the schedule
 * catching up on a burst of stars it missed.
 */
@Stable
private class MeteorShowerState(seed: Int) {

    private val random = Random(seed)

    /** Milliseconds of motion since the shower last started. */
    var elapsedMillis by mutableLongStateOf(0L)
        private set

    /** The stars currently in flight; empty while the shower is stopped. */
    var meteors by mutableStateOf<List<Meteor>>(emptyList())
        private set

    private var lastFrame = NoFrameYet
    private var untilNextSpawn = random.nextLong(MinGapMillis / 2, MinGapMillis)

    /** Drops every star and rewinds the schedule, for a stop or a restart. */
    fun clear() {
        elapsedMillis = 0L
        meteors = emptyList()
        lastFrame = NoFrameYet
        untilNextSpawn = random.nextLong(MinGapMillis / 2, MinGapMillis)
    }

    /** Advances to the frame stamped [frameMillis] and spawns when due. */
    fun advance(frameMillis: Long) {
        if (lastFrame == NoFrameYet) {
            lastFrame = frameMillis
            return
        }
        val delta = (frameMillis - lastFrame).coerceIn(0L, MaxFrameDeltaMillis)
        lastFrame = frameMillis
        val now = elapsedMillis + delta
        elapsedMillis = now
        untilNextSpawn -= delta

        // Drop what has landed before deciding whether there is room for one
        // more, so the cap counts stars that are actually on screen.
        val alive = meteors.filterTo(mutableListOf()) { now - it.startedAt < it.durationMillis }
        if (untilNextSpawn <= 0L) {
            if (alive.size < MaxMeteors) alive += spawn(now)
            untilNextSpawn = random.nextLong(MinGapMillis, MaxGapMillis)
        }
        // Reassigning every frame is what invalidates the canvas; the list is
        // at most three elements, so there is nothing to reuse here.
        meteors = alive
    }

    private fun spawn(now: Long): Meteor {
        val magnitude = 0.14f + random.nextFloat() * 0.28f
        return Meteor(
            accentIndex = random.nextInt(AccentRoleCount),
            startX = 0.08f + random.nextFloat() * 0.84f,
            // Just above the top edge, so a star enters rather than pops in.
            startY = -0.08f + random.nextFloat() * 0.14f,
            lean = if (random.nextBoolean()) magnitude else -magnitude,
            travel = 0.5f + random.nextFloat() * 0.4f,
            tail = 0.13f + random.nextFloat() * 0.12f,
            headRadius = 0.011f + random.nextFloat() * 0.009f,
            startedAt = now,
            durationMillis = 1_500L + random.nextLong(1_300L),
        )
    }

    private companion object {
        const val NoFrameYet = -1L

        /** Six roles in [com.meteor.memory.ui.theme.MeteorAccents.all]. */
        const val AccentRoleCount = 6
    }
}

/**
 * The shower state, driven by the frame clock while — and only while —
 * decoration is allowed to move.
 *
 * [rememberDecorRunning] is what gates it: with animations off, or with the
 * lifecycle below STARTED, the effect returns immediately, so no frame
 * callback is ever scheduled and an off-screen shower costs nothing. The stars
 * are cleared on the way out, because a star frozen half way down a page
 * reads as a smudge rather than as a still frame.
 */
@Composable
private fun rememberMeteorShower(seed: Int): MeteorShowerState {
    val state = remember(seed) { MeteorShowerState(seed) }
    val running = rememberDecorRunning()
    LaunchedEffect(state, running) {
        state.clear()
        if (!running) return@LaunchedEffect
        while (true) {
            withFrameMillis { frameMillis -> state.advance(frameMillis) }
        }
    }
    return state
}

/**
 * Draws the stars in flight: a soft radial head, brightest at the front, and a
 * tail that fades to nothing behind it.
 *
 * Like every other painter here it only tints — the brightest stop is well
 * under opaque, so text drawn over a passing star keeps the surface's contrast.
 */
private fun DrawScope.drawMeteorShower(
    accents: List<Accent>,
    shower: MeteorShowerState,
    intensity: Float,
) {
    val unit = maxOf(size.width, size.height)
    shower.meteors.forEach { meteor ->
        val progress = ((shower.elapsedMillis - meteor.startedAt).toFloat() /
            meteor.durationMillis.toFloat()).coerceIn(0f, 1f)
        // Fade in over the first eighth so a star never pops, and out over the
        // last third so it thins away instead of stopping.
        val fade = (progress / 0.12f).coerceAtMost(1f) * ((1f - progress) / 0.34f).coerceIn(0f, 1f)
        if (fade <= 0f) return@forEach

        val accent = accents[meteor.accentIndex % accents.size]
        val leanX = sin(meteor.lean)
        val leanY = cos(meteor.lean)
        val travelled = meteor.travel * unit * progress
        val head = Offset(
            x = meteor.startX * size.width + leanX * travelled,
            y = meteor.startY * size.height + leanY * travelled,
        )
        val tailEnd = Offset(
            x = head.x - leanX * meteor.tail * unit,
            y = head.y - leanY * meteor.tail * unit,
        )

        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    accent.base.copy(alpha = 0f),
                    accent.base.copy(alpha = 0.32f * fade * intensity),
                ),
                start = tailEnd,
                end = head,
            ),
            start = tailEnd,
            end = head,
            // Narrower than the head, so the tail reads as a trail rather than
            // as a second body.
            strokeWidth = meteor.headRadius * unit * 0.62f,
            cap = StrokeCap.Round,
        )

        val glow = meteor.headRadius * unit * 2.6f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.base.copy(alpha = 0.58f * fade * intensity),
                    accent.container.copy(alpha = 0.2f * fade * intensity),
                    accent.base.copy(alpha = 0f),
                ),
                center = head,
                radius = glow,
            ),
            radius = glow,
            center = head,
        )
    }
}
