package com.meteor.memory.core.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager

/**
 * Registers and migrates every notification channel (ADR-087).
 *
 * Reminder channels are versioned (`v3`). Android 8+ and HyperOS freeze a
 * channel's importance at creation time, so the only public way to make the new
 * default-on heads-up behaviour real is a new channel id. The legacy v2 channel
 * is inspected first: its mute state, importance, sound, vibration, badge and
 * lock-screen visibility are carried over. The legacy channels are deleted only
 * after both replacements exist.
 *
 * The retired AI channel is deleted as well. Nothing in Meteor ever posted to
 * it, so removing it cleans up the system notification settings without
 * touching any user content.
 */
object NotificationChannels {
    /** Low importance: download progress must never ring, vibrate or pop up. */
    const val UPDATES = "meteor.updates"

    private const val LEGACY_AI_MESSAGES = "meteor.ai_messages"
    private val LEGACY_DAILY_REMINDER = listOf(
        "meteor.daily_reminder.v2",
        "meteor.daily_reminder",
    )
    private val LEGACY_QUESTIONS = listOf(
        "meteor.questions.v2",
        "meteor.questions",
    )

    fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)

        ensureReminderChannels(
            manager = manager,
            kind = ReminderKind.DAILY_REMINDER,
            legacyIds = LEGACY_DAILY_REMINDER,
            name = context.getString(R.string.notification_channel_daily_reminder_name),
            description = context.getString(R.string.notification_channel_daily_reminder_description),
            quietName = context.getString(R.string.notification_channel_daily_reminder_quiet_name),
            quietDescription = context.getString(
                R.string.notification_channel_daily_reminder_quiet_description,
            ),
            freshVisibility = Notification.VISIBILITY_PUBLIC,
        )
        ensureReminderChannels(
            manager = manager,
            kind = ReminderKind.QUESTIONS,
            legacyIds = LEGACY_QUESTIONS,
            name = context.getString(R.string.notification_channel_questions_name),
            description = context.getString(R.string.notification_channel_questions_description),
            quietName = context.getString(R.string.notification_channel_questions_quiet_name),
            quietDescription = context.getString(
                R.string.notification_channel_questions_quiet_description,
            ),
            // A question can contain a private diary prompt; hide it on a
            // locked screen while still allowing the unlocked heads-up.
            freshVisibility = Notification.VISIBILITY_PRIVATE,
        )

        manager.createNotificationChannel(updateChannel(context))
        // Retired feature: safe to call on every start and on fresh installs.
        manager.deleteNotificationChannel(LEGACY_AI_MESSAGES)
    }

    private fun ensureReminderChannels(
        manager: NotificationManager,
        kind: ReminderKind,
        legacyIds: List<String>,
        name: String,
        description: String,
        quietName: String,
        quietDescription: String,
        freshVisibility: Int,
    ) {
        val headsUpId = ReminderChannelPolicy.channelId(kind, headsUp = true)
        val quietId = ReminderChannelPolicy.channelId(kind, headsUp = false)
        val existingHeadsUp = manager.getNotificationChannel(headsUpId)
        val existingQuiet = manager.getNotificationChannel(quietId)

        if (existingHeadsUp == null || existingQuiet == null) {
            val legacy = legacyIds.asSequence()
                .mapNotNull(manager::getNotificationChannel)
                .firstOrNull()
            // A sibling created by an interrupted migration is a conservative
            // fallback: it is never used to raise importance above what exists.
            val template = legacy ?: existingHeadsUp ?: existingQuiet
            val legacyImportance = (legacy ?: existingHeadsUp ?: existingQuiet)
                ?.importance
                ?.toPolicyImportance()

            if (existingHeadsUp == null) {
                manager.createNotificationChannel(
                    buildReminderChannel(
                        id = headsUpId,
                        name = name,
                        description = description,
                        importance = ReminderChannelPolicy.headsUpImportance(legacyImportance),
                        template = template,
                        freshVisibility = freshVisibility,
                    ),
                )
            }
            if (existingQuiet == null) {
                manager.createNotificationChannel(
                    buildReminderChannel(
                        id = quietId,
                        name = quietName,
                        description = quietDescription,
                        importance = ReminderChannelPolicy.quietImportance(legacyImportance),
                        template = template,
                        freshVisibility = freshVisibility,
                    ),
                )
            }
        }

        legacyIds.forEach(manager::deleteNotificationChannel)
    }

    private fun buildReminderChannel(
        id: String,
        name: String,
        description: String,
        importance: NotificationImportance,
        template: NotificationChannel?,
        freshVisibility: Int,
    ): NotificationChannel {
        val channel = NotificationChannel(id, name, importance.toAndroidImportance())
        channel.description = description

        if (template == null) {
            // Fresh install: sound + vibration are what make IMPORTANCE_HIGH a
            // heads-up notification on AOSP and on HyperOS.
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (sound == null) {
                channel.setSound(null, null)
            } else {
                channel.setSound(sound, defaultAudioAttributes())
            }
            channel.enableVibration(true)
            channel.enableLights(true)
            channel.setShowBadge(true)
            channel.lockscreenVisibility = freshVisibility
            return channel
        }

        // Upgrade path: mirror the user-visible choices of the old channel.
        channel.setShowBadge(template.canShowBadge())
        channel.lockscreenVisibility = template.lockscreenVisibility
        val sound = template.sound
        if (sound == null) {
            channel.setSound(null, null)
        } else {
            channel.setSound(sound, template.audioAttributes ?: defaultAudioAttributes())
        }
        channel.enableVibration(template.shouldVibrate())
        if (template.shouldVibrate()) {
            template.vibrationPattern?.let(channel::setVibrationPattern)
        }
        channel.enableLights(template.shouldShowLights())
        if (template.shouldShowLights()) {
            channel.setLightColor(template.lightColor)
        }
        return channel
    }

    private fun updateChannel(context: Context): NotificationChannel =
        NotificationChannel(
            UPDATES,
            context.getString(R.string.notification_channel_update_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_update_description)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

    private fun defaultAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

    private fun NotificationImportance.toAndroidImportance(): Int = when (this) {
        NotificationImportance.NONE -> NotificationManager.IMPORTANCE_NONE
        NotificationImportance.MIN -> NotificationManager.IMPORTANCE_MIN
        NotificationImportance.LOW -> NotificationManager.IMPORTANCE_LOW
        NotificationImportance.DEFAULT -> NotificationManager.IMPORTANCE_DEFAULT
        NotificationImportance.HIGH -> NotificationManager.IMPORTANCE_HIGH
    }

    private fun Int.toPolicyImportance(): NotificationImportance = when (this) {
        NotificationManager.IMPORTANCE_NONE -> NotificationImportance.NONE
        NotificationManager.IMPORTANCE_MIN -> NotificationImportance.MIN
        NotificationManager.IMPORTANCE_LOW -> NotificationImportance.LOW
        NotificationManager.IMPORTANCE_DEFAULT -> NotificationImportance.DEFAULT
        NotificationManager.IMPORTANCE_HIGH -> NotificationImportance.HIGH
        else -> NotificationImportance.DEFAULT
    }
}
