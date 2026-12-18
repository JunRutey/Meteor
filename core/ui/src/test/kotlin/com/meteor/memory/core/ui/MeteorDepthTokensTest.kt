package com.meteor.memory.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The depth tokens are pure data, so the rules that keep the ladder coherent
 * are pinned here instead of being left to a reviewer's eye.
 */
class MeteorDepthTokensTest {

    private val ink = Color(0xFF1C263B)
    private val tint = Color(0xFF3B589B)

    @Test
    fun `flat draws nothing at all`() {
        listOf(true, false).forEach { dark ->
            val spec = meteorDepthSpec(MeteorDepthLevel.Flat, dark)
            assertFalse(spec.drawsAnything)
            assertEquals(0f, spec.key.alpha, 0f)
            assertEquals(0f, spec.ambient.alpha, 0f)
            assertEquals(0f, spec.rimAlpha, 0f)
        }
    }

    @Test
    fun `every other level draws something`() {
        listOf(
            MeteorDepthLevel.Control,
            MeteorDepthLevel.Card,
            MeteorDepthLevel.Floating,
        ).forEach { level ->
            listOf(true, false).forEach { dark ->
                val spec = meteorDepthSpec(level, dark)
                assertTrue("$level/$dark", spec.drawsAnything)
                assertTrue("$level/$dark", spec.key.sigma > 0.dp)
                assertTrue("$level/$dark", spec.ambient.sigma > 0.dp)
            }
        }
    }

    @Test
    fun `a higher rung is never closer to the page than a lower one`() {
        val ladder = listOf(
            MeteorDepthLevel.Control,
            MeteorDepthLevel.Card,
            MeteorDepthLevel.Floating,
        )
        listOf(true, false).forEach { dark ->
            val specs = ladder.map { meteorDepthSpec(it, dark) }
            specs.zipWithNext().forEach { (lower, higher) ->
                assertTrue("ambient sigma", higher.ambient.sigma > lower.ambient.sigma)
                assertTrue("ambient offset", higher.ambient.offsetY >= lower.ambient.offsetY)
                assertTrue("key sigma", higher.key.sigma >= lower.key.sigma)
            }
        }
    }

    @Test
    fun `no layer is ever opaque`() {
        MeteorDepthLevel.entries.forEach { level ->
            listOf(true, false).forEach { dark ->
                val spec = meteorDepthSpec(level, dark)
                listOf(spec.key.alpha, spec.ambient.alpha, spec.rimAlpha).forEach { alpha ->
                    assertTrue("$level/$dark alpha=$alpha", alpha in 0f..0.7f)
                }
            }
        }
    }

    @Test
    fun `the ambient layer never outweighs the key layer`() {
        MeteorDepthLevel.entries.forEach { level ->
            listOf(true, false).forEach { dark ->
                val spec = meteorDepthSpec(level, dark)
                assertTrue("$level/$dark", spec.ambient.alpha <= spec.key.alpha)
            }
        }
    }

    @Test
    fun `light mode pushes every layer downwards`() {
        MeteorDepthLevel.entries.forEach { level ->
            val spec = meteorDepthSpec(level, dark = false)
            assertTrue("$level", spec.key.offsetY >= 0.dp)
            assertTrue("$level", spec.ambient.offsetY >= spec.key.offsetY)
        }
    }

    @Test
    fun `dark mode glows instead of casting`() {
        MeteorDepthLevel.entries.forEach { level ->
            val light = meteorDepthSpec(level, dark = false)
            val dark = meteorDepthSpec(level, dark = true)
            assertTrue("$level", dark.ambient.sigma >= light.ambient.sigma)
            assertTrue("$level", dark.ambient.offsetY <= light.ambient.offsetY)
            assertTrue("$level", dark.key.offsetY <= light.key.offsetY)
        }
    }

    @Test
    fun `a light-mode shadow is dark but carries the accent's hue`() {
        val shadow = meteorShadowColor(ink = ink, tint = tint, dark = false)
        // Dark enough to read as a shadow …
        assertTrue(shadow.luminance() < 0.2f)
        // … but not the ink itself, which is what a black shadow would be.
        assertNotEquals(ink, shadow)
        val mixed = meteorShadowColor(ink = ink, tint = Color(0xFFA24739), dark = false)
        assertNotEquals(shadow, mixed)
    }

    @Test
    fun `a dark-mode glow is neither black nor white`() {
        val glow = meteorShadowColor(ink = ink, tint = tint, dark = true)
        assertTrue(glow.luminance() > 0.05f)
        assertTrue(glow.luminance() < 0.95f)
        // The ink plays no part in dark mode, so a different ink cannot change it.
        assertEquals(
            glow,
            meteorShadowColor(ink = Color(0xFFE6E9F0), tint = tint, dark = true),
        )
    }

    @Test
    fun `the rim is white in light mode and accent-led in dark mode`() {
        assertEquals(Color.White, meteorRimColor(tint, dark = false))
        val darkRim = meteorRimColor(tint, dark = true)
        assertNotEquals(Color.White, darkRim)
        assertTrue(darkRim.luminance() > tint.luminance())
    }

    @Test
    fun `only surfaces that carry content have a lit edge`() {
        assertEquals(0f, meteorDepthSpec(MeteorDepthLevel.Flat, dark = false).rimAlpha, 0f)
        assertEquals(0f, meteorDepthSpec(MeteorDepthLevel.Control, dark = false).rimAlpha, 0f)
        assertTrue(meteorDepthSpec(MeteorDepthLevel.Card, dark = false).rimAlpha > 0f)
        assertTrue(meteorDepthSpec(MeteorDepthLevel.Floating, dark = true).rimAlpha > 0f)
    }
}
