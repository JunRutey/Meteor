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

    @Test
    fun `text depth is two layers plus a lit gradient`() {
        listOf(true, false).forEach { dark ->
            val depth = meteorTextDepth(ink = ink, tint = tint, dark = dark)
            assertTrue(depth.key.offsetY > 0.dp)
            assertTrue(depth.ambient.offsetY > depth.key.offsetY)
            assertTrue(depth.ambient.blur > depth.key.blur)
            assertTrue(depth.key.color.alpha > 0f)
            assertTrue(depth.ambient.color.alpha > 0f)
            assertTrue(depth.key.color.alpha < 1f)
            assertTrue(depth.ambient.color.alpha <= depth.key.color.alpha)
            assertNotEquals(depth.top, depth.bottom)
        }
    }

    @Test
    fun `light mode lights the top of the glyphs and darkens the bottom`() {
        val depth = meteorTextDepth(ink = ink, tint = tint, dark = false)
        assertEquals(tint, depth.top)
        assertTrue(depth.bottom.luminance() < depth.top.luminance())
        // The shadow under a light-mode number is the same tinted ink the
        // surfaces use, so text and cards never disagree about what a shadow is.
        val expected = meteorShadowColor(ink = ink, tint = tint, dark = false)
        assertEquals(expected.red, depth.key.color.red, 0.001f)
        assertEquals(expected.green, depth.key.color.green, 0.001f)
        assertEquals(expected.blue, depth.key.color.blue, 0.001f)
    }

    @Test
    fun `dark mode keeps the glyphs' own value at the bottom`() {
        val depth = meteorTextDepth(ink = ink, tint = tint, dark = true)
        // The page is dark, so the bottom of the glyph must not get darker:
        // that is where the contrast against the page is decided.
        assertEquals(tint, depth.bottom)
        assertTrue(depth.top.luminance() > depth.bottom.luminance())
    }

    @Test
    fun `text geometry scales with size and opacity scales with emphasis`() {
        val reference = meteorTextDepth(ink = ink, tint = tint, dark = false)
        val bigger = meteorTextDepth(ink = ink, tint = tint, dark = false, scale = 2f)
        assertEquals(reference.key.offsetY * 2, bigger.key.offsetY)
        assertEquals(reference.ambient.blur * 2, bigger.ambient.blur)
        // Geometry only: a bigger number must not become a darker one.
        assertEquals(reference.key.color.alpha, bigger.key.color.alpha, 0.0001f)

        val louder = meteorTextDepth(ink = ink, tint = tint, dark = false, emphasis = 2f)
        assertTrue(louder.key.color.alpha > reference.key.color.alpha)
        assertEquals(reference.key.offsetY, louder.key.offsetY)
    }

    @Test
    fun `text opacity never leaves the legal range`() {
        listOf(0f, 0.5f, 1f, 4f, -1f).forEach { emphasis ->
            listOf(true, false).forEach { dark ->
                val depth = meteorTextDepth(ink = ink, tint = tint, dark = dark, emphasis = emphasis)
                assertTrue(depth.key.color.alpha in 0f..1f)
                assertTrue(depth.ambient.color.alpha in 0f..1f)
            }
        }
        listOf(0f, 0.1f, 1f, 9f).forEach { scale ->
            val depth = meteorTextDepth(ink = ink, tint = tint, dark = false, scale = scale)
            assertTrue(depth.key.offsetY >= 0.dp)
            assertTrue(depth.ambient.blur >= 0.dp)
        }
    }

    @Test
    fun `an opaque fill is left alone`() {
        val opaque = Color(0xFF3B589B)
        assertEquals(opaque, meteorOpaque(opaque, Color.White))
    }

    @Test
    fun `a translucent fill keeps its wash but loses its hole`() {
        val wash = tint.copy(alpha = 0.35f)
        val solid = meteorOpaque(wash, Color.White)
        // No hole left for a shadow to show through …
        assertEquals(1f, solid.alpha, 0.0001f)
        // … and the wash still reads as a wash: between the backdrop and the fill.
        assertTrue(solid.red in wash.red..1f)
        assertTrue(solid.blue in wash.blue..1f)
        assertNotEquals(tint, solid)
    }

    @Test
    fun `the backdrop decides what the wash looks like`() {
        val wash = tint.copy(alpha = 0.35f)
        val onLight = meteorOpaque(wash, Color.White)
        val onDark = meteorOpaque(wash, Color(0xFF0F141C))
        assertEquals(1f, onDark.alpha, 0.0001f)
        assertTrue(onLight.luminance() > onDark.luminance())
    }

    @Test
    fun `a fully transparent fill is just the backdrop`() {
        val solid = meteorOpaque(Color.Transparent, Color.White)
        assertEquals(1f, solid.alpha, 0.0001f)
        assertEquals(1f, solid.red, 0.001f)
        assertEquals(1f, solid.green, 0.001f)
        assertEquals(1f, solid.blue, 0.001f)
    }
}
