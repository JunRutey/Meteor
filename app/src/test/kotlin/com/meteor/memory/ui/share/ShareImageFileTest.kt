package com.meteor.memory.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ShareImageFileTest {

    private val date: LocalDate = LocalDate.of(2025, 3, 14)

    @Test
    fun `single page keeps the plain name`() {
        assertEquals("Meteor-2025-03-14.png", ShareImageFile.suggestedName(date, 1, 0))
    }

    @Test
    fun `multi page names carry the page number`() {
        assertEquals("Meteor-2025-03-14-1.png", ShareImageFile.suggestedName(date, 3, 0))
        assertEquals("Meteor-2025-03-14-3.png", ShareImageFile.suggestedName(date, 3, 2))
    }

    @Test
    fun `cache names are png and carry page number only when needed`() {
        assertEquals(
            "meteor-diary-2025-03-14-1700000000123.png",
            ShareImageFile.cacheFileName(date, 1_700_000_000_123L, 1, 0),
        )
        assertEquals(
            "meteor-diary-2025-03-14-1700000000123-2.png",
            ShareImageFile.cacheFileName(date, 1_700_000_000_123L, 3, 1),
        )
    }

    @Test
    fun `two shares of the same day never collide`() {
        val first = ShareImageFile.cacheFileName(date, 1L, 1, 0)
        val second = ShareImageFile.cacheFileName(date, 2L, 1, 0)
        assertNotEquals(first, second)
    }

    @Test
    fun `names stay filesystem safe for every date`() {
        val name = ShareImageFile.suggestedName(LocalDate.of(2025, 12, 31), 2, 1)
        assertTrue(name.all { it.isLetterOrDigit() || it == '-' || it == '.' })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `page index out of range is rejected`() {
        ShareImageFile.suggestedName(date, 2, 2)
    }

    @Test
    fun `unique name keeps an unused name untouched`() {
        assertEquals("a.png", ShareImageFile.uniqueName("a.png") { false })
    }

    @Test
    fun `unique name appends an index when the name is taken`() {
        val taken = setOf("a.png", "a-1.png")
        assertEquals("a-2.png", ShareImageFile.uniqueName("a.png") { it in taken })
    }

    @Test
    fun `unique name splits at the last dot`() {
        assertEquals(
            "Meteor-2025-03-14-1.png",
            ShareImageFile.uniqueName("Meteor-2025-03-14.png") { it == "Meteor-2025-03-14.png" },
        )
    }
}
