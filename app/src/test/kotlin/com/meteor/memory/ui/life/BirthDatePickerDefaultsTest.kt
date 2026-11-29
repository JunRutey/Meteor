package com.meteor.memory.ui.life

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BirthDatePickerDefaultsTest {

    @Test
    fun `a picker without a saved birth date starts on the gregorian calendar`() {
        assertFalse(initialCalendarIsLunar(null))
    }

    @Test
    fun `a saved solar birth date reopens on the gregorian calendar`() {
        assertFalse(initialCalendarIsLunar(BirthProfile.Solar(LocalDate.of(2001, 2, 3))))
    }

    @Test
    fun `a saved lunar birth date reopens on the lunar calendar`() {
        assertTrue(
            initialCalendarIsLunar(
                BirthProfile.Lunar(
                    year = 2023,
                    month = 2,
                    day = 5,
                    leapMonth = true,
                    gregorianDate = LocalDate.of(2023, 3, 26),
                )
            )
        )
    }
}
