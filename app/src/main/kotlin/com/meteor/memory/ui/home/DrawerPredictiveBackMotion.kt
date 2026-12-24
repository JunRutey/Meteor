package com.meteor.memory.ui.home

/** Resting opacity of the drawer scrim (ADR-071 §二.3). */
internal const val DRAWER_SCRIM_ALPHA = 0.32f

/** Clamps system gesture progress into the transition's 0..1 range. */
internal fun normalizeDrawerBackProgress(progress: Float): Float =
    if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)

/** The left-anchored drawer panel returns to its left origin as progress grows. */
internal fun drawerBackPanelTranslation(progress: Float, panelWidthPx: Float): Float =
    -normalizeDrawerBackProgress(progress) * panelWidthPx

/** Scrim opacity tied to gesture progress so releasing back leaves no dim flash. */
internal fun drawerBackScrimAlpha(progress: Float): Float =
    DRAWER_SCRIM_ALPHA * (1f - normalizeDrawerBackProgress(progress))
