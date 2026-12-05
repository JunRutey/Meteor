package com.meteor.memory.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meteor.memory.R
import com.meteor.memory.feature.settings.PaletteOption

/**
 * Turns the palette registry into the rows the appearance screen offers.
 *
 * The split exists because of R1: the palettes are `ColorScheme`s and live in
 * `:app`, while the picker is a `feature-settings` component that must not
 * depend on the app. So `:app` resolves each palette into a plain
 * [PaletteOption] — id, localized label, three preview swatches — and the
 * feature module only draws what it is given.
 *
 * The swatches always come from the **light** scheme: the picker previews a
 * palette, not the current mode, and a light swatch row is legible in both
 * themes.
 */
@Composable
fun rememberPaletteOptions(): List<PaletteOption> = MeteorPaletteId.entries.map { id ->
    val light = id.palette.light
    PaletteOption(
        id = id.name,
        label = stringResource(paletteLabelRes(id)),
        primary = light.primary,
        secondary = light.secondary,
        tertiary = light.tertiary,
    )
}

/**
 * The user-facing name of a palette.
 *
 * Kept next to the registry rather than in the enum so the enum stays a pure
 * data type: a palette is identified by its id, and its label is a resource
 * that only a composable can resolve.
 */
private fun paletteLabelRes(id: MeteorPaletteId): Int = when (id) {
    MeteorPaletteId.MIST_BLUE -> R.string.palette_mist_blue
    MeteorPaletteId.CORAL_DAWN -> R.string.palette_coral_dawn
    MeteorPaletteId.FOREST -> R.string.palette_forest
    MeteorPaletteId.DUSK_VIOLET -> R.string.palette_dusk_violet
    MeteorPaletteId.OCEAN -> R.string.palette_ocean
    MeteorPaletteId.INK_GOLD -> R.string.palette_ink_gold
}

/**
 * Resolves a persisted palette id.
 *
 * An unknown or blank name falls back to the default rather than throwing: the
 * value may come from a backup written by a newer build, and a theme that
 * cannot be resolved would leave the app unthemed.
 */
fun resolvePaletteId(stored: String?): MeteorPaletteId = MeteorPaletteId.fromName(stored)
