package com.meteor.memory.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit

/**
 * A piece of text that carries its own depth: a lit-from-above gradient fill, a
 * tight key shadow and a wide ambient shadow, all derived from [tint].
 *
 * **Why two layers, and why two `Text`s.** `TextStyle` holds exactly one
 * `Shadow`, and a single blur under a number reads as a sticker; the pair
 * (contact + ambient) is what tells the eye how far the glyphs sit off the page.
 * The two layers are therefore two `Text`s in one `Box`. Drawing the ambient
 * layer through a captured `TextLayoutResult` instead would save one layout,
 * but it would make every caller thread a layout callback and a state through
 * the modifier chain for the sake of a handful of digits.
 *
 * **Cost of a value that changes every second.** The text is laid out twice per
 * change rather than once, and nothing is allocated per frame: both `Shadow`s
 * and the gradient come from the same three tokens, and a `Text` whose string
 * did not change is not re-laid out at all. That is the trade for not doing a
 * real extrusion, which would mean drawing the glyphs several times with
 * per-pixel offsets — a `saveLayer` per number per frame, on a page whose
 * number changes every second.
 *
 * **With [LocalShadowsEnabled] off** this collapses to a single flat `Text` in
 * [tint] — no gradient, no shadow, no second layout — so the switch removes
 * the effect rather than hiding it.
 *
 * @param text the string to draw.
 * @param tint the glyph colour; the shadow and the gradient are derived from it.
 * @param style the text's own style. Its `color`, `brush` and `shadow` are
 *   replaced, its `fontSize` scales the shadow geometry, everything else is kept.
 * @param emphasis opacity multiplier for both shadow layers.
 * @param modifier applies to the wrapper `Box`, so it must not rely on being
 *   applied to a `Text`: wrap the call instead of passing `fillMaxWidth` and
 *   relying on the text to align inside it.
 */
@Composable
fun MeteorDepthText(
    text: String,
    tint: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    emphasis: Float = 1f,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (!LocalShadowsEnabled.current) {
        Text(
            text = text,
            style = style.copy(color = tint, shadow = null).copy(brush = null),
            modifier = modifier,
            maxLines = maxLines,
        )
        return
    }
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < DARK_LUMINANCE_PIVOT
    val depth = meteorTextDepth(
        ink = scheme.onSurface,
        tint = tint,
        dark = dark,
        scale = textScale(style.fontSize),
        emphasis = emphasis,
    )
    val density = LocalDensity.current
    val key = with(density) {
        Shadow(
            color = depth.key.color,
            offset = Offset(0f, depth.key.offsetY.toPx()),
            blurRadius = depth.key.blur.toPx(),
        )
    }
    val ambient = with(density) {
        Shadow(
            color = depth.ambient.color,
            offset = Offset(0f, depth.ambient.offsetY.toPx()),
            blurRadius = depth.ambient.blur.toPx(),
        )
    }
    val lit = Brush.verticalGradient(colors = listOf(depth.top, depth.bottom))
    Box(modifier) {
        // The ambient layer. It is filled with the same tint as the layer above,
        // which then paints over it exactly, so no transparency trick is needed
        // and no alpha has to be guessed: only its shadow survives.
        Text(
            text = text,
            style = style.copy(color = tint, shadow = ambient).copy(brush = null),
            maxLines = maxLines,
        )
        // The body, lit from above. The colour is kept alongside the brush on
        // purpose: if a future Compose resolves the fill from the colour rather
        // than from the brush, the text still renders in its own hue instead of
        // falling back to the content colour.
        Text(
            text = text,
            style = style.copy(color = tint, shadow = key).copy(brush = lit),
            maxLines = maxLines,
        )
    }
}

/** Below this luminance the page is dark and the layers become a glow. */
private const val DARK_LUMINANCE_PIVOT = 0.5f

/** The font size the text tokens are quoted for. */
private const val REFERENCE_FONT_SP = 28f

/**
 * How much bigger than the reference size this text is.
 *
 * `em` sizes have no absolute value, so they fall back to the reference rather
 * than guessing; the result is clamped so a caption never gets a shadow that
 * swamps it and a display number never gets one that disappears.
 */
private fun textScale(fontSize: TextUnit): Float {
    if (!fontSize.isSp) return 1f
    return (fontSize.value / REFERENCE_FONT_SP).coerceIn(0.5f, 2.5f)
}
