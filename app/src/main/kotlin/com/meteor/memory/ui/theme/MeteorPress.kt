package com.meteor.memory.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * The app's press feedback: a soft wash of the control's own ink, in the shape of a pill.
 *
 * **Why this replaces the Material ripple.** The default [androidx.compose.foundation.LocalIndication]
 * inside `MaterialTheme` is a ripple, and a bounded ripple draws its state layer through
 * `clipRect` — the control's *rectangle*. On a pill, a circle or a rounded card that
 * rectangle shows as a grey slab with square corners the moment the press has filled the
 * bounds, which is what the screenshots showed on the selected day cell and on the bottom
 * bar. It is also black-ish, so it darkens the page instead of carrying the control's hue.
 *
 * **What this draws instead.** One wash, the control's content colour at [PRESS_ALPHA],
 * faded in and out with [MotionTokens.state]. It never expands, so there is no moment where
 * a growing circle has to be clipped by a box.
 *
 * **Shape.** An indication cannot see the shape its control clips to, so the wash is a
 * stadium with a radius of half the control's shorter side — a circle on a square control, a
 * pill on a wide one. That is deliberate: a stadium is the roundest shape a rectangle can
 * hold, so the wash is *always* inside any rounded shape the control paints, and it can
 * never poke a corner past the control's own outline. A fixed radius would have been wrong
 * the other way round — a 14 dp corner on a 48 dp circle leaves four corners sticking out.
 *
 * **Gated.** [LocalAnimationsEnabled] is read when the press changes: with animations off
 * the alpha snaps to its target instead of tweening, so the feedback never depends on a
 * tween the user asked not to see.
 *
 * This is provided once in [MeteorTheme], so every `clickable` / `selectable` /
 * `toggleable` in the app gets it. Material components that hard-code their own ripple
 * (a dropdown menu item, for instance) do not read the local and keep the library's
 * feedback; those have to clip themselves.
 */
object MeteorPress : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        MeteorPressNode(interactionSource)

    // The factory carries no configuration — the node reads its colour and its animation
    // gate from composition locals at draw time — so referential equality is exact.
    override fun hashCode(): Int = -1

    override fun equals(other: Any?): Boolean = other === this
}

/** Peak opacity of the wash at full press. */
private const val PRESS_ALPHA = 0.10f

private class MeteorPressNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    private val alpha = Animatable(0f)

    /** Presses in flight; a second finger must not cancel the first one's feedback. */
    private var pressCount = 0

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressCount++
                    is PressInteraction.Release -> pressCount--
                    is PressInteraction.Cancel -> pressCount--
                    else -> return@collect
                }
                val target = if (pressCount > 0) PRESS_ALPHA else 0f
                // Each change animates in its own coroutine: `Animatable` cancels the
                // animation still running when a new one starts, so a release during
                // the fade-in reverses from where it is instead of queueing behind it.
                if (currentValueOf(LocalAnimationsEnabled)) {
                    launch { alpha.animateTo(target, MotionTokens.state()) }
                } else {
                    launch { alpha.snapTo(target) }
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val current = alpha.value
        if (current <= 0f) return
        // Half the shorter side: a circle on a square control, a pill on a wide one, and
        // never a corner outside whatever shape the control paints.
        val radius = size.minDimension / 2f
        drawRoundRect(
            color = currentValueOf(LocalContentColor).copy(alpha = current),
            cornerRadius = CornerRadius(radius, radius),
        )
    }
}
