package com.meteor.memory.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.meteor.memory.core.ui.LocalShadowsEnabled
import com.meteor.memory.core.ui.LocalBlurEnabled
import com.meteor.memory.feature.settings.HapticStrength

/**
 * Global animation gate (archive R11).
 *
 * When the user turns animations off, every screen must read this local and
 * skip transitions / list animations / emoji bounces.
 */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

/**
 * True when Material You wallpaper colours are actually driving the scheme.
 *
 * A screen that paints a decorative background must check this: a hand-tuned
 * gradient only belongs to the palette it was drawn for, so under dynamic colour
 * it has to be replaced by a scheme-derived one instead of staying blue.
 */
val LocalDynamicColorEnabled = staticCompositionLocalOf { false }

/**
 * The accent roles of the active palette.
 *
 * Read this instead of reaching for `MaterialTheme.colorScheme.tertiary` when
 * the job is "tint this category": the six roles are the palette's own
 * vocabulary, they are resolved for dynamic colour as well as for every shipped
 * palette, and a screen never has to branch on [LocalDynamicColorEnabled] just
 * to pick a tint.
 */
val LocalAccents = staticCompositionLocalOf { MeteorPaletteId.Default.palette.lightAccents }

/**
 * The id of the palette currently driving the theme.
 *
 * Only a palette picker needs this; everything else reads [LocalAccents].
 */
val LocalPaletteId = staticCompositionLocalOf { MeteorPaletteId.Default }

private val MeteorShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
)

/**
 * The app's theme: a [MeteorPaletteId] resolved into a Material scheme, the
 * palette's accent roles, and the motion gate.
 *
 * The palette is a parameter rather than a constant so a palette picker can
 * pass the user's choice and every screen re-tints without knowing a switch
 * happened. [dynamicColor] overrides it entirely on Android 12+, which is what
 * the Material You preference has always meant here.
 *
 * [dynamicFlow] is orthogonal to both: it does not change *which* palette is
 * active, only whether its hues keep drifting. See [DynamicFlow].
 *
 * [hapticsEnabled] and [hapticsStrength] drive the app-owned haptic engine
 * ([AndroidMeteorHapticFeedback]), which addresses the vibrator directly and
 * is intentionally independent from the system haptic toggle.
 */
@Composable
fun MeteorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    animationsEnabled: Boolean = true,
    shadowsEnabled: Boolean = true,
    /** Backdrop blur on floating surfaces; ignored below Android 12. */
    blurEnabled: Boolean = true,
    hapticsEnabled: Boolean = true,
    hapticsStrength: HapticStrength = HapticStrength.MEDIUM,
    /** Material You wallpaper colours; ignored below Android 12. */
    dynamicColor: Boolean = false,
    /** Which shipped palette to use when [dynamicColor] is off. */
    palette: MeteorPaletteId = MeteorPaletteId.Default,
    /** 动态流光: let the palette's hues drift instead of sitting still. */
    dynamicFlow: Boolean = false,
    /** Multiplier on top of the system font scale. 1f = follow the system. */
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val scaledDensity = remember(density, fontScale) {
        Density(density = density.density, fontScale = density.fontScale * fontScale)
    }

    val context = LocalContext.current
    val dynamicColorActive = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val baseScheme = remember(context, darkTheme, dynamicColorActive, palette) {
        when {
            dynamicColorActive -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            else -> palette.palette.scheme(darkTheme)
        }
    }
    val baseAccents = remember(baseScheme, dynamicColorActive, palette, darkTheme) {
        if (dynamicColorActive) {
            MeteorAccents.fromScheme(baseScheme)
        } else {
            palette.palette.accents(darkTheme)
        }
    }

    // The shift is quantised by `rememberFlowShift`, so this only recomputes
    // when a step is crossed rather than on every frame.
    val flowShift = rememberFlowShift(
        enabled = dynamicFlow,
        animationsEnabled = animationsEnabled,
    )
    val colorScheme = remember(baseScheme, flowShift) { baseScheme.rotateHues(flowShift) }
    val accents = remember(baseAccents, flowShift) { baseAccents.rotateHues(flowShift) }
    val hapticFeedback = remember(context, hapticsEnabled, hapticsStrength) {
        AndroidMeteorHapticFeedback(
            context = context,
            strength = if (hapticsEnabled) hapticsStrength else null,
        )
    }
    val view = LocalView.current

    CompositionLocalProvider(
        LocalAnimationsEnabled provides animationsEnabled,
        LocalShadowsEnabled provides shadowsEnabled,
        LocalBlurEnabled provides blurEnabled,
        LocalMeteorHapticFeedback provides hapticFeedback,
        LocalDynamicColorEnabled provides dynamicColorActive,
        LocalAccents provides accents,
        LocalPaletteId provides palette,
        LocalDensity provides scaledDensity,
    ) {
        // The app paints its own background behind the status/nav bars (edge-to-edge),
        // so the system icons have to follow *this* theme rather than the system one:
        // in light mode the default white icons are invisible against the pale surface.
        val windowContext = LocalContext.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (windowContext as? Activity)?.window ?: return@SideEffect
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }

        MaterialTheme(
            colorScheme = colorScheme,
            shapes = MeteorShapes,
        ) {
            // `MaterialTheme` provides the stock ripple through `LocalIndication`;
            // providing [MeteorPress] inside it replaces that for the whole app, so
            // every `clickable` / `selectable` / `toggleable` gets the rounded wash
            // instead of a ripple clipped to the control's rectangle.
            CompositionLocalProvider(
                LocalIndication provides MeteorPress,
                content = content,
            )
        }
    }
}
