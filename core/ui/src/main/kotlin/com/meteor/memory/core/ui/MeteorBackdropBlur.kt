package com.meteor.memory.core.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import kotlin.math.roundToInt

/**
 * The master switch for the backdrop blur, the same shape as [LocalShadowsEnabled].
 *
 * `true` by default, so a module that has not been wired to the user's preference
 * still renders the intended UI; the host provides the real value from the
 * settings once, at the theme. When it is `false` — or the device is older than
 * Android 12, where a `RenderEffect` is silently ignored — [rememberMeteorBackdropState]
 * hands out a state with no layer at all, and both modifiers return the receiver
 * unchanged: nothing is recorded, nothing is drawn, and surfaces stay the opaque
 * cards they have always been.
 */
val LocalBlurEnabled: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { true }

/**
 * True where a backdrop blur can actually be drawn.
 *
 * `RenderEffect` is an Android 12 (API 31) feature; below it the framework
 * accepts the effect and ignores it, which would leave the *unblurred* copy of
 * the page painted under a translucent surface. So the whole feature is gated
 * here rather than degrading to something that looks like a bug.
 */
val isBackdropBlurSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * How far a Gaussian blur visibly reaches past its own outline, in sigmas.
 *
 * Three sigmas is where the falloff is below one 8-bit step, so recording more
 * than that around a surface adds pixels to the offscreen buffer and nothing to
 * the picture.
 */
private const val BLUR_REACH_SIGMAS = 3f

/** Default blur radius of a floating surface: strong enough to read as glass. */
private val DEFAULT_BLUR_RADIUS = 24.dp

/**
 * One surface that wants the blurred backdrop behind it.
 *
 * [bounds] and [origin] are written by the effect modifier's layout pass and
 * read by the source's draw pass; they are snapshot state so that a surface
 * which moves (a drawer sliding in, a bar that animates) invalidates the draw
 * that consumed the old value instead of waiting for the next unrelated redraw.
 */
@Stable
internal class MeteorBackdropRequest {
    val bounds = mutableStateOf(Rect.Zero)
    val origin = mutableStateOf(Offset.Unspecified)
}

/**
 * The link between one piece of content and the surfaces floating above it.
 *
 * Created by [rememberMeteorBackdropState] and shared by exactly one
 * [meteorBackdropSource] (the content) and any number of [meteorBackdropBlur]
 * (the surfaces). The content is recorded into a single [GraphicsLayer]; every
 * surface then draws that one layer, translated so the pixel under it lines up
 * and blurred on the way out.
 */
@Stable
class MeteorBackdropState internal constructor(
    internal val layer: GraphicsLayer?,
    internal val radiusPx: Float,
) {
    /** False when the blur is switched off or unsupported; both modifiers then no-op. */
    val active: Boolean get() = layer != null

    /** Window position and size of the source, written on its layout pass. */
    internal val sourceOrigin = mutableStateOf(Offset.Unspecified)
    internal val sourceSize = mutableStateOf(IntSize.Zero)

    /** Every surface currently asking for the backdrop, in composition order. */
    internal val requests = mutableListOf<MeteorBackdropRequest>()

    /**
     * The region of the last recording, in source-local pixels; `null` until the
     * source has drawn once. A plain field, not snapshot state: it is written
     * and read inside the same draw pass, and making it observable would
     * invalidate the very draw that is consuming it.
     */
    internal var recorded: IntRect? = null

    /** The one effect instance the layer carries, so the setter stays a no-op. */
    internal val blur: BlurEffect = BlurEffect(radiusPx, radiusPx, TileMode.Clamp)
}

/**
 * Remembers the state shared by one source and the surfaces floating over it.
 *
 * @param radius blur radius of every surface on this state. One radius per
 *   state because they all share one layer; a surface that needs another
 *   strength wants its own state.
 */
@Composable
fun rememberMeteorBackdropState(radius: Dp = DEFAULT_BLUR_RADIUS): MeteorBackdropState {
    val enabled = LocalBlurEnabled.current && isBackdropBlurSupported
    // Conditional on purpose: an unused layer still holds a display list, and a
    // user who turned the blur off should not pay for one.
    val layer = if (enabled) rememberGraphicsLayer() else null
    val density = LocalDensity.current
    return remember(layer, radius, density) {
        MeteorBackdropState(layer, with(density) { radius.toPx() }.coerceAtLeast(1f))
    }
}

/**
 * Marks this node as the content that [meteorBackdropBlur] surfaces see through.
 *
 * **The source must be an opaque, complete page.** The recorded layer is what
 * the surface actually displays behind its translucent colour; it does not
 * erase the original pixels underneath. If only transparent foreground content
 * (text, cards on nothing) is recorded, the layer has holes, the original page
 * stays visible through the surface, and the result reads as a plain
 * see-through panel with unblurred text ghosting under it. Paint the page's
 * opaque background *inside* the recorded node — put this modifier **before**
 * `background` / `Surface` in the chain, not after it — and include every
 * region a surface can cover (a drawer reaching up over the header needs the
 * header recorded too). Recording only the backdrop colour and aurora, with the
 * page's foreground painted over it, leaves the foreground out of the layer.
 * The layer has to hold the whole flattened page: backdrop colour, aurora and
 * foreground together.
 *
 * **Cost.** The node's content is recorded into a second display list on every
 * frame it draws, but only the region the surfaces actually cover (plus the
 * blur's reach) is recorded, so the offscreen buffer the blur renders into is
 * as small as the surfaces are. With no surface on screen nothing is recorded
 * at all.
 *
 * **Do not put a blurring surface inside the source.** The surface would be
 * recorded into the layer it is then drawn from, and the bar would blur itself.
 * Keep them siblings (or later descendants outside the source), never children
 * of the source node.
 */
@Composable
fun Modifier.meteorBackdropSource(state: MeteorBackdropState): Modifier {
    if (!state.active) return this
    return this
        .onGloballyPositioned { coordinates ->
            state.sourceOrigin.value = coordinates.positionInWindow()
            state.sourceSize.value = coordinates.size
        }
        .drawWithContent {
            val region = backdropRegion(
                sourceOrigin = state.sourceOrigin.value,
                sourceSize = state.sourceSize.value,
                requests = state.requests.map { it.bounds.value },
                marginPx = state.radiusPx * BLUR_REACH_SIGMAS,
            )
            if (region != null) {
                // `record` here is DrawScope's own, not the GraphicsLayer member:
                // only that one retargets the canvas *and* keeps the node being
                // drawn, so `drawContent()` below lands in the layer instead of
                // on the screen.
                state.layer!!.record(region.size) {
                    translate(-region.left.toFloat(), -region.top.toFloat()) {
                        this@drawWithContent.drawContent()
                    }
                }
                state.recorded = region
            }
            drawContent()
        }
}

/**
 * Draws the recorded [state] source, blurred, behind this node's own content.
 *
 * **Placement.** Put this *after* `clip` and *before* `background`, so the
 * backdrop is cut to the surface's outline and the surface's own translucent
 * colour is painted over it. Like [meteorDepth] it must not sit inside a parent
 * that clips to a smaller rectangle.
 *
 * With [MeteorBackdropState.active] false — the switch is off, or the device is
 * older than Android 12 — the receiver is returned unchanged and the surface
 * keeps its opaque background.
 */
@Composable
fun Modifier.meteorBackdropBlur(state: MeteorBackdropState): Modifier {
    if (!state.active) return this
    val request = remember(state) { MeteorBackdropRequest() }
    DisposableEffect(state, request) {
        state.requests += request
        onDispose { state.requests -= request }
    }
    return this
        .onGloballyPositioned { coordinates ->
            request.origin.value = coordinates.positionInWindow()
            request.bounds.value = coordinates.boundsInWindow()
        }
        .drawBehind {
            val layer = state.layer ?: return@drawBehind
            val region = state.recorded ?: return@drawBehind
            val origin = request.origin.value
            if (origin == Offset.Unspecified) return@drawBehind
            val source = state.sourceOrigin.value
            if (source == Offset.Unspecified) return@drawBehind
            layer.renderEffect = state.blur
            // The layer holds source-local pixels, so it is drawn where the
            // recorded region sits relative to this node.
            layer.topLeft = IntOffset(
                (source.x + region.left - origin.x).roundToInt(),
                (source.y + region.top - origin.y).roundToInt(),
            )
            drawLayer(layer)
        }
}

/**
 * The part of the source that has to be recorded for [requests], or `null` when
 * there is nothing to record.
 *
 * The union of the surfaces' bounds (in window coordinates) is moved into the
 * source's own coordinates, grown by [marginPx] so the blur has real pixels to
 * sample near a surface's edge instead of the recording's own boundary, and
 * clamped to the source: outside it there is nothing to record, and a blur
 * sampling past it would only smear the edge.
 *
 * Pure, so the geometry is unit-testable without a composition.
 */
internal fun backdropRegion(
    sourceOrigin: Offset,
    sourceSize: IntSize,
    requests: List<Rect>,
    marginPx: Float,
): IntRect? {
    if (sourceSize.width <= 0 || sourceSize.height <= 0) return null
    if (sourceOrigin == Offset.Unspecified) return null
    var left = Float.POSITIVE_INFINITY
    var top = Float.POSITIVE_INFINITY
    var right = Float.NEGATIVE_INFINITY
    var bottom = Float.NEGATIVE_INFINITY
    for (request in requests) {
        if (request.isEmpty) continue
        if (request.left < left) left = request.left
        if (request.top < top) top = request.top
        if (request.right > right) right = request.right
        if (request.bottom > bottom) bottom = request.bottom
    }
    if (left >= right || top >= bottom) return null
    val grown = Rect(
        left = left - sourceOrigin.x - marginPx,
        top = top - sourceOrigin.y - marginPx,
        right = right - sourceOrigin.x + marginPx,
        bottom = bottom - sourceOrigin.y + marginPx,
    )
    val source = Rect(0f, 0f, sourceSize.width.toFloat(), sourceSize.height.toFloat())
    val clipped = grown.intersect(source)
    if (clipped.isEmpty) return null
    return clipped.roundToIntRect()
}
