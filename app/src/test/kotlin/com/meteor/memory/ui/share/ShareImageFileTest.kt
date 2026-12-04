package com.meteor.memory.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ShareImageFileTest {

    private val date: LocalDate = LocalDate.of(2025, 3, 14)

    @Test
    fun `suggested name carries the diary day`() {
        assertEquals("Meteor-2025-03-14.png", ShareImageFile.suggestedName(date))
    }

    @Test
    fun `cache name is png and keeps the diary day`() {
        val name = ShareImageFile.cacheFileName(date, 1_700_000_000_123L)
        assertEquals("meteor-diary-2025-03-14-1700000000123.png", name)
    }

    @Test
    fun `two shares of the same day never collide`() {
        val first = ShareImageFile.cacheFileName(date, 1L)
        val second = ShareImageFile.cacheFileName(date, 2L)
        assertNotEquals(first, second)
    }

    @Test
    fun `names stay filesystem safe for every date`() {
        val name = ShareImageFile.suggestedName(LocalDate.of(2025, 12, 31))
        assertTrue(name.all { it.isLetterOrDigit() || it == '-' || it == '.' })
    }
}
