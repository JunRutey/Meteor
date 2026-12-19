package com.meteor.memory.core.notify

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderChannelPolicyTest {

    @Test
    fun `fresh install gets a high heads-up channel and a default quiet channel`() {
        assertEquals(NotificationImportance.HIGH, ReminderChannelPolicy.headsUpImportance(null))
        assertEquals(NotificationImportance.DEFAULT, ReminderChannelPolicy.quietImportance(null))
    }

    @Test
    fun `heads-up defaults to the channel selected by the default-on switch`() {
        assertEquals(
            ReminderChannelPolicy.DAILY_REMINDER_HEADS_UP,
            ReminderChannelPolicy.channelId(ReminderKind.DAILY_REMINDER, headsUp = true),
        )
        assertEquals(
            ReminderChannelPolicy.QUESTION_HEADS_UP,
            ReminderChannelPolicy.channelId(ReminderKind.QUESTIONS, headsUp = true),
        )
    }

    @Test
    fun `turning heads-up off selects the quiet channel without changing the heads-up channel`() {
        assertEquals(
            ReminderChannelPolicy.DAILY_REMINDER_QUIET,
            ReminderChannelPolicy.channelId(ReminderKind.DAILY_REMINDER, headsUp = false),
        )
        assertEquals(
            ReminderChannelPolicy.QUESTION_QUIET,
            ReminderChannelPolicy.channelId(ReminderKind.QUESTIONS, headsUp = false),
        )
    }

    @Test
    fun `a muted legacy channel stays muted on both replacement channels`() {
        assertEquals(
            NotificationImportance.NONE,
            ReminderChannelPolicy.headsUpImportance(NotificationImportance.NONE),
        )
        assertEquals(
            NotificationImportance.NONE,
            ReminderChannelPolicy.quietImportance(NotificationImportance.NONE),
        )
    }

    @Test
    fun `a legacy heads-up choice keeps its high importance`() {
        assertEquals(
            NotificationImportance.HIGH,
            ReminderChannelPolicy.headsUpImportance(NotificationImportance.HIGH),
        )
        assertEquals(
            NotificationImportance.DEFAULT,
            ReminderChannelPolicy.quietImportance(NotificationImportance.HIGH),
        )
    }

    @Test
    fun `a user-lowered legacy channel is never raised back to heads-up`() {
        assertEquals(
            NotificationImportance.DEFAULT,
            ReminderChannelPolicy.headsUpImportance(NotificationImportance.DEFAULT),
        )
        assertEquals(
            NotificationImportance.LOW,
            ReminderChannelPolicy.headsUpImportance(NotificationImportance.LOW),
        )
        assertEquals(
            NotificationImportance.MIN,
            ReminderChannelPolicy.headsUpImportance(NotificationImportance.MIN),
        )
    }

    @Test
    fun `the quiet channel preserves lower legacy importance and caps default at default`() {
        assertEquals(
            NotificationImportance.DEFAULT,
            ReminderChannelPolicy.quietImportance(NotificationImportance.DEFAULT),
        )
        assertEquals(
            NotificationImportance.LOW,
            ReminderChannelPolicy.quietImportance(NotificationImportance.LOW),
        )
        assertEquals(
            NotificationImportance.MIN,
            ReminderChannelPolicy.quietImportance(NotificationImportance.MIN),
        )
    }
}
