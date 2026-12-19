package com.meteor.memory.feature.calendar

import com.meteor.memory.core.storage.Mood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The calendar's pure rules.
 *
 * `feature-calendar` was the only module with no tests at all, while also being
 * the app's start destination. These three functions are what a day cell renders
 * from, so they are the part worth pinning down before touching that screen.
 */
class CalendarRulesTest {

    // --- weekend ----------------------------------------------------------

    @Test
    fun `saturday and sunday are the weekend`() {
        // 2026-11-14 is a Saturday, 2026-11-15 a Sunday.
        assertTrue(CalendarRules.isWeekend(LocalDate.of(2026, 11, 14)))
        assertTrue(CalendarRules.isWeekend(LocalDate.of(2026, 11, 15)))
    }

    @Test
    fun `monday through friday are not`() {
        (9..13).forEach { day ->
            assertFalse(
                "2026-11-$day should be a weekday",
                CalendarRules.isWeekend(LocalDate.of(2026, 11, day)),
            )
        }
    }

    // --- hue --------------------------------------------------------------

    @Test
    fun `a day always gets the same hue`() {
        val date = LocalDate.of(2026, 11, 15)

        // The seed is the date itself, so this must hold across calls — otherwise
        // every recomposition would repaint the grid.
        repeat(20) {
            assertEquals(CalendarRules.hueIndex(date), CalendarRules.hueIndex(date))
        }
    }

    @Test
    fun `the hue index is always in range`() {
        var date = LocalDate.of(2020, 1, 1)
        repeat(400) {
            val index = CalendarRules.hueIndex(date)
            assertTrue("index $index out of range", index in 0 until CalendarRules.HUE_COUNT)
            date = date.plusDays(1)
        }
    }

    @Test
    fun `neighbouring days are not forced onto one hue`() {
        // Not a distribution test: it only guards against a seed that ignores the
        // date entirely (e.g. always returning 0), which would silently flatten
        // the grid to one colour.
        val hues = (1..14)
            .map { day -> CalendarRules.hueIndex(LocalDate.of(2026, 11, day)) }
            .toSet()

        assertTrue("two weeks should not all share one hue", hues.size > 1)
    }

    // --- emoji ------------------------------------------------------------

    @Test
    fun `every mood has a face`() {
        // Exhaustive on purpose: `CalendarRules.emoji` is a `when` with no `else`,
        // so adding a Mood breaks compilation there rather than rendering nothing.
        Mood.entries.forEach { mood ->
            assertTrue("${mood.name} has no emoji", CalendarRules.emoji(mood).isNotBlank())
        }
    }

    @Test
    fun `distinct moods get distinct faces`() {
        val faces = Mood.entries.map { CalendarRules.emoji(it) }

        assertEquals(
            "two moods share a face, so the calendar cannot tell them apart",
            Mood.entries.size,
            faces.toSet().size,
        )
    }

    @Test
    fun `happy is the grinning face`() {
        assertEquals("😆", CalendarRules.emoji(Mood.HAPPY))
    }

    // --- mood carousel ----------------------------------------------------

    @Test
    fun `carousel steps through every selected mood`() {
        assertEquals(1, CalendarRules.nextCarouselIndex(0, count = 3))
        assertEquals(2, CalendarRules.nextCarouselIndex(1, count = 3))
    }

    @Test
    fun `carousel wraps from the last mood back to the first`() {
        assertEquals(0, CalendarRules.nextCarouselIndex(2, count = 3))
    }

    @Test
    fun `a lone mood stays put and invalid indices recover to the first`() {
        assertEquals(0, CalendarRules.nextCarouselIndex(0, count = 1))
        assertEquals(0, CalendarRules.nextCarouselIndex(5, count = 3))
        assertEquals(0, CalendarRules.nextCarouselIndex(-1, count = 3))
        assertEquals(0, CalendarRules.nextCarouselIndex(1, count = 0))
    }
}
