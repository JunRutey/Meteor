package com.meteor.memory.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryShareBodyTest {

    @Test
    fun `empty input yields no pages`() {
        val pages = DiaryShareBody.paginate(emptyList(), budgetPx = 100)
        assertEquals(emptyList<IntRange>(), pages.slices)
        assertFalse(pages.truncated)
    }

    @Test
    fun `items within budget share one page`() {
        val pages = DiaryShareBody.paginate(listOf(10, 20, 30), budgetPx = 100)
        assertEquals(listOf(0..2), pages.slices)
        assertFalse(pages.truncated)
    }

    @Test
    fun `overflow starts a new page without splitting a line`() {
        val pages = DiaryShareBody.paginate(listOf(40, 60, 10), budgetPx = 100)
        assertEquals(listOf(0..1, 2..2), pages.slices)
        assertFalse(pages.truncated)
    }

    @Test
    fun `exact fit keeps lines together`() {
        val pages = DiaryShareBody.paginate(listOf(50, 50, 50), budgetPx = 100)
        assertEquals(listOf(0..1, 2..2), pages.slices)
    }

    @Test
    fun `oversized line occupies its own page`() {
        val pages = DiaryShareBody.paginate(listOf(10, 500, 10), budgetPx = 100)
        assertEquals(listOf(0..0, 1..1, 2..2), pages.slices)
        assertFalse(pages.truncated)
    }

    @Test
    fun `page cap truncates the tail`() {
        val pages = DiaryShareBody.paginate(
            heights = List(10) { 60 },
            budgetPx = 100,
            maxPages = 3,
        )
        assertEquals(3, pages.slices.size)
        assertTrue(pages.truncated)
        assertEquals(0..0, pages.slices.first())
    }

    @Test
    fun `page count at the cap exactly is not truncated`() {
        val pages = DiaryShareBody.paginate(
            heights = List(6) { 50 },
            budgetPx = 100,
            maxPages = 3,
        )
        assertEquals(3, pages.slices.size)
        assertFalse(pages.truncated)
        assertEquals(4..5, pages.slices.last())
    }

    @Test
    fun `single oversized line still keeps one line`() {
        val pages = DiaryShareBody.paginate(listOf(500), budgetPx = 100, maxPages = 1)
        assertEquals(listOf(0..0), pages.slices)
        assertFalse(pages.truncated)
    }
}
