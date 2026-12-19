package com.meteor.memory.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/**
 * Composites a translucent fill over the colour it sits on, so the result is
 * opaque.
 *
 * **Why this exists.** A shadow is drawn *behind* the surface it lifts. If the
 * surface's own fill is translucent — `container.copy(alpha = 0.35f)`, the
 * usual way to write "a faint wash of this hue over the page" — the shadow
 * behind it shows through the middle of the surface, and a pale card with a
 * dark halo inside it reads as a smudge rather than as a card.
 *
 * Compositing the fill over the page colour keeps the *intended* appearance
 * (the same faint wash, because that is what alpha over the background is) and
 * removes the hole the shadow was leaking through.
 *
 * @param fill the translucent colour a surface was going to paint.
 * @param backdrop what that surface sits on; the page background by default.
 */
fun meteorOpaque(fill: Color, backdrop: Color): Color =
    if (fill.alpha >= 1f) fill else fill.compositeOver(backdrop)

/**
 * [meteorOpaque] against [MaterialTheme.colorScheme.background] by default.
 *
 * Use it wherever a surface that carries a shadow would otherwise paint a
 * translucent colour — see [meteorDepth]'s note on translucent fills.
 */
@Composable
fun meteorOpaqueFill(
    fill: Color,
    backdrop: Color = MaterialTheme.colorScheme.background,
): Color = meteorOpaque(fill, backdrop)
