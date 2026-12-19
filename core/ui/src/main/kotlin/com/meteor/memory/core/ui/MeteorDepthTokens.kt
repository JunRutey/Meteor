package com.meteor.memory.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The elevation ladder. Four rungs, and nothing in between.
 *
 * The whole point of having a ladder instead of a `Dp` parameter is that a
 * screen cannot invent a fifth height: a chip that is 1dp proud of the page and
 * a card that is 2dp proud of the page look like a mistake next to each other,
 * while two things on the same rung look like they belong to the same layer.
 *
 * - [Flat] — content surfaces and anything nested inside another surface.
 *   Reading surfaces, list rows and the tiles *inside* a card stay flat: a
 *   shadow on a tile that already sits on a card only darkens the card.
 * - [Control] — a small control resting on the page: chips, icon tiles, the
 *   selected pill of a tab bar, a wheel row, a button. Tight, almost
 *   contact-only. A control may sit *on a card* as well as on the page — what
 *   has to stay flat is a surface inside a surface, not a button on a card.
 * - [Card] — a surface that carries content and rests on the backdrop.
 * - [Floating] — something above the page: a bottom bar, a floating action, a
 *   drawer, a sheet, a dialog.
 */
enum class MeteorDepthLevel {
    Flat,
    Control,
    Card,
    Floating,
}

/**
 * One blurred copy of the surface's own outline.
 *
 * @param sigma Gaussian standard deviation of the blur, in dp. This is a
 *   standard deviation, not a radius: a layer with `sigma = 6.dp` visibly
 *   reaches about 3σ (18dp) past the outline.
 * @param offsetY how far the copy is pushed down, in dp. Light comes from
 *   above, so every layer is offset downwards; a layer with a zero offset
 *   reads as a glow rather than as a shadow.
 * @param spread how far the copy grows (negative shrinks it). The key layer
 *   shrinks a little so it never peeks out above the top edge, which is the
 *   edge the eye uses to judge whether the surface is lifted.
 * @param alpha peak opacity of the layer.
 */
@Immutable
data class MeteorShadowLayer(
    val sigma: Dp,
    val offsetY: Dp,
    val spread: Dp,
    val alpha: Float,
) {
    /** The same layer with every opacity scaled, for a lift that animates. */
    fun scaledBy(strength: Float): MeteorShadowLayer =
        if (strength == 1f) this else copy(alpha = alpha * strength)
}

/**
 * What one rung of the ladder draws: a tight key layer, a wide ambient layer
 * and the opacity of the lit top edge.
 *
 * Two layers rather than one because a single blur reads as a sticker: the key
 * layer is what tells the eye *where* the surface touches the page, the ambient
 * layer is what tells it *how far* the surface is from it.
 */
@Immutable
data class MeteorDepthSpec(
    val key: MeteorShadowLayer,
    val ambient: MeteorShadowLayer,
    val rimAlpha: Float,
) {
    /** False for [MeteorDepthLevel.Flat] and for a spec with everything at zero. */
    val drawsAnything: Boolean
        get() = key.alpha > 0f || ambient.alpha > 0f || rimAlpha > 0f
}

/**
 * The tokens of [level] in the given mode.
 *
 * Light mode gets a tinted, downward shadow: a dark ink mixed with the
 * surface's own hue, which is what makes a card on a pale page look like it
 * belongs to that page instead of floating over a grey smudge.
 *
 * Dark mode has no shadow to cast — a dark page swallows one — so the same
 * layers become a low, same-hue glow: wider, flatter (almost no offset) and
 * weaker. It lifts the surface by brightening what is around it instead of by
 * darkening it, which is also why it never turns the page grey.
 */
fun meteorDepthSpec(level: MeteorDepthLevel, dark: Boolean): MeteorDepthSpec = when (level) {
    MeteorDepthLevel.Flat -> MeteorDepthSpec(
        key = MeteorShadowLayer(sigma = 0.dp, offsetY = 0.dp, spread = 0.dp, alpha = 0f),
        ambient = MeteorShadowLayer(sigma = 0.dp, offsetY = 0.dp, spread = 0.dp, alpha = 0f),
        rimAlpha = 0f,
    )

    MeteorDepthLevel.Control -> if (dark) {
        MeteorDepthSpec(
            key = MeteorShadowLayer(sigma = 1.5.dp, offsetY = 0.5.dp, spread = 0.dp, alpha = 0.16f),
            ambient = MeteorShadowLayer(sigma = 5.dp, offsetY = 1.dp, spread = 0.dp, alpha = 0.10f),
            rimAlpha = 0f,
        )
    } else {
        MeteorDepthSpec(
            key = MeteorShadowLayer(sigma = 1.5.dp, offsetY = 1.dp, spread = (-0.5).dp, alpha = 0.18f),
            ambient = MeteorShadowLayer(sigma = 5.dp, offsetY = 2.dp, spread = 0.dp, alpha = 0.10f),
            rimAlpha = 0f,
        )
    }

    MeteorDepthLevel.Card -> if (dark) {
        MeteorDepthSpec(
            key = MeteorShadowLayer(sigma = 3.dp, offsetY = 1.dp, spread = 0.dp, alpha = 0.16f),
            ambient = MeteorShadowLayer(sigma = 10.dp, offsetY = 3.dp, spread = 0.dp, alpha = 0.12f),
            rimAlpha = 0.20f,
        )
    } else {
        MeteorDepthSpec(
            key = MeteorShadowLayer(sigma = 2.5.dp, offsetY = 2.dp, spread = (-1).dp, alpha = 0.15f),
            ambient = MeteorShadowLayer(sigma = 9.dp, offsetY = 7.dp, spread = 0.dp, alpha = 0.12f),
            rimAlpha = 0.55f,
        )
    }

    MeteorDepthLevel.Floating -> if (dark) {
        MeteorDepthSpec(
            key = MeteorShadowLayer(sigma = 5.dp, offsetY = 2.dp, spread = 0.dp, alpha = 0.20f),
            ambient = MeteorShadowLayer(sigma = 16.dp, offsetY = 6.dp, spread = 0.dp, alpha = 0.16f),
            rimAlpha = 0.26f,
        )
    } else {
        MeteorDepthSpec(
            key = MeteorShadowLayer(sigma = 4.dp, offsetY = 4.dp, spread = (-1).dp, alpha = 0.18f),
            ambient = MeteorShadowLayer(sigma = 14.dp, offsetY = 12.dp, spread = 0.dp, alpha = 0.16f),
            rimAlpha = 0.65f,
        )
    }
}

/**
 * The colour both shadow layers are drawn in, before their own alpha.
 *
 * [ink] is the scheme's `onSurface` — the page's own darkest text colour, which
 * is already tinted by the palette instead of being black. Mixing the accent
 * into it keeps the shadow in the page's hue family; the mix is deliberately
 * partial, because a shadow that is *fully* the accent colour stops reading as
 * a shadow and starts reading as a coloured glow under every card.
 *
 * In dark mode the layers are a glow, so the colour is the accent itself,
 * slightly whitened, and [ink] is not used at all.
 */
fun meteorShadowColor(ink: Color, tint: Color, dark: Boolean): Color =
    if (dark) lerp(tint, Color.White, 0.12f) else lerp(ink, tint, SHADOW_TINT_MIX)

/**
 * The colour of the lit top edge.
 *
 * White in light mode (a highlight on a pastel card reads as glass, and on a
 * white card it is invisible rather than wrong), a lightened accent in dark
 * mode, where a white edge would be a hard line.
 */
fun meteorRimColor(tint: Color, dark: Boolean): Color =
    if (dark) lerp(tint, Color.White, 0.45f) else Color.White

/**
 * How much of the accent goes into a light-mode shadow.
 *
 * High enough that the hue survives the mix with the ink, low enough that the
 * result still reads as "the page is darker here" rather than "there is a
 * coloured light under this card".
 */
private const val SHADOW_TINT_MIX = 0.34f

/**
 * One blurred copy of the glyphs themselves.
 *
 * @param color the copy's colour, alpha included.
 * @param offsetY how far the copy is pushed down.
 * @param blur blur radius of the copy.
 */
@Immutable
data class MeteorTextShadowLayer(
    val color: Color,
    val offsetY: Dp,
    val blur: Dp,
)

/**
 * The depth of a piece of text: a tight key shadow, a wide ambient shadow and
 * the two ends of the lit-from-above gradient the glyphs are filled with.
 *
 * The gradient is what makes the glyphs read as an object rather than as ink:
 * the top is where the light lands, the bottom is where it falls off, and both
 * ends stay inside the palette's own hue so the contrast a palette guarantees
 * for [tint] survives.
 */
@Immutable
data class MeteorTextDepth(
    val key: MeteorTextShadowLayer,
    val ambient: MeteorTextShadowLayer,
    val top: Color,
    val bottom: Color,
)

/**
 * The tokens for a piece of text in the given mode.
 *
 * [scale] multiplies the geometry (not the opacity) so that a 76sp hero number
 * and a 28sp counter carry a shadow of the same *relative* weight; a shadow
 * sized for a headline under a small label reads as a smudge, and the reverse
 * reads as no shadow at all. Callers derive it from the font size.
 *
 * [emphasis] multiplies the opacity, for text whose lift should be stronger
 * than its size suggests (a selected tab's label, a hero number).
 *
 * Both shadow layers use [meteorShadowColor], so text and surfaces share one
 * rule: a tinted shadow in light mode, a low same-hue glow in dark mode.
 */
fun meteorTextDepth(
    ink: Color,
    tint: Color,
    dark: Boolean,
    scale: Float = 1f,
    emphasis: Float = 1f,
): MeteorTextDepth {
    val base = meteorShadowColor(ink = ink, tint = tint, dark = dark)
    val geometry = scale.coerceIn(0.5f, 2.5f)
    val opacity = emphasis.coerceIn(0f, 2f)
    return if (dark) {
        MeteorTextDepth(
            key = MeteorTextShadowLayer(
                color = base.copy(alpha = (TEXT_KEY_ALPHA_DARK * opacity).coerceIn(0f, 1f)),
                offsetY = TEXT_KEY_OFFSET_DARK * geometry,
                blur = TEXT_KEY_BLUR_DARK * geometry,
            ),
            ambient = MeteorTextShadowLayer(
                color = base.copy(alpha = (TEXT_AMBIENT_ALPHA_DARK * opacity).coerceIn(0f, 1f)),
                offsetY = TEXT_AMBIENT_OFFSET_DARK * geometry,
                blur = TEXT_AMBIENT_BLUR_DARK * geometry,
            ),
            // The page is dark, so the light lands on the *top* of the glyphs and
            // the bottom stays the accent's own value — darkening it here would
            // cost contrast against a dark page.
            top = lerp(tint, Color.White, TEXT_HIGHLIGHT_DARK),
            bottom = tint,
        )
    } else {
        MeteorTextDepth(
            key = MeteorTextShadowLayer(
                color = base.copy(alpha = (TEXT_KEY_ALPHA_LIGHT * opacity).coerceIn(0f, 1f)),
                offsetY = TEXT_KEY_OFFSET_LIGHT * geometry,
                blur = TEXT_KEY_BLUR_LIGHT * geometry,
            ),
            ambient = MeteorTextShadowLayer(
                color = base.copy(alpha = (TEXT_AMBIENT_ALPHA_LIGHT * opacity).coerceIn(0f, 1f)),
                offsetY = TEXT_AMBIENT_OFFSET_LIGHT * geometry,
                blur = TEXT_AMBIENT_BLUR_LIGHT * geometry,
            ),
            top = tint,
            bottom = lerp(tint, ink, TEXT_SHADE_LIGHT),
        )
    }
}

/*
 * Text shadow tokens are quoted for a 28sp counter, which is the smallest size
 * this system is used at; `scale` carries everything else. They are stronger
 * than the surface tokens on purpose — a shadow has to be visible under a shape
 * only a few glyph strokes wide, where a card's shadow can lean on the whole
 * outline — and they stay well under opaque so a number never looks bruised.
 */
private val TEXT_KEY_OFFSET_LIGHT = 1.5.dp
private val TEXT_KEY_BLUR_LIGHT = 2.dp
private const val TEXT_KEY_ALPHA_LIGHT = 0.34f
private val TEXT_AMBIENT_OFFSET_LIGHT = 5.dp
private val TEXT_AMBIENT_BLUR_LIGHT = 8.dp
private const val TEXT_AMBIENT_ALPHA_LIGHT = 0.20f
private const val TEXT_SHADE_LIGHT = 0.20f

private val TEXT_KEY_OFFSET_DARK = 1.dp
private val TEXT_KEY_BLUR_DARK = 2.5.dp
private const val TEXT_KEY_ALPHA_DARK = 0.22f
private val TEXT_AMBIENT_OFFSET_DARK = 4.dp
private val TEXT_AMBIENT_BLUR_DARK = 9.dp
private const val TEXT_AMBIENT_ALPHA_DARK = 0.18f
private const val TEXT_HIGHLIGHT_DARK = 0.30f
