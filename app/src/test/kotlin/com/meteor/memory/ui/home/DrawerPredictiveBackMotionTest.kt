package com.meteor.memory.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerPredictiveBackMotionTest {

    @Test
    fun `panel tracks progress leftward and rests at its origin`() {
        assertEquals(0f, drawerBackPanelTranslation(0f, 900f), 0f)
        assertEquals(-450f, drawerBackPanelTranslation(0.5f, 900f), 0f)
        assertEquals(-900f, drawerBackPanelTranslation(1f, 900f), 0f)
    }

    @Test
    fun `progress outside unit range and NaN never push the panel past its bounds`() {
        assertEquals(0f, normalizeDrawerBackProgress(-0.2f), 0f)
        assertEquals(1f, normalizeDrawerBackProgress(1.4f), 0f)
        assertEquals(0f, normalizeDrawerBackProgress(Float.NaN), 0f)
        assertEquals(-900f, drawerBackPanelTranslation(2f, 900f), 0f)
    }

    @Test
    fun `scrim fades in step with gesture progress and never goes negative`() {
        assertEquals(0.32f, DRAWER_SCRIM_ALPHA, 0f)
        assertEquals(DRAWER_SCRIM_ALPHA, drawerBackScrimAlpha(0f), 0f)
        assertEquals(DRAWER_SCRIM_ALPHA / 2f, drawerBackScrimAlpha(0.5f), 0f)
        assertEquals(0f, drawerBackScrimAlpha(1f), 0f)
        assertEquals(0f, drawerBackScrimAlpha(1.5f), 0f)
    }
}
