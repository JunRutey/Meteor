package com.meteor.memory.feature.calendar

import com.meteor.memory.core.storage.Mood
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.random.Random

/**
 * The calendar's pure rules, lifted out of `CalendarScreen`.
 *
 * These lived as `private` helpers on the composable file, which meant the one
 * screen that is the app's start destination — and its only module with no tests
 * at all — kept its arithmetic untested. Nothing here touches Compose or
 * Android, so it can be pinned down on the JVM.
 */
internal object CalendarRules {

    /** How many accent hues a day cell can take. */
    const val HUE_COUNT = 3

    /** Saturday or Sunday. The grid starts on Monday, so only the weekday matters. */
    fun isWeekend(date: LocalDate): Boolean =
        date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

    /**
     * Which of the [HUE_COUNT] accents a day wears.
     *
     * Seeded by the date itself, so the same day is always the same hue: a
     * recomposition cannot make it flicker, and leaving the screen and coming
     * back cannot change it. Returning an index rather than a colour keeps the
     * value valid when the theme or dark mode changes.
     */
    fun hueIndex(date: LocalDate): Int = Random(date.toEpochDay()).nextInt(HUE_COUNT)

    /**
     * The face shown for one mood.
     *
     * Emoji rather than text so the calendar reads at a glance, and a `when` with
     * no `else` so adding a `Mood` fails to compile here instead of silently
     * rendering nothing.
     */
    fun emoji(mood: Mood): String = when (mood) {
        Mood.HAPPY -> "😆"
        Mood.CALM -> "😌"
        Mood.EXCITED -> "🤩"
        Mood.TIRED -> "🥱"
        Mood.SAD -> "😵‍💫"
        Mood.ANGRY -> "😡"
        Mood.EMM -> "🥺"
    }

    /**
     * The next front mood in a day cell's carousel.
     *
     * The stored mood list stays in selection order; only the presentation index
     * rotates. Invalid indices fall back to the first mood so a list shrinking
     * under the carousel can never leave it blank.
     */
    fun nextCarouselIndex(current: Int, count: Int): Int =
        if (current in 0 until count && count > 0) (current + 1) % count else 0
}
