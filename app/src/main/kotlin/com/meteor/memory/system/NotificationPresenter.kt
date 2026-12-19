package com.meteor.memory.system

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.meteor.memory.MainActivity
import com.meteor.memory.R
import com.meteor.memory.core.notify.NotificationChannels
import com.meteor.memory.core.notify.QuestionReminderScheduler
import com.meteor.memory.core.notify.ReminderChannelPolicy
import com.meteor.memory.core.notify.ReminderKind
import java.time.Instant

/**
 * Builds and posts the three notification families (ADR-087).
 *
 * It deliberately uses only standard notification templates. Android 17
 * downgrades oversized custom RemoteViews, and HyperOS may re-render standard
 * templates itself; a plain title/text/actions notification survives both.
 * Channel selection and the decision whether posting is allowed stay in
 * [AndroidNotificationFeature].
 */
class NotificationPresenter(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    @SuppressLint("MissingPermission")
    fun showDailyReminder(hoursLeftToday: Int, headsUp: Boolean) {
        val title = context.getString(R.string.diary_reminder_notification_title)
        val body = context.getString(R.string.diary_reminder_notification_body, hoursLeftToday)
        val notification = NotificationCompat.Builder(
            context,
            ReminderChannelPolicy.channelId(ReminderKind.DAILY_REMINDER, headsUp),
        )
            .setSmallIcon(R.drawable.ic_notification_diary)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openAppPendingIntent(DAILY_REMINDER_REQUEST_CODE))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(
                if (headsUp) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT,
            )
            .build()

        manager.notify(DAILY_REMINDER_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    fun showUpdateDownload(progress: UpdateNotificationProgress) {
        val notification = NotificationCompat.Builder(context, NotificationChannels.UPDATES)
            .setSmallIcon(R.drawable.ic_notification_update)
            .setContentTitle(
                context.getString(
                    R.string.update_notification_downloading_title,
                    progress.versionName,
                ),
            )
            .setContentText(
                if (progress.totalBytes > 0) {
                    context.getString(R.string.update_notification_progress, progress.percent)
                } else {
                    context.getString(R.string.update_notification_downloading_body)
                },
            )
            .setContentIntent(updateNotificationPendingIntent())
            .setProgress(100, progress.percent, progress.totalBytes <= 0)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            // Not ongoing: if the process dies mid-download, a stuck
            // "downloading" notification must still be swipeable.
            .setOngoing(false)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        manager.notify(UPDATE_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    fun showUpdateReady(versionName: String) {
        val notification = NotificationCompat.Builder(context, NotificationChannels.UPDATES)
            .setSmallIcon(R.drawable.ic_notification_update_ready)
            .setContentTitle(context.getString(R.string.update_notification_ready_title, versionName))
            .setContentText(context.getString(R.string.update_notification_ready_body))
            .setContentIntent(updateNotificationPendingIntent())
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            .setOngoing(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        manager.notify(UPDATE_NOTIFICATION_ID, notification)
    }

    fun hideUpdateNotification() {
        manager.cancel(UPDATE_NOTIFICATION_ID)
    }

    /**
     * 每日一问 reminder (ADR-068). The notification id is a fixed id plus the
     * question id as the notification tag, so two questions can never collide
     * through a hash. The tap target's URI carries the question id as well.
     */
    @SuppressLint("MissingPermission")
    fun showQuestionReminder(
        questionId: String,
        questionText: String,
        trigger: Instant,
        headsUp: Boolean,
    ) {
        val flattened = flattenQuestionText(questionText)
        val body = context.getString(R.string.question_notification_body, shorten(flattened))
        val notification = NotificationCompat.Builder(
            context,
            ReminderChannelPolicy.channelId(ReminderKind.QUESTIONS, headsUp),
        )
            .setSmallIcon(R.drawable.ic_notification_question)
            .setContentTitle(context.getString(R.string.question_notification_title))
            .setContentText(body)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.question_notification_body, flattened)),
            )
            .setContentIntent(openQuestionPendingIntent(questionId))
            .addAction(
                0,
                context.getString(R.string.question_notification_snooze_hour),
                questionSnoozePendingIntent(
                    questionId,
                    trigger,
                    QuestionReminderReceiver.ACTION_QUESTION_SNOOZE_HOUR,
                ),
            )
            .addAction(
                0,
                context.getString(R.string.question_notification_snooze_tomorrow),
                questionSnoozePendingIntent(
                    questionId,
                    trigger,
                    QuestionReminderReceiver.ACTION_QUESTION_SNOOZE_TOMORROW,
                ),
            )
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(
                if (headsUp) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT,
            )
            .build()

        manager.notify(QUESTION_NOTIFICATION_TAG, QUESTION_NOTIFICATION_ID, notification)
    }

    fun hideQuestionReminder(questionId: String) {
        manager.cancel(QUESTION_NOTIFICATION_TAG, QUESTION_NOTIFICATION_ID)
        // Upgrade cleanup: older builds used a per-question hash id with no tag.
        manager.cancel(legacyQuestionNotificationId(questionId))
    }

    private fun openQuestionPendingIntent(questionId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(NotificationContract.ACTION_OPEN_QUESTION)
            .setData(NotificationContract.openQuestionUri(questionId))
            .putExtra(NotificationContract.EXTRA_QUESTION_ID, questionId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            QUESTION_OPEN_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun questionSnoozePendingIntent(
        questionId: String,
        trigger: Instant,
        action: String,
    ): PendingIntent {
        val intent = Intent(context, QuestionReminderReceiver::class.java)
            .setAction(action)
            .setData(QuestionReminderScheduler.questionUri(questionId, trigger))
        return PendingIntent.getBroadcast(
            context,
            QUESTION_SNOOZE_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openAppPendingIntent(requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun updateNotificationPendingIntent(): PendingIntent =
        PendingIntent.getActivity(
            context,
            UPDATE_REQUEST_CODE,
            Intent(context, MainActivity::class.java)
                .setAction(NotificationContract.ACTION_OPEN_UPDATE)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun flattenQuestionText(raw: String): String =
        raw.replace('\n', ' ').replace('\r', ' ')

    private fun shorten(text: String): String =
        if (text.length <= NOTIFICATION_TEXT_MAX_CHARS) {
            text
        } else {
            text.take(NOTIFICATION_TEXT_MAX_CHARS) + ELLIPSIS
        }

    private fun legacyQuestionNotificationId(questionId: String): Int =
        LEGACY_QUESTION_NOTIFICATION_BASE + (questionId.hashCode() and LEGACY_NOTIFICATION_ID_MASK)

    private companion object {
        const val DAILY_REMINDER_NOTIFICATION_ID = 2020
        const val DAILY_REMINDER_REQUEST_CODE = 2020
        const val UPDATE_NOTIFICATION_ID = 2021
        const val UPDATE_REQUEST_CODE = 2021
        const val QUESTION_NOTIFICATION_TAG = "meteor.question"
        const val QUESTION_NOTIFICATION_ID = 4000
        const val QUESTION_OPEN_REQUEST_CODE = 4100
        const val QUESTION_SNOOZE_REQUEST_CODE = 4101
        const val LEGACY_QUESTION_NOTIFICATION_BASE = 4000
        const val LEGACY_NOTIFICATION_ID_MASK = 0x0FFF
        const val NOTIFICATION_TEXT_MAX_CHARS = 120
        const val ELLIPSIS = "…"
    }
}
