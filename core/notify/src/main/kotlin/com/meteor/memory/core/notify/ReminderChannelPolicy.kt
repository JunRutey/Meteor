package com.meteor.memory.core.notify

/**
 * The two person-facing reminder families. Each family owns a heads-up channel
 * and a quiet channel, so the in-app 「悬浮通知」 choice never has to mutate a
 * channel the user may already have customised in system settings.
 */
enum class ReminderKind {
    DAILY_REMINDER,
    QUESTIONS,
}

/**
 * Channel importance expressed without Android framework types, so the
 * migration rules stay JVM-unit-testable.
 *
 * The declaration order matches the platform constants; [NotificationChannels]
 * still maps explicitly instead of casting ordinals.
 */
enum class NotificationImportance {
    NONE,
    MIN,
    LOW,
    DEFAULT,
    HIGH,
}

/**
 * Pure policy for the versioned reminder channels (ADR-087).
 *
 * Android 8+ makes channel importance immutable after creation, and Xiaomi
 * HyperOS follows the same rule. A build therefore cannot "turn on" heads-up on
 * an existing channel by calling createNotificationChannel again. New v3
 * channels are created once; the legacy v2 channel is only used as the source
 * of the user's choices, never bypassed.
 */
object ReminderChannelPolicy {
    const val DAILY_REMINDER_HEADS_UP = "meteor.daily_reminder.heads_up.v3"
    const val DAILY_REMINDER_QUIET = "meteor.daily_reminder.quiet.v3"
    const val QUESTION_HEADS_UP = "meteor.questions.heads_up.v3"
    const val QUESTION_QUIET = "meteor.questions.quiet.v3"

    /**
     * The heads-up channel defaults to HIGH. A legacy channel that the user
     * already lowered or muted is copied at that lower importance: a fresh
     * channel must not silently override an explicit system choice.
     */
    fun headsUpImportance(legacy: NotificationImportance?): NotificationImportance =
        legacy ?: NotificationImportance.HIGH

    /**
     * The quiet channel never rises above DEFAULT, and still respects a legacy
     * choice of LOW, MIN or NONE.
     */
    fun quietImportance(legacy: NotificationImportance?): NotificationImportance =
        when (legacy) {
            null,
            NotificationImportance.HIGH,
            NotificationImportance.DEFAULT,
            -> NotificationImportance.DEFAULT

            NotificationImportance.LOW -> NotificationImportance.LOW
            NotificationImportance.MIN -> NotificationImportance.MIN
            NotificationImportance.NONE -> NotificationImportance.NONE
        }

    fun channelId(kind: ReminderKind, headsUp: Boolean): String =
        when (kind) {
            ReminderKind.DAILY_REMINDER -> if (headsUp) {
                DAILY_REMINDER_HEADS_UP
            } else {
                DAILY_REMINDER_QUIET
            }

            ReminderKind.QUESTIONS -> if (headsUp) {
                QUESTION_HEADS_UP
            } else {
                QUESTION_QUIET
            }
        }
}
