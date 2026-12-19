package com.meteor.memory.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.meteor.memory.core.ui.MeteorBackdropState
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorBackdropBlur
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.ui.theme.Accent

/**
 * A bar that floats above the page instead of being welded to its bottom edge.
 *
 * It is the app's one bottom-bar surface: the top rung of the elevation ladder
 * and an `outlineVariant` hairline — the same vocabulary as [MeteorCard], so
 * the bar reads as one more surface resting on the page. Its outline is the
 * caller's [shape]: the home bar is a full capsule, a wider bar would use
 * [MeteorRadii.sheet].
 *
 * With a [backdrop] whose state is active — the blur switch is on and the device
 * is on Android 12 or newer — the bar becomes glass: the content behind it is
 * drawn blurred, and the surface colour goes translucent over it so the page
 * shows through. Without one it is the opaque card it has always been, on every
 * API level.
 *
 * The caller owns the bar's height and its content; this only owns the surface.
 * The bar **wraps its content**: a capsule with two or three items should be as
 * wide as those items, and a caller that wants a full-width bar says so with
 * `Modifier.fillMaxWidth()`.
 *
 * @param backdrop the state whose source is the content behind the bar, or
 *   `null` for an opaque bar.
 * @param accent whose hue the shadow carries; `null` uses the scheme's primary.
 * @param glassAlpha how much of the surface colour sits over the blurred
 *   backdrop. Lower is more glass and less contrast for the labels on top.
 */
@Composable
fun MeteorFloatingBar(
    modifier: Modifier = Modifier,
    backdrop: MeteorBackdropState? = null,
    accent: Accent? = null,
    shape: Shape = RoundedCornerShape(MeteorRadii.sheet),
    glassAlpha: Float = 0.66f,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = backdrop?.active == true
    Box(
        modifier
            .meteorDepth(
                level = MeteorDepthLevel.Floating,
                shape = shape,
                tint = accent?.base ?: scheme.primary,
            )
            .clip(shape)
            // An opaque base under the glass: the shadow is drawn behind this
            // node, and until the blurred backdrop is recorded there is nothing
            // between it and the translucent surface colour, so the shadow would
            // show through the bar for a frame. The base is invisible once the
            // blur paints over it.
            .background(scheme.surface)
            .then(if (glass) Modifier.meteorBackdropBlur(backdrop!!) else Modifier)
            .background(
                if (glass) scheme.surface.copy(alpha = glassAlpha) else scheme.surface,
            )
            .border(
                border = BorderStroke(
                    width = 1.dp,
                    // A hairline over glass has to carry its own contrast: the
                    // edge it draws on is no longer a solid fill.
                    color = if (glass) {
                        scheme.outlineVariant.copy(alpha = 0.8f)
                    } else {
                        scheme.outlineVariant
                    },
                ),
                shape = shape,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
