package com.meteor.memory.feature.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Single source of truth for user preferences (archive R11 / ADR-013).
 *
 * Pure Kotlin: no Hilt annotations. `:app` owns the DI composition root and
 * wires this type, which keeps this module removable and unit-testable.
 */
class SettingsRepository(private val store: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        val appLockEnabled = prefs[KEY_APP_LOCK] ?: false
        AppSettings(
            darkMode = prefs[KEY_DARK_MODE]?.let { runCatching { DarkMode.valueOf(it) }.getOrNull() }
                ?: DarkMode.FOLLOW_SYSTEM,
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
            paletteId = prefs[KEY_PALETTE_ID]?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_PALETTE_ID,
            dynamicFlowEnabled = prefs[KEY_DYNAMIC_FLOW] ?: false,
            animationsEnabled = prefs[KEY_ANIMATIONS] ?: true,
            shadowsEnabled = prefs[KEY_SHADOWS] ?: true,
            blurEnabled = prefs[KEY_BLUR] ?: true,
            floatingTabBar = prefs[KEY_FLOATING_TAB_BAR] ?: true,
            hapticsEnabled = prefs[KEY_HAPTICS] ?: true,
            hapticsStrength = prefs[KEY_HAPTIC_STRENGTH]
                ?.let { runCatching { HapticStrength.valueOf(it) }.getOrNull() }
                ?: HapticStrength.MEDIUM,
            fontScale = prefs[KEY_FONT_SCALE]?.let { runCatching { FontScale.valueOf(it) }.getOrNull() }
                ?: FontScale.SYSTEM,
            hideStatusBar = prefs[KEY_HIDE_STATUS_BAR] ?: false,
            appLockEnabled = appLockEnabled,
            // The app lock used to enable screen protection as a side effect.
            // Until the independent switch is set explicitly, keep that
            // behaviour so an upgrade never silently allows a locked diary to
            // be captured. Once written, the stored value always wins.
            screenshotProtectionEnabled =
                prefs[KEY_SCREENSHOT_PROTECTION] ?: appLockEnabled,
            verboseLogging = prefs[KEY_VERBOSE_LOGGING] ?: false,
            autoBackupEnabled = prefs[KEY_AUTO_BACKUP] ?: true,
            backupRetention = prefs[KEY_BACKUP_RETENTION] ?: AppSettings.DEFAULT_BACKUP_RETENTION,
            autoCheckForUpdates = prefs[KEY_AUTO_CHECK_FOR_UPDATES] ?: true,
            // An unknown name means a stored value from a build that knew more
            // channels than this one; fall back rather than crash.
            updateChannel = prefs[KEY_UPDATE_CHANNEL]
                ?.let { runCatching { UpdateChannel.valueOf(it) }.getOrNull() }
                ?: UpdateChannel.STABLE,
            // ADR-039: the old daily-reminder switch is the migration source for
            // the new master switch. Once the master key exists it always wins.
            notificationsEnabled = prefs[KEY_NOTIFICATIONS_ENABLED]
                ?: prefs[KEY_DIARY_REMINDER_ENABLED]
                ?: true,
            headsUpNotificationsEnabled = prefs[KEY_HEADS_UP_NOTIFICATIONS_ENABLED] ?: true,
            diaryReminderEnabled = prefs[KEY_DIARY_REMINDER_SWITCH] ?: true,
            questionReminderEnabled = prefs[KEY_QUESTION_REMINDER_ENABLED] ?: true,
            updateNotificationEnabled = prefs[KEY_UPDATE_NOTIFICATION_ENABLED] ?: true,
            aiEnabled = prefs[KEY_AI_ENABLED] ?: false,
            aiConsentAccepted = prefs[KEY_AI_CONSENT] ?: false,
            aiProvider = prefs[KEY_AI_PROVIDER] ?: AppSettings.DEFAULT_AI_PROVIDER,
            aiBaseUrl = prefs[KEY_AI_BASE_URL].orEmpty(),
            aiModel = prefs[KEY_AI_MODEL].orEmpty(),
            aiReasoning = prefs[KEY_AI_REASONING] ?: AppSettings.DEFAULT_AI_REASONING,
            aiWriteEnabled = prefs[KEY_AI_WRITE] ?: false,
            // Defaults stay true so an existing "write enabled" install keeps
            // exactly the same tool set after the upgrade (ADR-030).
            aiWriteDiary = prefs[KEY_AI_WRITE_DIARY] ?: true,
            aiWritePeople = prefs[KEY_AI_WRITE_PEOPLE] ?: true,
            peopleTags = prefs[KEY_PEOPLE_TAGS].orEmpty(),
            aiTtsVoice = prefs[KEY_AI_TTS_VOICE] ?: AppSettings.DEFAULT_AI_TTS_VOICE,
            aiTotalPromptTokens = prefs[KEY_AI_TOTAL_PROMPT_TOKENS] ?: 0L,
            aiTotalCompletionTokens = prefs[KEY_AI_TOTAL_COMPLETION_TOKENS] ?: 0L,
            aiTotalCacheHitTokens = prefs[KEY_AI_TOTAL_CACHE_HIT_TOKENS] ?: 0L,
            aiTotalCacheMissTokens = prefs[KEY_AI_TOTAL_CACHE_MISS_TOKENS] ?: 0L,
            aiTotalElapsedMs = prefs[KEY_AI_TOTAL_ELAPSED_MS] ?: 0L,
            aiTotalRequests = prefs[KEY_AI_TOTAL_REQUESTS] ?: 0,
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            albumSortMode = prefs[KEY_ALBUM_SORT_MODE]
                ?.takeIf { it == "SOURCE_DATE" || it == "IMPORT_DATE" }
                ?: AppSettings.DEFAULT_ALBUM_SORT_MODE,
            mediaPickerMode = prefs[KEY_MEDIA_PICKER_MODE]
                ?.let { runCatching { MediaPickerMode.valueOf(it) }.getOrNull() }
                ?: MediaPickerMode.IN_APP,
            drawerOrder = prefs[KEY_DRAWER_ORDER]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
                ?: AppSettings.DEFAULT_DRAWER_ORDER,
            drawerVisibleItems = prefs[KEY_DRAWER_VISIBLE_ITEMS]
                ?: AppSettings.DEFAULT_DRAWER_ORDER.toSet(),
        )
    }

    suspend fun setDarkMode(mode: DarkMode) = store.edit { it[KEY_DARK_MODE] = mode.name }

    suspend fun setDynamicColor(enabled: Boolean) = store.edit { it[KEY_DYNAMIC_COLOR] = enabled }

    /** Persists the palette choice; the id is validated by `:app`, not here. */
    suspend fun setPaletteId(id: String) = store.edit { it[KEY_PALETTE_ID] = id }

    suspend fun setDynamicFlowEnabled(enabled: Boolean) = store.edit { it[KEY_DYNAMIC_FLOW] = enabled }

    suspend fun setAnimationsEnabled(enabled: Boolean) = store.edit { it[KEY_ANIMATIONS] = enabled }

    suspend fun setShadowsEnabled(enabled: Boolean) = store.edit { it[KEY_SHADOWS] = enabled }

    suspend fun setBlurEnabled(enabled: Boolean) = store.edit { it[KEY_BLUR] = enabled }

    /**
     * Chooses between the floating and the docked home tab bar.
     *
     * The key is the one the retired switch of the same name wrote, so an
     * install that explicitly turned the floating bar off years ago still gets
     * the docked bar it asked for; an install that never touched it gets the
     * default (on).
     */
    suspend fun setFloatingTabBar(enabled: Boolean) = store.edit { it[KEY_FLOATING_TAB_BAR] = enabled }

    suspend fun setHapticsEnabled(enabled: Boolean) = store.edit { it[KEY_HAPTICS] = enabled }

    suspend fun setHapticsStrength(strength: HapticStrength) =
        store.edit { it[KEY_HAPTIC_STRENGTH] = strength.name }

    suspend fun setFontScale(scale: FontScale) = store.edit { it[KEY_FONT_SCALE] = scale.name }

    suspend fun setHideStatusBar(enabled: Boolean) = store.edit { it[KEY_HIDE_STATUS_BAR] = enabled }

    suspend fun setAppLockEnabled(enabled: Boolean) = store.edit { it[KEY_APP_LOCK] = enabled }

    suspend fun setScreenshotProtectionEnabled(enabled: Boolean) =
        store.edit { it[KEY_SCREENSHOT_PROTECTION] = enabled }

    suspend fun setVerboseLogging(enabled: Boolean) = store.edit { it[KEY_VERBOSE_LOGGING] = enabled }

    suspend fun setAutoCheckForUpdates(enabled: Boolean) =
        store.edit { it[KEY_AUTO_CHECK_FOR_UPDATES] = enabled }

    /** Chooses the release series the updater follows (ADR-079). */
    suspend fun setUpdateChannel(channel: UpdateChannel) =
        store.edit { it[KEY_UPDATE_CHANNEL] = channel.name }

    suspend fun setNotificationsEnabled(enabled: Boolean) =
        store.edit { it[KEY_NOTIFICATIONS_ENABLED] = enabled }

    suspend fun setHeadsUpNotificationsEnabled(enabled: Boolean) =
        store.edit { it[KEY_HEADS_UP_NOTIFICATIONS_ENABLED] = enabled }

    suspend fun setDiaryReminderEnabled(enabled: Boolean) =
        store.edit { it[KEY_DIARY_REMINDER_SWITCH] = enabled }

    suspend fun setQuestionReminderEnabled(enabled: Boolean) =
        store.edit { it[KEY_QUESTION_REMINDER_ENABLED] = enabled }

    suspend fun setUpdateNotificationEnabled(enabled: Boolean) =
        store.edit { it[KEY_UPDATE_NOTIFICATION_ENABLED] = enabled }

    /** Local date of the last posted daily reminder; avoids a duplicate after a restart. */
    suspend fun reminderLastSentDate(): LocalDate? =
        store.data.first()[KEY_REMINDER_LAST_SENT_DATE]?.let { stored ->
            runCatching { LocalDate.parse(stored) }.getOrNull()
        }

    suspend fun setReminderLastSentDate(date: LocalDate) =
        store.edit { it[KEY_REMINDER_LAST_SENT_DATE] = date.toString() }

    /**
     * The release version the user told the update prompt to stop asking about
     * (「忽略此版本」); null when nothing is skipped.
     *
     * Deliberately a standalone key like [reminderLastSentDate], not a field of
     * [AppSettings]: it is a device-local UI preference with no archive meaning,
     * so it stays out of the settings backup snapshot (ADR-040) and out of the
     * snapshot codec. After an update is installed the skipped string no longer
     * matches any release and simply goes stale.
     */
    suspend fun skippedUpdateVersion(): String? =
        store.data.first()[KEY_SKIPPED_UPDATE_VERSION]?.takeIf { it.isNotBlank() }

    /** Null or blank clears the skip so the update prompt asks again. */
    suspend fun setSkippedUpdateVersion(version: String?) = store.edit { prefs ->
        if (version.isNullOrBlank()) {
            prefs.remove(KEY_SKIPPED_UPDATE_VERSION)
        } else {
            prefs[KEY_SKIPPED_UPDATE_VERSION] = version
        }
    }

    suspend fun setAiEnabled(enabled: Boolean) = store.edit { it[KEY_AI_ENABLED] = enabled }

    suspend fun setAiConsentAccepted(accepted: Boolean) =
        store.edit { it[KEY_AI_CONSENT] = accepted }

    suspend fun setAiModel(model: String) =
        store.edit { it[KEY_AI_MODEL] = model.trim() }

    suspend fun setAiReasoning(reasoning: String) =
        store.edit { it[KEY_AI_REASONING] = reasoning.trim() }

    suspend fun setAiWriteEnabled(enabled: Boolean) =
        store.edit { it[KEY_AI_WRITE] = enabled }

    suspend fun setAiWriteDiary(enabled: Boolean) =
        store.edit { it[KEY_AI_WRITE_DIARY] = enabled }

    suspend fun setAiWritePeople(enabled: Boolean) =
        store.edit { it[KEY_AI_WRITE_PEOPLE] = enabled }

    suspend fun setAiTtsVoice(voice: String) =
        store.edit { it[KEY_AI_TTS_VOICE] = voice.trim() }

    /** Adds one completed chat turn to the lifetime counters. */
    suspend fun addAiUsage(
        promptTokens: Int,
        completionTokens: Int,
        cacheHitTokens: Int,
        cacheMissTokens: Int,
        elapsedMs: Long,
    ) = store.edit { prefs ->
        prefs[KEY_AI_TOTAL_PROMPT_TOKENS] = (prefs[KEY_AI_TOTAL_PROMPT_TOKENS] ?: 0L) + promptTokens
        prefs[KEY_AI_TOTAL_COMPLETION_TOKENS] =
            (prefs[KEY_AI_TOTAL_COMPLETION_TOKENS] ?: 0L) + completionTokens
        prefs[KEY_AI_TOTAL_CACHE_HIT_TOKENS] =
            (prefs[KEY_AI_TOTAL_CACHE_HIT_TOKENS] ?: 0L) + cacheHitTokens
        prefs[KEY_AI_TOTAL_CACHE_MISS_TOKENS] =
            (prefs[KEY_AI_TOTAL_CACHE_MISS_TOKENS] ?: 0L) + cacheMissTokens
        prefs[KEY_AI_TOTAL_ELAPSED_MS] = (prefs[KEY_AI_TOTAL_ELAPSED_MS] ?: 0L) + elapsedMs
        prefs[KEY_AI_TOTAL_REQUESTS] = (prefs[KEY_AI_TOTAL_REQUESTS] ?: 0) + 1
    }

    suspend fun setOnboardingCompleted(completed: Boolean) =
        store.edit { it[KEY_ONBOARDING_COMPLETED] = completed }

    /** Persists the album sort choice; only the two known mode names are accepted. */
    suspend fun setAlbumSortMode(mode: String) = store.edit { prefs ->
        if (mode == "SOURCE_DATE" || mode == "IMPORT_DATE") {
            prefs[KEY_ALBUM_SORT_MODE] = mode
        }
    }

    /** Chooses between the in-app picker and the platform document picker (ADR-059). */
    suspend fun setMediaPickerMode(mode: MediaPickerMode) =
        store.edit { it[KEY_MEDIA_PICKER_MODE] = mode.name }

    /**
     * One edit for both drawer choices so an order can never be persisted with
     * a visibility set from another tap. Ids are opaque here; the drawer screen
     * owns validation.
     */
    suspend fun setDrawerConfig(order: List<String>, visibleItems: Set<String>) = store.edit { prefs ->
        prefs[KEY_DRAWER_ORDER] = order.joinToString(",")
        prefs[KEY_DRAWER_VISIBLE_ITEMS] = visibleItems
    }

    /** Adds one custom people tag to the remembered chip list; idempotent. */
    suspend fun addPeopleTag(tag: String) = store.edit { prefs ->
        val current = prefs[KEY_PEOPLE_TAGS].orEmpty()
        if (tag in current || current.size >= MAX_PEOPLE_TAGS) return@edit
        prefs[KEY_PEOPLE_TAGS] = current + tag
    }

    /**
     * Forgets one custom people tag in a single DataStore edit; idempotent.
     *
     * Only the remembered chip list changes. Profiles that already store the
     * same label keep it, so deleting a tag can never edit someone else's file.
     */
    suspend fun removePeopleTag(tag: String) = store.edit { prefs ->
        val current = prefs[KEY_PEOPLE_TAGS].orEmpty()
        if (tag !in current) return@edit
        prefs[KEY_PEOPLE_TAGS] = current - tag
    }

    /**
     * ADR-045: seeds the built-in people labels once, so the tag row is not empty
     * on first open.
     *
     * The labels live in `:feature-people` resources; the caller resolves them
     * and passes them in, which keeps this module free of localized text and of
     * a dependency on another feature module. The marker is written in the same
     * edit as the tags, so a crash between the two cannot re-seed a deleted tag.
     * Deleting one of the seeded tags later is a plain [removePeopleTag]; the
     * marker stays set and a second call does nothing.
     */
    suspend fun seedPeopleTags(defaultTags: List<String>) = store.edit { prefs ->
        if (prefs[KEY_PEOPLE_TAGS_SEEDED] == true) return@edit
        val seeded = (prefs[KEY_PEOPLE_TAGS].orEmpty() + defaultTags)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_PEOPLE_TAGS)
            .toSet()
        prefs[KEY_PEOPLE_TAGS] = seeded
        prefs[KEY_PEOPLE_TAGS_SEEDED] = true
    }

    /**
     * DeepSeek-only release: legacy OpenAI/custom preferences are reset to the
     * DeepSeek preset so an upgrade cannot send requests with an incompatible
     * base URL or model id.
     */
    suspend fun migrateAiToDeepSeekOnly() = store.edit { prefs ->
        val provider = prefs[KEY_AI_PROVIDER]
        if (provider != null && provider != AppSettings.DEFAULT_AI_PROVIDER) {
            prefs[KEY_AI_PROVIDER] = AppSettings.DEFAULT_AI_PROVIDER
            prefs[KEY_AI_BASE_URL] = ""
            prefs[KEY_AI_MODEL] = ""
        }
    }

    /**
     * v0.7.1: the AI entry default flipped to off.
     *
     * Anyone who already accepted the "content leaves the device" warning keeps
     * the entry enabled, so the upgrade does not silently take a feature away;
     * a fresh install starts off. Idempotent: once the key exists (including an
     * explicit `false`), nothing is written again.
     */
    suspend fun migrateAiDefaultToOff() = store.edit { prefs ->
        if (KEY_AI_ENABLED !in prefs && prefs[KEY_AI_CONSENT] == true) {
            prefs[KEY_AI_ENABLED] = true
        }
    }

    /**
     * ADR-039: writes the new notification master switch once, so the old
     * per-day switch stays a pure migration source.
     *
     * Installs that explicitly turned the old reminder off keep that choice;
     * installs that never touched it keep the update notification behaviour
     * they always had (on). Idempotent: an existing master key always wins.
     */
    suspend fun migrateNotificationsMasterSwitch() = store.edit { prefs ->
        if (KEY_NOTIFICATIONS_ENABLED !in prefs) {
            prefs[KEY_NOTIFICATIONS_ENABLED] = prefs[KEY_DIARY_REMINDER_ENABLED] ?: true
        }
    }

    /** One read for the backup snapshot instead of one per field (ADR-040). */
    suspend fun backupSnapshot(): AppSettings = settings.first()

    /**
     * Applies a restored snapshot in a single DataStore edit (ADR-040).
     *
     * Device-bound security preferences are left untouched: app lock and
     * screenshot protection stay whatever this device has. AI consent and the
     * API key are also not restored — consent must be given on this device and
     * the key never leaves the SecretStore. The provider is coerced to the
     * DeepSeek-only preset this release supports.
     */
    suspend fun applyBackupSnapshot(snapshot: AppSettings) = store.edit { prefs ->
        prefs[KEY_DARK_MODE] = snapshot.darkMode.name
        prefs[KEY_DYNAMIC_COLOR] = snapshot.dynamicColor
        prefs[KEY_PALETTE_ID] = snapshot.paletteId
        prefs[KEY_DYNAMIC_FLOW] = snapshot.dynamicFlowEnabled
        prefs[KEY_ANIMATIONS] = snapshot.animationsEnabled
        prefs[KEY_SHADOWS] = snapshot.shadowsEnabled
        prefs[KEY_BLUR] = snapshot.blurEnabled
        prefs[KEY_FLOATING_TAB_BAR] = snapshot.floatingTabBar
        prefs[KEY_HAPTICS] = snapshot.hapticsEnabled
        prefs[KEY_HAPTIC_STRENGTH] = snapshot.hapticsStrength.name
        prefs[KEY_FONT_SCALE] = snapshot.fontScale.name
        prefs[KEY_HIDE_STATUS_BAR] = snapshot.hideStatusBar
        prefs[KEY_VERBOSE_LOGGING] = snapshot.verboseLogging
        prefs[KEY_AUTO_BACKUP] = snapshot.autoBackupEnabled
        prefs[KEY_BACKUP_RETENTION] = snapshot.backupRetention.coerceIn(1, 30)
        prefs[KEY_AUTO_CHECK_FOR_UPDATES] = snapshot.autoCheckForUpdates
        prefs[KEY_UPDATE_CHANNEL] = snapshot.updateChannel.name
        prefs[KEY_NOTIFICATIONS_ENABLED] = snapshot.notificationsEnabled
        prefs[KEY_HEADS_UP_NOTIFICATIONS_ENABLED] = snapshot.headsUpNotificationsEnabled
        prefs[KEY_DIARY_REMINDER_SWITCH] = snapshot.diaryReminderEnabled
        prefs[KEY_QUESTION_REMINDER_ENABLED] = snapshot.questionReminderEnabled
        prefs[KEY_UPDATE_NOTIFICATION_ENABLED] = snapshot.updateNotificationEnabled
        prefs[KEY_AI_ENABLED] = snapshot.aiEnabled
        prefs[KEY_AI_PROVIDER] = snapshot.aiProvider
            .takeIf { it == AppSettings.DEFAULT_AI_PROVIDER }
            ?: AppSettings.DEFAULT_AI_PROVIDER
        prefs[KEY_AI_MODEL] = snapshot.aiModel.trim()
        prefs[KEY_AI_REASONING] = snapshot.aiReasoning.trim()
        prefs[KEY_AI_WRITE] = snapshot.aiWriteEnabled
        prefs[KEY_AI_WRITE_DIARY] = snapshot.aiWriteDiary
        prefs[KEY_AI_WRITE_PEOPLE] = snapshot.aiWritePeople
        prefs[KEY_PEOPLE_TAGS] = snapshot.peopleTags.take(MAX_PEOPLE_TAGS).toSet()
        prefs[KEY_AI_TTS_VOICE] = snapshot.aiTtsVoice.trim()
        prefs[KEY_AI_TOTAL_PROMPT_TOKENS] = snapshot.aiTotalPromptTokens
        prefs[KEY_AI_TOTAL_COMPLETION_TOKENS] = snapshot.aiTotalCompletionTokens
        prefs[KEY_AI_TOTAL_CACHE_HIT_TOKENS] = snapshot.aiTotalCacheHitTokens
        prefs[KEY_AI_TOTAL_CACHE_MISS_TOKENS] = snapshot.aiTotalCacheMissTokens
        prefs[KEY_AI_TOTAL_ELAPSED_MS] = snapshot.aiTotalElapsedMs
        prefs[KEY_AI_TOTAL_REQUESTS] = snapshot.aiTotalRequests
        prefs[KEY_ONBOARDING_COMPLETED] = snapshot.onboardingCompleted
        prefs[KEY_ALBUM_SORT_MODE] = snapshot.albumSortMode
            .takeIf { it == "SOURCE_DATE" || it == "IMPORT_DATE" }
            ?: AppSettings.DEFAULT_ALBUM_SORT_MODE
        prefs[KEY_MEDIA_PICKER_MODE] = snapshot.mediaPickerMode.name
        prefs[KEY_DRAWER_ORDER] = snapshot.drawerOrder.joinToString(",")
        prefs[KEY_DRAWER_VISIBLE_ITEMS] = snapshot.drawerVisibleItems
    }

    private companion object {
        val KEY_DARK_MODE = stringPreferencesKey("dark_mode")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_PALETTE_ID = stringPreferencesKey("palette_id")
        val KEY_DYNAMIC_FLOW = booleanPreferencesKey("dynamic_flow_enabled")
        val KEY_ANIMATIONS = booleanPreferencesKey("animations_enabled")
        val KEY_SHADOWS = booleanPreferencesKey("shadows_enabled")
        val KEY_BLUR = booleanPreferencesKey("blur_enabled")
        val KEY_FLOATING_TAB_BAR = booleanPreferencesKey("floating_tab_bar")
        val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
        val KEY_HAPTIC_STRENGTH = stringPreferencesKey("haptic_strength")
        val KEY_FONT_SCALE = stringPreferencesKey("font_scale")
        val KEY_HIDE_STATUS_BAR = booleanPreferencesKey("hide_status_bar")
        val KEY_APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val KEY_SCREENSHOT_PROTECTION = booleanPreferencesKey("screenshot_protection_enabled")
        val KEY_VERBOSE_LOGGING = booleanPreferencesKey("verbose_logging")
        val KEY_AUTO_BACKUP = booleanPreferencesKey("auto_backup_enabled")
        val KEY_BACKUP_RETENTION = intPreferencesKey("backup_retention")
        val KEY_AUTO_CHECK_FOR_UPDATES = booleanPreferencesKey("auto_check_for_updates")
        val KEY_UPDATE_CHANNEL = stringPreferencesKey("update_channel")
        val KEY_DIARY_REMINDER_ENABLED = booleanPreferencesKey("diary_reminder_enabled")
        /** 1.7.3 sub-switch; distinct from the legacy [KEY_DIARY_REMINDER_ENABLED]. */
        val KEY_DIARY_REMINDER_SWITCH = booleanPreferencesKey("diary_reminder_switch_enabled")
        val KEY_QUESTION_REMINDER_ENABLED = booleanPreferencesKey("question_reminder_enabled")
        val KEY_UPDATE_NOTIFICATION_ENABLED = booleanPreferencesKey("update_notification_enabled")
        val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val KEY_HEADS_UP_NOTIFICATIONS_ENABLED = booleanPreferencesKey("heads_up_notifications_enabled")
        val KEY_REMINDER_LAST_SENT_DATE = stringPreferencesKey("reminder_last_sent_local_date")
        val KEY_SKIPPED_UPDATE_VERSION = stringPreferencesKey("update_skipped_version")
        val KEY_AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val KEY_AI_CONSENT = booleanPreferencesKey("ai_consent_accepted")
        val KEY_AI_PROVIDER = stringPreferencesKey("ai_provider")
        val KEY_AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val KEY_AI_MODEL = stringPreferencesKey("ai_model")
        val KEY_AI_REASONING = stringPreferencesKey("ai_reasoning")
        val KEY_AI_WRITE = booleanPreferencesKey("ai_write_enabled")
        val KEY_AI_WRITE_DIARY = booleanPreferencesKey("ai_write_diary")
        val KEY_AI_WRITE_PEOPLE = booleanPreferencesKey("ai_write_people")
        val KEY_PEOPLE_TAGS = stringSetPreferencesKey("people_tags")
        /** ADR-045: one-shot marker so deleted default tags are never re-seeded. */
        val KEY_PEOPLE_TAGS_SEEDED = booleanPreferencesKey("people_tags_seeded")
        val KEY_AI_TTS_VOICE = stringPreferencesKey("ai_tts_voice")
        val KEY_AI_TOTAL_PROMPT_TOKENS = longPreferencesKey("ai_total_prompt_tokens")
        val KEY_AI_TOTAL_COMPLETION_TOKENS = longPreferencesKey("ai_total_completion_tokens")
        val KEY_AI_TOTAL_CACHE_HIT_TOKENS = longPreferencesKey("ai_total_cache_hit_tokens")
        val KEY_AI_TOTAL_CACHE_MISS_TOKENS = longPreferencesKey("ai_total_cache_miss_tokens")
        val KEY_AI_TOTAL_ELAPSED_MS = longPreferencesKey("ai_total_elapsed_ms")
        val KEY_AI_TOTAL_REQUESTS = intPreferencesKey("ai_total_requests")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_ALBUM_SORT_MODE = stringPreferencesKey("album_sort_mode")
    val KEY_MEDIA_PICKER_MODE = stringPreferencesKey("media_picker_mode")
    val KEY_DRAWER_ORDER = stringPreferencesKey("drawer_order")
    val KEY_DRAWER_VISIBLE_ITEMS = stringSetPreferencesKey("drawer_visible_items")
        const val MAX_PEOPLE_TAGS = 32
    }
}
