package com.meteor.memory.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteor.memory.core.crypto.AppLock
import com.meteor.memory.core.log.AppLog
import com.meteor.memory.feature.ai.AiModels
import com.meteor.memory.feature.ai.AiModule
import com.meteor.memory.feature.settings.AppSettings
import com.meteor.memory.feature.settings.DarkMode
import com.meteor.memory.feature.settings.FontScale
import com.meteor.memory.feature.settings.HapticStrength
import com.meteor.memory.feature.settings.MediaPickerMode
import com.meteor.memory.feature.settings.SettingsRepository
import com.meteor.memory.feature.settings.UpdateChannel
import com.meteor.memory.system.NotificationFeature
import com.meteor.memory.ui.ai.AiSettingsReader
import com.meteor.memory.update.UpdateService
import com.meteor.memory.update.UpdateState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Result of the "test connection" probe, kept code-only so the UI owns copy. */
data class AiTestState(
    val running: Boolean = false,
    val finished: Boolean = false,
    val ok: Boolean = false,
    val code: Int = 0,
)

/** Model ids fetched from the provider; failure keeps manual entry possible. */
data class AiModelsState(
    val loading: Boolean = false,
    val items: List<String> = emptyList(),
    val failed: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val appLock: AppLock,
    private val appLog: AppLog,
    private val reader: AiSettingsReader,
    private val aiModule: AiModule,
    private val notificationFeature: NotificationFeature,
    private val updateService: UpdateService,
) : ViewModel() {

    private val _notificationsAllowed =
        MutableStateFlow(notificationFeature.canPostNotifications())
    val notificationsAllowed: StateFlow<Boolean> =
        _notificationsAllowed.asStateFlow()

    private val _dailyReminderAllowed =
        MutableStateFlow(notificationFeature.canPostDailyReminder())
    val dailyReminderAllowed: StateFlow<Boolean> = _dailyReminderAllowed.asStateFlow()

    private val _questionReminderAllowed =
        MutableStateFlow(notificationFeature.canPostQuestionReminder())
    val questionReminderAllowed: StateFlow<Boolean> = _questionReminderAllowed.asStateFlow()

    private val _canScheduleExactAlarms = MutableStateFlow(notificationFeature.canScheduleExactAlarms())
    val canScheduleExactAlarms: StateFlow<Boolean> = _canScheduleExactAlarms.asStateFlow()

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

    private val _logSizeBytes = MutableStateFlow(0L)
    val logSizeBytes: StateFlow<Long> = _logSizeBytes.asStateFlow()

    // Starts false and is filled in on IO: hasApiKey() opens the Keystore-backed
    // secret store, which is a binder round trip. Doing it inline in the
    // constructor put a Keystore decrypt on the main thread every time the
    // settings screen was opened (three separate ViewModel instances do this).
    private val _apiKeyPresent = MutableStateFlow(false)
    val apiKeyPresent: StateFlow<Boolean> = _apiKeyPresent.asStateFlow()

    private val _aiTest = MutableStateFlow(AiTestState())
    val aiTest: StateFlow<AiTestState> = _aiTest.asStateFlow()

    private val _aiModels = MutableStateFlow(AiModelsState())
    val aiModels: StateFlow<AiModelsState> = _aiModels.asStateFlow()

    /** True after an attempt to enable the lock on a device with nothing to verify. */
    private val _appLockUnavailable = MutableStateFlow(false)
    val appLockUnavailable: StateFlow<Boolean> = _appLockUnavailable.asStateFlow()

    internal val updateState: StateFlow<UpdateState> = updateService.state

    init {
        refreshLogSize()
        viewModelScope.launch {
            val present = withContext(Dispatchers.IO) { runCatching { reader.hasApiKey() }.getOrDefault(false) }
            _apiKeyPresent.value = present
        }
    }

    fun setDarkMode(mode: DarkMode) {
        viewModelScope.launch {
            repository.setDarkMode(mode)
            appLog.info(TAG, "dark mode=${mode.name}")
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDynamicColor(enabled)
            appLog.info(TAG, "dynamic color=$enabled")
        }
    }

    /**
     * Persists the palette choice as an opaque id.
     *
     * Validation happens in `:app`'s `MeteorPaletteId.fromName`, which falls
     * back to the default for a name this build does not know — so a value
     * written by a newer build can never put the theme into an invalid state.
     */
    fun setPaletteId(id: String) {
        viewModelScope.launch {
            repository.setPaletteId(id)
            appLog.info(TAG, "palette=$id")
        }
    }

    /**
     * 动态流光: whether the palette's hues keep drifting.
     *
     * Picking a palette while dynamic colour is on also turns dynamic colour
     * off, because "I want this palette" and "follow my wallpaper" are
     * contradictory answers to the same question. Without that, choosing a
     * palette under dynamic colour did nothing visible, which read as a broken
     * picker.
     */
    fun setPaletteIdAndDisableDynamicColor(id: String) {
        viewModelScope.launch {
            repository.setDynamicColor(false)
            repository.setPaletteId(id)
            appLog.info(TAG, "palette=$id dynamic color=false")
        }
    }

    fun setDynamicFlowEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDynamicFlowEnabled(enabled)
            appLog.info(TAG, "dynamic flow=$enabled")
        }
    }

    fun setFontScale(scale: FontScale) {
        viewModelScope.launch {
            repository.setFontScale(scale)
            appLog.info(TAG, "font scale=${scale.name}")
        }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAnimationsEnabled(enabled)
            appLog.info(TAG, "animations=$enabled")
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHapticsEnabled(enabled)
            appLog.info(TAG, "haptics=$enabled")
        }
    }

    fun setHapticsStrength(strength: HapticStrength) {
        viewModelScope.launch {
            repository.setHapticsStrength(strength)
            appLog.info(TAG, "haptics strength=${strength.name}")
        }
    }

    fun setShadowsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setShadowsEnabled(enabled)
            appLog.info(TAG, "shadows=$enabled")
        }
    }

    fun setBlurEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBlurEnabled(enabled)
            appLog.info(TAG, "blur=$enabled")
        }
    }

    fun setFloatingTabBar(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFloatingTabBar(enabled)
            appLog.info(TAG, "floating tab bar=$enabled")
        }
    }

    fun setHideStatusBar(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHideStatusBar(enabled)
            appLog.info(TAG, "hide status bar=$enabled")
        }
    }

    /**
     * Never persists "on" when the system has nothing to verify the person
     * against: the next cold start would otherwise sit at a gate nobody can
     * pass. The screen explains this with [appLockUnavailable].
     */
    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                val available = withContext(Dispatchers.IO) {
                    runCatching { appLock.isAuthenticationAvailable() }.getOrDefault(false)
                }
                if (!available) {
                    appLog.warn(TAG, "app lock not enabled: no biometric or lock-screen credential")
                    _appLockUnavailable.value = true
                    return@launch
                }
            }
            _appLockUnavailable.value = false
            repository.setAppLockEnabled(enabled)
            appLog.info(TAG, "app lock requested=$enabled")
        }
    }

    fun dismissAppLockUnavailable() {
        _appLockUnavailable.value = false
    }

    fun setScreenshotProtectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setScreenshotProtectionEnabled(enabled)
            appLog.info(TAG, "screenshot protection=$enabled")
        }
    }

    /** Chooses the media picker for the editors (ADR-059). */
    fun setMediaPickerMode(mode: MediaPickerMode) {
        viewModelScope.launch {
            repository.setMediaPickerMode(mode)
            appLog.info(TAG, "media picker mode=${mode.name}")
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationsEnabled(enabled)
            notificationFeature.syncReminder()
            refreshNotificationPermissions()
            appLog.info(TAG, "notifications enabled=$enabled")
        }
    }

    fun setHeadsUpNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHeadsUpNotificationsEnabled(enabled)
            // syncReminder refreshes the cached switch before the permission
            // checks below choose the heads-up or quiet channel.
            notificationFeature.syncReminder()
            refreshNotificationPermissions()
            appLog.info(TAG, "heads-up notifications enabled=$enabled")
        }
    }

    fun setDiaryReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDiaryReminderEnabled(enabled)
            notificationFeature.syncReminder()
            appLog.info(TAG, "diary reminder enabled=$enabled")
        }
    }

    fun setQuestionReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setQuestionReminderEnabled(enabled)
            notificationFeature.syncReminder()
            appLog.info(TAG, "question reminder enabled=$enabled")
        }
    }

    fun setUpdateNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setUpdateNotificationEnabled(enabled)
            notificationFeature.syncReminder()
            appLog.info(TAG, "update notification enabled=$enabled")
        }
    }

    fun refreshNotificationPermissions() {
        viewModelScope.launch {
            notificationFeature.syncReminder()
            _notificationsAllowed.value = notificationFeature.canPostNotifications()
            _dailyReminderAllowed.value = notificationFeature.canPostDailyReminder()
            _questionReminderAllowed.value = notificationFeature.canPostQuestionReminder()
            _canScheduleExactAlarms.value = notificationFeature.canScheduleExactAlarms()
        }
    }

    fun openNotificationSettings() {
        appLog.info(TAG, "opened notification settings")
        notificationFeature.openNotificationSettings()
    }

    fun openDailyReminderNotificationSettings() {
        appLog.info(TAG, "opened daily reminder channel settings")
        notificationFeature.openDailyReminderNotificationSettings()
    }

    fun openQuestionReminderNotificationSettings() {
        appLog.info(TAG, "opened question reminder channel settings")
        notificationFeature.openQuestionReminderNotificationSettings()
    }

    fun openExactAlarmSettings() {
        appLog.info(TAG, "opened exact alarm settings")
        notificationFeature.openExactAlarmSettings()
    }

    fun openBackgroundRestrictionSettings() {
        appLog.info(TAG, "opened background restriction settings")
        notificationFeature.openBackgroundRestrictionSettings()
    }

    fun setVerboseLogging(enabled: Boolean) {
        viewModelScope.launch {
            repository.setVerboseLogging(enabled)
            appLog.info(TAG, "verbose logging=$enabled")
            withContext(Dispatchers.IO) { appLog.setVerbose(enabled) }
        }
    }

    fun setAutoCheckForUpdates(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoCheckForUpdates(enabled)
            appLog.info(TAG, "auto update check=$enabled")
        }
    }

    /**
     * Chooses the release series the updater follows (ADR-079).
     *
     * A release the previous channel already found stays parked: it is a
     * correctly signed build, and discarding it would only make the person
     * download it again. The next check reads the new channel.
     */
    fun setUpdateChannel(channel: UpdateChannel) {
        viewModelScope.launch {
            repository.setUpdateChannel(channel)
            appLog.info(TAG, "update channel=${channel.name}")
        }
    }

    /**
     * Manual check (ADR-072): asks GitHub which release is newest on the
     * currently selected channel (ADR-079) and shows the download dialog at the
     * shell level; nothing downloads from here.
     */
    fun checkForUpdates() {
        viewModelScope.launch {
            val channel = runCatching { repository.settings.first().updateChannel }
                .getOrDefault(UpdateChannel.STABLE)
            // The skipped version only steers how the prerelease channel ranks a
            // graduation (ADR-082), so it has to travel with the check rather
            // than stay a launch-time concern.
            val skipped = runCatching { repository.skippedUpdateVersion() }.getOrNull()
            appLog.info(TAG, "manual update check, channel=$channel skipped=$skipped")
            updateService.checkForUpdate(
                manual = true,
                channel = channel,
                skipVersion = skipped,
            )
        }
    }

    fun refreshUpdateInstallPermission() {
        updateService.refreshInstallPermission()
    }

    /** Hides the entry and stops every request; never touches archive data. */
    fun setAiEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAiEnabled(enabled)
            appLog.info(TAG, "AI enabled=$enabled")
        }
    }

    /** Only ever called from the consent dialog's confirm button. */
    fun acceptAiConsent() {
        viewModelScope.launch {
            repository.setAiConsentAccepted(true)
            appLog.info(TAG, "AI consent accepted")
        }
    }

    fun setAiModel(model: String) {
        viewModelScope.launch {
            repository.setAiModel(model)
            appLog.info(TAG, "AI model=$model")
        }
    }

    fun setAiReasoning(reasoning: String) {
        viewModelScope.launch {
            repository.setAiReasoning(reasoning)
            appLog.info(TAG, "AI reasoning=$reasoning")
        }
    }

    fun setAiTtsVoice(voice: String) {
        viewModelScope.launch {
            repository.setAiTtsVoice(voice)
            appLog.info(TAG, "AI TTS voice=$voice")
        }
    }

    fun setAiWriteEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAiWriteEnabled(enabled)
            appLog.info(TAG, "AI writes=$enabled")
        }
    }

    fun setAiWriteDiary(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAiWriteDiary(enabled)
            appLog.info(TAG, "AI diary writes=$enabled")
        }
    }

    fun setAiWritePeople(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAiWritePeople(enabled)
            appLog.info(TAG, "AI people writes=$enabled")
        }
    }

    /**
     * Plaintext key for the reveal/copy buttons. Keystore decryption happens on
     * the IO dispatcher; callers must not log or persist the result.
     */
    suspend fun apiKeyOnce(): String? = withContext(Dispatchers.IO) { reader.apiKey() }

    suspend fun saveApiKey(key: String) {
        withContext(Dispatchers.IO) {
            reader.saveApiKey(key)
            reader.hasApiKey()
        }.also {
            _apiKeyPresent.value = it
            appLog.info(TAG, "AI API key saved")
        }
    }

    suspend fun clearApiKey() {
        withContext(Dispatchers.IO) {
            reader.clearApiKey()
        }
        _apiKeyPresent.value = false
        appLog.info(TAG, "AI API key cleared")
    }

    fun testAiConnection() {
        if (_aiTest.value.running) return
        _aiTest.value = AiTestState(running = true)
        viewModelScope.launch {
            val readiness = withContext(Dispatchers.IO) { runCatching { reader.read() }.getOrNull() }
            if (readiness == null || !readiness.config.isConfigured()) {
                appLog.info(TAG, "AI connection test skipped: not configured")
                _aiTest.value = AiTestState(finished = true, ok = false, code = 0)
                return@launch
            }
            val result = runCatching { aiModule.probe(readiness.config) }.getOrNull()
            appLog.info(
                TAG,
                "AI connection test ok=${result?.ok == true} code=${result?.code ?: 0}",
            )
            _aiTest.value = AiTestState(
                finished = true,
                ok = result?.ok == true,
                code = result?.code ?: 0,
            )
        }
    }

    /** Pulls the provider's model ids so the user never has to type one. */
    fun refreshAiModels() {
        if (_aiModels.value.loading) return
        _aiModels.value = AiModelsState(loading = true)
        viewModelScope.launch {
            val readiness = withContext(Dispatchers.IO) { runCatching { reader.read() }.getOrNull() }
            if (readiness == null || !readiness.config.isConfigured()) {
                appLog.info(TAG, "AI model fetch skipped: not configured")
                _aiModels.value = AiModelsState(failed = true)
                return@launch
            }
            val fetched = runCatching { AiModels.fetch(readiness.config) }
            val models = fetched.getOrNull().orEmpty()
            val failure = fetched.exceptionOrNull()
            if (failure == null) {
                appLog.info(TAG, "AI models fetched count=${models.size}")
            } else {
                appLog.warn(TAG, "AI model fetch failed", failure)
            }
            _aiModels.value = AiModelsState(items = models, failed = models.isEmpty())
        }
    }

    fun refreshLogSize() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { appLog.sizeBytes() }
            _logSizeBytes.value = bytes
            appLog.debug(TAG, "log size=$bytes")
        }
    }

    private companion object {
        const val TAG = "Settings"
    }
}
