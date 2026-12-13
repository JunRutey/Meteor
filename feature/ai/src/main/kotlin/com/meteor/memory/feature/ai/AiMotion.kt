package com.meteor.memory.feature.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Global motion switch for the AI surfaces (docs/DEVELOPMENT.md §15.3).
 *
 * `:app` owns the setting and reads it from `AppSettings.animationsEnabled`, but
 * a feature module must not depend on `:app` (R1), so the value arrives as an
 * [AiScreen] parameter and is published here for everything below it.
 *
 * A local rather than a parameter on every composable: `AiChrome` alone holds a
 * dozen internal sheets, rows and chips, and threading a boolean through all of
 * them would add an argument to each signature while telling the reader nothing
 * about that composable's actual responsibility. The same reasoning, and the
 * same shape, as `LocalMediaHost` in `:feature-media` (ADR-053 §六).
 *
 * Defaults to `true`: an unwrapped tree (a preview, a test) keeps the shipped
 * behaviour instead of silently losing every transition.
 */
internal val LocalAiAnimationsEnabled = staticCompositionLocalOf { true }

/** Installs the motion switch for every AI composable below [content]. */
@Composable
internal fun ProvideAiAnimationsEnabled(enabled: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAiAnimationsEnabled provides enabled, content = content)
}
