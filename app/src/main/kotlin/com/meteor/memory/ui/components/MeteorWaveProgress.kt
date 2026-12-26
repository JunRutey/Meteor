package com.meteor.memory.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import com.meteor.memory.ui.theme.MotionTokens
import kotlin.math.PI
import kotlin.math.sin

/**
 * A progress track whose fill is a pair of travelling sine waves.
 *
 * Unlike [MeteorProgress], whose fill only moves when the value changes, this one
 * keeps flowing gently so a slowly changing value (the fraction of a year elapsed
 * on the birth-date page changes once per second by <0.00001) still reads as
 * alive. Two waves at slightly different wavelengths and speeds give the surface
 * depth without adding a third colour.
 *
 * Three disciplines from the handbook (§15.1.3 / §15.3) apply:
 * 1. The wave clock is gated by [LocalAnimationsEnabled] and by lifecycle
 *    `STARTED`, so turning animations off or leaving the app stops it completely.
 * 2. The phase is quantised through `derivedStateOf` to [WAVE_STEPS] per cycle
 *    (~22 Hz), so the small canvas repaints at a steady rate instead of asking
 *    composition to recompose every frame.
 * 3. Colours come from [LocalAccents] and [MaterialTheme]; the component owns no
 *    palette values and carries accessibility progress semantics.
 */
@Composable
fun MeteorWaveProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    accent: Accent? = null,
    height: Dp = 14.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = accent ?: LocalAccents.current.sky
    val animationsEnabled = LocalAnimationsEnabled.current
    val target = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = if (animationsEnabled) MotionTokens.glide() else snap(),
        label = "wave-progress",
    )
    val phase by rememberWavePhase(enabled = animationsEnabled)

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(animated, 0f..1f)
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(color = scheme.surfaceContainerHighest)
            if (animated <= 0f) return@Canvas

            // Amplitude shrinks to zero at both ends so an empty bar stays empty
            // and a full bar stays completely filled — no wave peeking past the
            // rounded track.
            val surfaceY = size.height * (1f - animated)
            val amplitude = minOf(size.height * 0.22f, surfaceY, size.height - surfaceY)
            if (amplitude <= 0f) {
                drawRect(
                    color = tint.base,
                    topLeft = Offset(0f, surfaceY),
                    size = Size(size.width, size.height - surfaceY),
                )
                return@Canvas
            }
            val wavelength = 64.dp.toPx()

            // Lighter back wave rides slightly higher and travels a little slower,
            // so the two crests separate as they move.
            val backSurface = surfaceY - amplitude * 0.18f
            val backAmplitude = minOf(amplitude * 0.78f, backSurface, size.height - backSurface)
            if (backAmplitude > 0f) {
                val backPath = wavePath(
                    size = size,
                    surfaceY = backSurface,
                    amplitude = backAmplitude,
                    wavelength = wavelength * 0.78f,
                    phase = phase * 0.72f + 0.3f,
                )
                drawPath(backPath, color = tint.container)
            }

            val frontSurface = surfaceY
            val frontPath = wavePath(
                size = size,
                surfaceY = frontSurface,
                amplitude = amplitude,
                wavelength = wavelength,
                phase = phase,
            )
            drawPath(
                frontPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(tint.base, lerp(tint.base, tint.container, 0.45f)),
                ),
            )
            // A hairline along the crest keeps the waterline legible at a glance.
            drawPath(
                crestPath(
                    size = size,
                    surfaceY = frontSurface,
                    amplitude = amplitude,
                    wavelength = wavelength,
                    phase = phase,
                ),
                color = tint.base.copy(alpha = 0.55f),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

/** One full left-to-right wave travel; ~22 Hz redraws at [WAVE_STEPS]. */
private const val WAVE_CYCLE_MILLIS = 3_200
private const val WAVE_STEPS = 72

/**
 * Lifecycle-gated, quantised phase in [0f, 1f). Returns 0f when the clock is
 * stopped, so a frozen wave is simply a static wave rather than a blank track.
 */
@Composable
private fun rememberWavePhase(enabled: Boolean): Float {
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
    if (!enabled || !started) return 0f

    val transition = rememberInfiniteTransition(label = "wave-phase")
    val raw: State<Float> = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = WAVE_CYCLE_MILLIS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave-travel",
    )
    // Keep the State object, not its current value, inside derivedStateOf so the
    // quantised phase only invalidates the canvas on a step boundary.
    val stepped = remember { derivedStateOf { (raw.value * WAVE_STEPS).toInt() / WAVE_STEPS.toFloat() } }
    return stepped.value
}

private fun wavePath(
    size: Size,
    surfaceY: Float,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
): Path = Path().apply {
    moveTo(0f, size.height)
    var x = 0f
    while (x < size.width) {
        lineTo(x, waveY(x, surfaceY, amplitude, wavelength, phase))
        x += WAVE_SAMPLE_STEP_PX
    }
    lineTo(size.width, waveY(size.width, surfaceY, amplitude, wavelength, phase))
    lineTo(size.width, size.height)
    close()
}

private fun crestPath(
    size: Size,
    surfaceY: Float,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
): Path = Path().apply {
    var x = 0f
    moveTo(x, waveY(x, surfaceY, amplitude, wavelength, phase))
    while (x < size.width) {
        lineTo(x, waveY(x, surfaceY, amplitude, wavelength, phase))
        x += WAVE_SAMPLE_STEP_PX
    }
    lineTo(size.width, waveY(size.width, surfaceY, amplitude, wavelength, phase))
}

private fun waveY(
    x: Float,
    surfaceY: Float,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
): Float = surfaceY + sin((x / wavelength - phase) * 2f * PI.toFloat()) * amplitude

/** ~3 px per sample at 2× density: smooth without thousands of path segments. */
private const val WAVE_SAMPLE_STEP_PX = 3f
