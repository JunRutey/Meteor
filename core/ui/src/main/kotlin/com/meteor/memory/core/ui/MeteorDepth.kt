package com.meteor.memory.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * The master switch for the whole depth system.
 *
 * `true` by default, so a module that has not been wired to the user's
 * preference still renders the intended UI; the host provides the real value
 * from the settings once, at the theme, and every modifier in this module
 * reads it. When it is `false` [meteorDepth] and [meteorRimLight] return the
 * receiver unchanged and draw nothing at all — the app falls back to the flat
 * surfaces it had before the depth system existed, rather than to a
 * half-shadowed one.
 */
val LocalShadowsEnabled: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { true }

/**
 * Lifts a surface off the page at [level], following [shape] exactly.
 *
 * **Placement.** Put this *before* `clip` / `background` / `Surface` on the same
 * node: the shadow is drawn behind the node's own content and deliberately
 * outside its bounds, so anything that clips after it in the chain would cut
 * the shadow back to the control's own outline — which is the hard edge this
 * exists to avoid. A parent that clips (a sheet, a `clip()` container) cuts it
 * too, so a shadowed surface should not live inside one.
 *
 * **Why not `Modifier.shadow`.** `Modifier.shadow` is a platform elevation
 * shadow: it only honours `ambientColor` / `spotColor` from API 28, so on the
 * app's API 26–27 floor a tinted shadow silently degrades to a black one, and
 * its shape is whatever outline the layer has, which for a node that is not
 * clipped is the bounds rectangle. This draws a blurred copy of [shape]
 * instead: same colour on every API level, no rectangle, and an offset that can
 * be tuned per rung instead of being tied to a dp of elevation.
 *
 * **Cost.** One `MaskFilter` blur per layer, drawn straight into the node's
 * canvas — no `saveLayer`, no `RenderEffect`, no offscreen buffer. Rounded
 * outlines take Skia's analytic blurred-rrect path. Keep the level honest:
 * [MeteorDepthLevel.Flat] draws nothing at all, and it is the right answer for
 * list rows, reading surfaces and anything nested inside another surface.
 *
 * **Translucent fills.** The shadow is drawn *behind* the node's own content, so
 * a translucent fill lets it show through the middle of the surface: a pale
 * card with a dark halo inside it reads as a smudge, not as a card. Paint the
 * surface with [meteorOpaqueFill] (the same wash, composited over the page
 * colour) instead of lowering its alpha.
 *
 * @param level which rung of the ladder; [MeteorDepthLevel.Flat] draws nothing.
 * @param shape the surface's own outline — pass the shape it clips to.
 * @param tint the hue the shadow carries; defaults to `colorScheme.primary`.
 * @param strength multiplier on every layer's opacity, for surfaces whose lift
 *   animates (a tab pill that rises when it is selected). `0f` draws nothing at
 *   all, so an unselected control costs no blur; above `1f` it is an emphasis,
 *   and the opacity is clamped at fully opaque.
 */
@Composable
fun Modifier.meteorDepth(
    level: MeteorDepthLevel,
    shape: Shape,
    tint: Color = MaterialTheme.colorScheme.primary,
    strength: Float = 1f,
): Modifier {
    // Remembered unconditionally: `level`, `strength` and the switch all change
    // between compositions (a tab pill animates its lift from 0f), and a
    // `remember` that sits behind one of those early returns would shift this
    // call site's slot table the first time the branch is taken.
    val painter = remember { MeteorShadowPainter() }
    if (level == MeteorDepthLevel.Flat || !LocalShadowsEnabled.current) return this
    if (strength <= 0f) return this
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < DARK_LUMINANCE_PIVOT
    val spec = meteorDepthSpec(level, dark)
    if (!spec.drawsAnything) return this
    val base = meteorShadowColor(ink = scheme.onSurface, tint = tint, dark = dark)
    val ambient = spec.ambient.scaledBy(strength)
    val key = spec.key.scaledBy(strength)
    return this.drawBehind {
        painter.draw(this, shape, ambient, base)
        painter.draw(this, shape, key, base)
    }
}

/**
 * The lit top edge of a lifted surface: a hairline along [shape] that is
 * brightest at the top and fades out towards the middle.
 *
 * It is what makes a card read as a *solid* object under a light rather than a
 * flat rectangle that happens to have a shadow, and it is the only part of the
 * depth system that is drawn over the surface instead of under it — so, unlike
 * [meteorDepth], it goes **after** `background`.
 *
 * Levels [MeteorDepthLevel.Flat] and [MeteorDepthLevel.Control] have no rim
 * (a chip does not need a glass edge), so this is a no-op for them.
 */
@Composable
fun Modifier.meteorRimLight(
    shape: Shape,
    level: MeteorDepthLevel = MeteorDepthLevel.Card,
    tint: Color = MaterialTheme.colorScheme.primary,
): Modifier {
    if (level == MeteorDepthLevel.Flat || !LocalShadowsEnabled.current) return this
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < DARK_LUMINANCE_PIVOT
    val alpha = meteorDepthSpec(level, dark).rimAlpha
    if (alpha <= 0f) return this
    val color = meteorRimColor(tint, dark).copy(alpha = alpha)
    return this.drawBehind {
        val stroke = RIM_WIDTH.toPx()
        // The gradient ends halfway down: a rim that runs the whole height
        // stops being a light catching an edge and becomes an outline.
        val brush = Brush.verticalGradient(
            colors = listOf(color, color.copy(alpha = 0f)),
            startY = 0f,
            endY = (size.height * RIM_FADE_FRACTION).coerceAtLeast(stroke),
        )
        val style = Stroke(width = stroke)
        when (val outline = shape.createOutline(size, layoutDirection, this)) {
            is Outline.Rounded -> drawRoundRect(
                brush = brush,
                cornerRadius = outline.roundRect.topLeftCornerRadius,
                style = style,
            )

            is Outline.Rectangle -> drawRect(brush = brush, style = style)

            is Outline.Generic -> drawPath(path = outline.path, brush = brush, style = style)
        }
    }
}

/** Below this luminance the page is dark and the layers become a glow. */
private const val DARK_LUMINANCE_PIVOT = 0.5f

private val RIM_WIDTH = 1.dp

/** How far down the surface the lit edge fades out. */
private const val RIM_FADE_FRACTION = 0.55f

/**
 * Draws the blurred outlines, reusing one framework paint and one mask filter.
 *
 * The paint is mutated per layer rather than allocated per draw: a scrolling
 * list redraws every shadowed row on every frame, and allocating a `Paint`
 * plus a `MaskFilter` for each of them is exactly the kind of garbage that
 * shows up as jank on a low-end device.
 *
 * It draws through `canvas.nativeCanvas` with an `android.graphics.Paint`
 * because Compose's own `Paint` has no mask-filter property: the blur has to
 * be set on the framework paint, and `DiaryShareCard` already draws its
 * watermark the same way.
 */
private class MeteorShadowPainter {

    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val rect = android.graphics.RectF()
    private var sigmaPx = Float.NaN

    fun draw(scope: DrawScope, shape: Shape, layer: MeteorShadowLayer, base: Color) {
        if (layer.alpha <= 0f) return
        val sigma = with(scope) { layer.sigma.toPx() }
        if (sigma <= 0f) return
        if (sigma != sigmaPx) {
            paint.maskFilter = android.graphics.BlurMaskFilter(
                sigma,
                android.graphics.BlurMaskFilter.Blur.NORMAL,
            )
            sigmaPx = sigma
        }
        paint.color = base.copy(alpha = (base.alpha * layer.alpha).coerceIn(0f, 1f)).toArgb()
        val spread = with(scope) { layer.spread.toPx() }
        val offsetY = with(scope) { layer.offsetY.toPx() }
        val outline = shape.createOutline(scope.size, scope.layoutDirection, scope)
        scope.drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            when (outline) {
                is Outline.Rounded -> {
                    val roundRect = outline.roundRect
                    rect.set(
                        roundRect.left - spread,
                        roundRect.top - spread + offsetY,
                        roundRect.right + spread,
                        roundRect.bottom + spread + offsetY,
                    )
                    native.drawRoundRect(
                        rect,
                        (roundRect.topLeftCornerRadius.x + spread).coerceAtLeast(0f),
                        (roundRect.topLeftCornerRadius.y + spread).coerceAtLeast(0f),
                        paint,
                    )
                }

                is Outline.Rectangle -> {
                    rect.set(
                        outline.rect.left - spread,
                        outline.rect.top - spread + offsetY,
                        outline.rect.right + spread,
                        outline.rect.bottom + spread + offsetY,
                    )
                    native.drawRect(rect, paint)
                }

                is Outline.Generic -> {
                    native.save()
                    native.translate(0f, offsetY)
                    native.drawPath(outline.path.asAndroidPath(), paint)
                    native.restore()
                }
            }
        }
    }
}
