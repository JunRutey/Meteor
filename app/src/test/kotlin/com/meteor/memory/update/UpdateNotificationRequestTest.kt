package com.meteor.memory.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateNotificationRequestTest {

    @Test
    fun `a notification tap is consumed exactly once`() {
        val request = UpdateNotificationRequest()

        assertNull(request.consume())
        request.request()
        assertEquals(1L, request.consume())
        assertNull(request.consume())
    }

    @Test
    fun `repeated taps before consumption are not lost`() {
        val request = UpdateNotificationRequest()

        request.request()
        request.request()

        assertEquals(2L, request.consume())
        assertNull(request.consume())
    }
}
