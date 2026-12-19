package com.meteor.memory.system

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.meteor.memory.core.log.AppLog
import com.meteor.memory.core.notify.DailyReminderPolicy
import com.meteor.memory.core.notify.DailyReminderScheduler
import com.meteor.memory.core.notify.NotificationChannels
import com.meteor.memory.core.notify.QuestionReminderScheduler
import com.meteor.memory.core.notify.ReminderChannelPolicy
import com.meteor.memory.core.notify.ReminderKind
import com.meteor.memory.core.notify.ReminderSchedulePrecision
import com.meteor.memory.feature.settings.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * App-side notification coordinator (ADR-087).
 *
 * This class owns policy and scheduling: switches, permission/channel checks,
 * alarm re-arming and the single selection between the heads-up and quiet
 * reminder channels. [NotificationPresenter] owns the Android notification
 * objects and PendingIntents. Keeping the two apart makes it obvious that a
 * platform/OEM difference can only affect the presentation layer and cannot
 * silently drop a pending 每日一问 reminder.
 */
@Singleton
class AndroidNotificationFeature @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appLog: AppLog,
    private val settingsRepository: SettingsRepository,
    private val scheduler: DailyReminderScheduler,
    /**
     * `dagger.Lazy`, not a plain parameter: `AndroidQuestionReminderController`
     * injects [NotificationFeature] to post and dismiss the reminder itself, so a
     * direct dependency here would close a constructor cycle
     * (`NotificationFeature → Controller → NotificationFeature`) that Hilt cannot
     * satisfy. It is resolved only inside [syncReminder] — never in the fields or
     * `init` — so construction order stays acyclic and the work only happens on
     * the IO coroutine that already owns it.
     */
    private val questionReminderController: dagger.Lazy<QuestionReminderController>,
) : NotificationFeature {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, failure ->
            appLog.error(TAG, "Notification background operation failed", failure)
        },
    )
    private val presenter = NotificationPresenter(context)

    /**
     * Cached switches. [showUpdateDownload] and [showQuestionReminder] are
     * non-suspend and may run on a download/alarm coroutine, so they must not
     * read DataStore synchronously; the settings flow keeps these current.
     */
    @Volatile
    private var notificationsEnabled: Boolean = true

    @Volatile
    private var diaryReminderEnabled: Boolean = true

    @Volatile
    private var questionReminderEnabled: Boolean = true

    @Volatile
    private var updateNotificationEnabled: Boolean = true

    /** New preference: true means post reminders to the HIGH-importance v3 channels. */
    @Volatile
    private var headsUpEnabled: Boolean = true

    override fun initialize() {
        // Creates the v3 channels (migrating the old user choices) and removes
        // the retired AI channel before any notification can be posted.
        NotificationChannels.create(context)
        scope.launch {
            settingsRepository.settings
                .map { settings ->
                    NotificationPrefs(
                        master = settings.notificationsEnabled,
                        diary = settings.diaryReminderEnabled,
                        question = settings.questionReminderEnabled,
                        update = settings.updateNotificationEnabled,
                        headsUp = settings.headsUpNotificationsEnabled,
                    )
                }
                .distinctUntilChanged()
                .collect { prefs ->
                    applyPrefs(prefs)
                    if (!prefs.master || !prefs.update) presenter.hideUpdateNotification()
                    syncReminder()
                }
        }
    }

    override fun canPostNotifications(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED)

    override fun canPostDailyReminder(): Boolean =
        canPostNotifications() && isReminderChannelEnabled(ReminderKind.DAILY_REMINDER)

    override fun canPostQuestionReminder(): Boolean =
        canPostNotifications() && isReminderChannelEnabled(ReminderKind.QUESTIONS)

    override fun canScheduleExactAlarms(): Boolean = scheduler.canScheduleExactAlarms()

    override fun openNotificationSettings() {
        openSettings(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }

    override fun openDailyReminderNotificationSettings() {
        openReminderChannelSettings(ReminderKind.DAILY_REMINDER)
    }

    override fun openQuestionReminderNotificationSettings() {
        openReminderChannelSettings(ReminderKind.QUESTIONS)
    }

    override fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        openSettings(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.fromParts("package", context.packageName, null)),
        )
    }

    override fun openBackgroundRestrictionSettings() {
        openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    override suspend fun syncReminder() {
        val settings = settingsRepository.settings.first()
        applyPrefs(
            NotificationPrefs(
                master = settings.notificationsEnabled,
                diary = settings.diaryReminderEnabled,
                question = settings.questionReminderEnabled,
                update = settings.updateNotificationEnabled,
                headsUp = settings.headsUpNotificationsEnabled,
            ),
        )
        if (!settings.notificationsEnabled) {
            scheduler.cancel()
            presenter.hideUpdateNotification()
            // 每日一问 alarms are armed separately from the daily reminder, so the
            // master switch must clear those too — a muted app must not keep
            // waking the device for questions.
            questionReminderController.get().cancelAll()
            appLog.info(TAG, "Notifications are disabled; pending alarm cancelled")
            return
        }

        // 每日一问 alarms live outside `scheduler`, so they are re-armed here as
        // well: this method is the one path every "reminders may need rebuilding"
        // signal goes through (master switch flips in either direction, boot,
        // TIME_SET, timezone change, package replace), and re-arming is
        // idempotent — the scheduler identifies an alarm by its data URI, so
        // scheduling a still-valid instant replaces itself in place.
        //
        // Deliberately before the daily-reminder gate below: questions have
        // their own switch and channel, so muting the once-a-day diary nudge
        // must not stop question alarms from being armed.
        if (settings.questionReminderEnabled) {
            questionReminderController.get().syncAll()
        } else {
            questionReminderController.get().cancelAll()
        }

        if (!settings.updateNotificationEnabled) presenter.hideUpdateNotification()

        val notificationsAllowed = canPostNotifications()
        val reminderChannelAllowed = isReminderChannelEnabled(ReminderKind.DAILY_REMINDER)
        if (!settings.diaryReminderEnabled || !notificationsAllowed || !reminderChannelAllowed) {
            scheduler.cancel()
            appLog.warn(
                TAG,
                "Reminder scheduling skipped: diaryEnabled=${settings.diaryReminderEnabled}, " +
                    "notificationsAllowed=$notificationsAllowed, " +
                    "channelAllowed=$reminderChannelAllowed, headsUp=$headsUpEnabled",
            )
            return
        }

        val now = ZonedDateTime.now()
        val alreadySentToday = settingsRepository.reminderLastSentDate() == now.toLocalDate()
        val nextTrigger = DailyReminderPolicy.nextTrigger(now, alreadySentToday) { bound ->
            randomMinute(bound)
        }
        val precision = scheduler.scheduleAt(nextTrigger)
        logReminderScheduled(nextTrigger, precision)
    }

    override suspend fun handleReminderAlarm() {
        val settings = settingsRepository.settings.first()
        applyPrefs(
            NotificationPrefs(
                master = settings.notificationsEnabled,
                diary = settings.diaryReminderEnabled,
                question = settings.questionReminderEnabled,
                update = settings.updateNotificationEnabled,
                headsUp = settings.headsUpNotificationsEnabled,
            ),
        )
        if (!settings.notificationsEnabled || !settings.diaryReminderEnabled) {
            scheduler.cancel()
            if (!settings.notificationsEnabled) presenter.hideUpdateNotification()
            appLog.info(
                TAG,
                "Stale reminder alarm ignored because diary reminders are disabled",
            )
            return
        }

        val notificationsAllowed = canPostNotifications()
        val reminderChannelAllowed = isReminderChannelEnabled(ReminderKind.DAILY_REMINDER)
        if (!notificationsAllowed || !reminderChannelAllowed) {
            scheduler.cancel()
            appLog.warn(
                TAG,
                "Reminder alarm ignored: notificationsAllowed=$notificationsAllowed, " +
                    "channelAllowed=$reminderChannelAllowed, headsUp=$headsUpEnabled",
            )
            return
        }

        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        val alreadySentToday = settingsRepository.reminderLastSentDate() == today
        val insideWindow = !now.toLocalTime().isBefore(DailyReminderPolicy.WINDOW_START)

        val posted = when {
            alreadySentToday -> {
                appLog.info(TAG, "Reminder skipped because today's notification was already sent")
                false
            }
            !insideWindow -> {
                // A time or timezone change can deliver the alarm earlier than
                // intended; keep the day free and wait for the real window.
                appLog.warn(TAG, "Reminder alarm arrived before the window: now=$now")
                false
            }
            else -> runCatching {
                presenter.showDailyReminder(
                    hoursLeftToday = DailyReminderPolicy.hoursUntilEndOfDay(now),
                    headsUp = headsUpEnabled,
                )
            }.onSuccess {
                appLog.info(TAG, "Daily reminder notification posted, headsUp=$headsUpEnabled")
            }.onFailure { failure ->
                appLog.error(TAG, "Daily reminder notification failed", failure)
            }.isSuccess
        }
        if (posted) settingsRepository.setReminderLastSentDate(today)

        // A delivered reminder moves the next one to tomorrow; an early alarm
        // keeps today's window as the target.
        val nextTrigger = DailyReminderPolicy.nextTrigger(now, alreadySentToday || posted) { bound ->
            randomMinute(bound)
        }
        val precision = scheduler.scheduleAt(nextTrigger)
        logReminderScheduled(nextTrigger, precision)
    }

    override fun showUpdateDownload(progress: UpdateNotificationProgress) {
        if (!notificationsEnabled || !updateNotificationEnabled) {
            presenter.hideUpdateNotification()
            return
        }
        if (!canPostNotifications()) return
        presenter.showUpdateDownload(progress)
    }

    override fun showUpdateReady(versionName: String) {
        if (!notificationsEnabled || !updateNotificationEnabled) {
            presenter.hideUpdateNotification()
            return
        }
        if (!canPostNotifications()) return
        presenter.showUpdateReady(versionName)
    }

    override fun hideUpdateNotification() {
        presenter.hideUpdateNotification()
    }

    override fun showQuestionReminder(questionId: String, questionText: String, trigger: Instant) {
        // Cached switches: called from the controller's IO coroutine and must
        // not read DataStore synchronously.
        if (!notificationsEnabled || !questionReminderEnabled) return
        if (!canPostQuestionReminder()) return
        presenter.showQuestionReminder(questionId, questionText, trigger, headsUpEnabled)
    }

    override fun hideQuestionReminder(questionId: String) {
        presenter.hideQuestionReminder(questionId)
    }

    private fun applyPrefs(prefs: NotificationPrefs) {
        notificationsEnabled = prefs.master
        diaryReminderEnabled = prefs.diary
        questionReminderEnabled = prefs.question
        updateNotificationEnabled = prefs.update
        headsUpEnabled = prefs.headsUp
    }

    private fun isReminderChannelEnabled(kind: ReminderKind): Boolean =
        isChannelEnabled(ReminderChannelPolicy.channelId(kind, headsUpEnabled))

    private fun isChannelEnabled(channelId: String): Boolean {
        val channel = context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(channelId)
        return channel != null && channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun openReminderChannelSettings(kind: ReminderKind) {
        openSettings(
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(
                    Settings.EXTRA_CHANNEL_ID,
                    ReminderChannelPolicy.channelId(kind, headsUpEnabled),
                ),
        )
    }

    /**
     * Opens a system settings page, falling back from a channel page to the app
     * notification page and finally to App info. OEM builds do not always
     * implement every Settings action; a missing page must never crash the app.
     */
    private fun openSettings(primary: Intent) {
        primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(primary)
            return
        } catch (failure: ActivityNotFoundException) {
            appLog.warn(TAG, "Settings page unavailable; opening app details", failure)
        } catch (failure: SecurityException) {
            appLog.warn(TAG, "Settings page blocked; opening app details", failure)
        }

        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(fallback)
        } catch (failure: ActivityNotFoundException) {
            appLog.error(TAG, "App details settings are unavailable", failure)
        } catch (failure: SecurityException) {
            appLog.error(TAG, "App details settings are blocked", failure)
        }
    }

    private fun randomMinute(bound: Int): Int = if (bound <= 0) 0 else Random.nextInt(bound)

    private fun logReminderScheduled(
        nextTrigger: ZonedDateTime,
        precision: ReminderSchedulePrecision,
    ) {
        val message = "Reminder scheduled for $nextTrigger with $precision precision"
        if (precision == ReminderSchedulePrecision.INEXACT) {
            appLog.warn(TAG, message)
        } else {
            appLog.info(TAG, message)
        }
    }

    /** Snapshot of the five switches, so one settings emission triggers one sync. */
    private data class NotificationPrefs(
        val master: Boolean,
        val diary: Boolean,
        val question: Boolean,
        val update: Boolean,
        val headsUp: Boolean,
    )

    private companion object {
        const val TAG = "AndroidNotification"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class NotificationFeatureBinding {
    @Binds
    @Singleton
    abstract fun bindNotificationFeature(feature: AndroidNotificationFeature): NotificationFeature
}

@Module
@InstallIn(SingletonComponent::class)
object NotificationSchedulerModule {
    @Provides
    @Singleton
    fun provideDailyReminderScheduler(
        @ApplicationContext context: Context,
    ): DailyReminderScheduler =
        DailyReminderScheduler(
            context,
            DailyReminderReceiver::class.java,
            DailyReminderReceiver.ACTION_DAILY_REMINDER,
        )
}

/**
 * 每日一问 reminder wiring (ADR-068).
 *
 * The scheduler is constructed here rather than injected as an `@Inject` type
 * because it needs the concrete receiver class and alarm action — the two things
 * a `core-notify` type must not know about `:app`.
 */
@Module
@InstallIn(SingletonComponent::class)
object QuestionReminderModule {
    @Provides
    @Singleton
    fun provideQuestionReminderScheduler(
        @ApplicationContext context: Context,
    ): QuestionReminderScheduler =
        QuestionReminderScheduler(
            context,
            QuestionReminderReceiver::class.java,
            QuestionReminderReceiver.ACTION_QUESTION_REMINDER,
        )
}

/**
 * Binding for [QuestionReminderController].
 *
 * Kept as its own `abstract class` module: [QuestionReminderModule] is an
 * `object` for the `@Provides` factory, and an `object` cannot hold `@Binds`
 * methods because those must be abstract.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class QuestionReminderBinding {
    @Binds
    @Singleton
    abstract fun bindQuestionReminderController(
        impl: AndroidQuestionReminderController,
    ): QuestionReminderController
}
