package com.meteor.memory.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Layout profile derived from the size of the *content area* a screen actually
 * gets, not the raw display size.
 *
 * The app is orientation-unlocked and runs on everything from 320dp split-screen
 * phones to tablets, so fixed vertical stacks and fixed font sizes either clip
 * or stretch. Call [of] from `BoxWithConstraints` and branch on the flags below
 * instead of hardcoding a device class.
 *
 * The thresholds are intentionally in dp rather than aspect ratio alone: a
 * 21:9 tall phone and a 16:9 short phone have similar content widths but very
 * different heights, while a 4:3 tablet and a landscape phone share a wide
 * ratio but need different treatment (two columns vs. two columns *plus* tight
 * vertical rhythm).
 */
@Immutable
data class ScreenProfile(
    /** Room for two side-by-side panels: tablet portrait/landscape, landscape phone, unfolded foldable. */
    val wide: Boolean,
    /** Short viewport (landscape phone, split-screen): compress vertical padding and type. */
    val short: Boolean,
    /** Narrow viewport (small phone, split-screen): shrink the hero number so it never clips. */
    val narrow: Boolean,
    /** Tall portrait viewport: give the hero a little extra top air instead of leaving a blank bottom. */
    val tall: Boolean,
) {
    companion object {
        fun of(width: Dp, height: Dp): ScreenProfile {
            val ratio = if (height > 0.dp) width / height else 1f
            return ScreenProfile(
                wide = width >= 600.dp || (width >= 480.dp && ratio >= 1.05f),
                short = height < 520.dp,
                narrow = width < 340.dp,
                tall = height >= 720.dp && width < 600.dp,
            )
        }
    }
}
