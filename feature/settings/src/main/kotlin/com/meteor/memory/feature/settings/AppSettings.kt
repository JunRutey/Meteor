package com.meteor.memory.feature.settings

/**
 * Every user-tunable preference lives here and nowhere else (archive R11).
 *
 * Backed by DataStore. UI collects [settings]; changes are applied immediately
 * and persisted across launches.
 */
data class AppSettings(
    val darkMode: DarkMode = DarkMode.FOLLOW_SYSTEM,
    /** Material You wallpaper colours. Only takes effect on Android 12+. */
    val dynamicColor: Boolean = false,
    /**
     * Which shipped colour palette to use when [dynamicColor] is off.
     *
     * Stored as an opaque id rather than an enum: the palettes live in `:app`
     * (they need `ColorScheme`), and a feature module must not depend on the
     * app (R1). `:app` maps this id onto `MeteorPaletteId` and falls back to
     * [DEFAULT_PALETTE_ID] for a name it does not know, so a backup written by a
     * newer build still restores.
     */
    val paletteId: String = DEFAULT_PALETTE_ID,
    /**
     * Dynamic flow (动态流光).
     *
     * When on, the palette's hues keep cycling instead of sitting still: the
     * theme drifts slowly through the accent roles, in both light and dark
     * mode. It is independent of [dynamicColor] and of [paletteId] — it changes
     * how the chosen palette *moves*, not which palette it is.
     */
    val dynamicFlowEnabled: Boolean = false,
    val animationsEnabled: Boolean = true,
    /** 立体阴影效果：关闭后所有页面退回干净的扁平 UI。 */
    val shadowsEnabled: Boolean = true,
    /**
     * 背景模糊效果：悬浮在页面之上的表面（首页底栏、侧边抽屉）把身后的内容
     * 模糊后透出来。Android 12 以下没有 `RenderEffect`，开关在这些设备上不生效，
     * 表面保持不透明。
     */
    val blurEnabled: Boolean = true,
    /**
     * 悬浮底栏：首页底栏是浮在内容之上的胶囊。关闭后底栏固定在页面底部，
     * 内容不再从它背后滚过。默认开；旧版本里显式关掉过它的人，升级后仍然是关的
     * （DataStore 键沿用 `floating_tab_bar`）。
     */
    val floatingTabBar: Boolean = true,
    /**
     * 触感反馈：轻触、切换、确认与失败时的轻微震动。默认开启；系统里关掉
     * 触感时仍由应用内开关独立控制（直接驱动震动器）。
     */
    val hapticsEnabled: Boolean = true,
    /** 震动强度档位：轻柔 / 适中 / 强烈。 */
    val hapticsStrength: HapticStrength = HapticStrength.MEDIUM,
    val fontScale: FontScale = FontScale.SYSTEM,
    /**
     * Draws the app edge-to-edge without the system status bar (1.7.2).
     *
     * Off by default so an upgrade keeps the familiar system chrome; when on,
     * the bar can still be revealed temporarily with a swipe from the top.
     */
    val hideStatusBar: Boolean = false,
    val appLockEnabled: Boolean = false,
    /**
     * Blocks system screenshots and screen recording with `FLAG_SECURE`; the
     * platform also blanks the recent-tasks preview. It is deliberately not a
     * sub-flag of [appLockEnabled]: capture can be allowed again without giving
     * up the biometric gate.
     *
     * [SettingsRepository] falls back to [appLockEnabled] while the user has
     * never touched this switch, so an upgrade keeps the old protection.
     */
    val screenshotProtectionEnabled: Boolean = false,
    /** Record every log level, not just warnings and errors. */
    val verboseLogging: Boolean = false,
    val autoBackupEnabled: Boolean = true,
    val backupRetention: Int = DEFAULT_BACKUP_RETENTION,
    /** Check GitHub Releases on each app process launch; off can be selected in Settings. */
    val autoCheckForUpdates: Boolean = true,
    /**
     * Which release series the updater follows (ADR-079).
     *
     * [UpdateChannel.STABLE] is the default so an upgrade behaves exactly as it
     * always has: only releases published from a `v<major>.<minor>.<patch>` tag.
     * [UpdateChannel.PRERELEASE] additionally accepts the ready-pull-request
     * builds that `Prerelease` publishes, picking whichever version number is
     * highest across both series.
     *
     * This is a runtime preference, not a build flavour: the same install can
     * move between the two channels without being rebuilt, which matters because
     * any number of prereleases may exist at once.
     */
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    /**
     * Master notification switch (ADR-039). It covers both the background update
     * download notification and the once-a-day diary reminder. On by default so
     * an upgrade keeps the update notification behaviour the app always had;
     * [SettingsRepository] falls back to the old per-day reminder switch for
     * installs that explicitly toggled it.
     */
    val notificationsEnabled: Boolean = true,
    /**
     * 悬浮通知（顶部横幅）默认开启 (ADR-087).
     *
     * On Android 8+ the app cannot toggle heads-up on an existing channel.
     * This preference instead selects between the HIGH-importance heads-up
     * channel and a DEFAULT-importance quiet channel. The system still has the
     * final say: a user who muted a channel, disabled app banners or enabled
     * Do Not Disturb keeps that choice on AOSP and on HyperOS.
     */
    val headsUpNotificationsEnabled: Boolean = true,
    /**
     * In-app fine-grained switches under [notificationsEnabled] (1.7.3).
     *
     * The master switch still mutes everything; these let one reminder be
     * silenced without giving up the others. All three default to on so an
     * upgrade keeps the reminders the app already sent.
     */
    val diaryReminderEnabled: Boolean = true,
    val questionReminderEnabled: Boolean = true,
    val updateNotificationEnabled: Boolean = true,
    /**
     * AI entry point (ADR-027). Off by default: a fresh install must not ship a
     * networked feature that is already on. Nothing leaves the device unless
     * this is on, [aiConsentAccepted] is true and a provider + API key is
     * configured. Turning it off hides the entry and stops all requests.
     */
    val aiEnabled: Boolean = false,
    /** Set only after the user accepted the "content leaves the device" dialog. */
    val aiConsentAccepted: Boolean = false,
    /** Provider preset id: `deepseek`, `openai` or `custom`. */
    val aiProvider: String = DEFAULT_AI_PROVIDER,
    /** Only used by the `custom` preset; presets carry their own endpoint. */
    val aiBaseUrl: String = "",
    /** Empty means "use the preset's default model". */
    val aiModel: String = "",
    /** Thinking effort: `auto` / `off` / `low` / `high` / `max` (DeepSeek only). */
    val aiReasoning: String = DEFAULT_AI_REASONING,
    /** When true the model may create/update diaries, moods and people. */
    val aiWriteEnabled: Boolean = false,
    /** Sub-grant of [aiWriteEnabled]: diary entries and moods (ADR-030). */
    val aiWriteDiary: Boolean = true,
    /** Sub-grant of [aiWriteEnabled]: create/update person profiles (ADR-030). */
    val aiWritePeople: Boolean = true,
    /**
     * Labels the user remembered in the people editor: the three built-in
     * relation labels (seeded once, ADR-045) plus any user-authored tag. They
     * are remembered separately from any one profile so the chip stays
     * available after the person is deleted or when creating a new person.
     */
    val peopleTags: Set<String> = emptySet(),
    /** Read-aloud voice id: `stella` (female) or `tide` (male). */
    val aiTtsVoice: String = DEFAULT_AI_TTS_VOICE,
    /** Lifetime token counters, shown on the AI settings page. */
    val aiTotalPromptTokens: Long = 0,
    val aiTotalCompletionTokens: Long = 0,
    val aiTotalCacheHitTokens: Long = 0,
    val aiTotalCacheMissTokens: Long = 0,
    val aiTotalElapsedMs: Long = 0,
    val aiTotalRequests: Int = 0,
    /** Whether the first-launch introduction and birth-date setup were completed. */
    val onboardingCompleted: Boolean = false,
    /**
     * Album grid ordering (ADR-054). Stored as the core-storage
     * `AlbumSortMode` name (`SOURCE_DATE` | `IMPORT_DATE`); the feature-gallery
     * UI owns its own enum and `:app` maps between them. Defaults to
     * `IMPORT_DATE` so an upgrade keeps the exact ordering it always had.
     */
    val albumSortMode: String = DEFAULT_ALBUM_SORT_MODE,
    /**
     * Which file picker the diary/person editors open (ADR-059).
     *
     * [MediaPickerMode.IN_APP] is the default because the in-app picker keeps
     * source metadata (EXIF capture time, MediaStore durations), which the
     * album's "by source date" ordering depends on. [MediaPickerMode.SYSTEM]
     * hands the choice to the platform document picker.
     */
    val mediaPickerMode: MediaPickerMode = MediaPickerMode.IN_APP,
    /**
     * Home drawer item ids in display order. The drawer validates these against
     * the items it knows and appends any newly added item, so an old backup or
     * a future release never hides a feature by accident.
     */
    val drawerOrder: List<String> = DEFAULT_DRAWER_ORDER,
    /** Which drawer item ids are visible; settings itself is always pinned. */
    val drawerVisibleItems: Set<String> = DEFAULT_DRAWER_ORDER.toSet(),
) {
    companion object {
        const val DEFAULT_BACKUP_RETENTION = 7
        const val DEFAULT_AI_PROVIDER = "deepseek"
        const val DEFAULT_AI_REASONING = "auto"
        const val DEFAULT_AI_TTS_VOICE = "stella"
        const val DEFAULT_ALBUM_SORT_MODE = "IMPORT_DATE"
        /** The palette a build with no stored choice uses. */
        const val DEFAULT_PALETTE_ID = "MIST_BLUE"

        /** Stable ids shared with the app-level drawer model. */
        val DEFAULT_DRAWER_ORDER = listOf("questions", "album", "people", "ai", "search")
    }
}

enum class DarkMode { FOLLOW_SYSTEM, DARK, LIGHT }

enum class FontScale { SYSTEM, SMALL, NORMAL, LARGE }

/** 应用内震动反馈强度；与系统触感开关无关。 */
enum class HapticStrength { LIGHT, MEDIUM, STRONG }

/** File picker used by the media insertion flows (ADR-059). */
enum class MediaPickerMode { IN_APP, SYSTEM }

/**
 * Release series the in-app updater follows (ADR-079).
 *
 * Persisted by [name], like [MediaPickerMode], which is why
 * `app/proguard-rules.pro` must keep `-keepclassmembers enum *`: R8 renaming a
 * constant would make a stored channel read back as `STABLE` on a release build
 * and quietly downgrade everyone who opted into prereleases.
 */
enum class UpdateChannel {
    /** Only releases published from a stable tag; GitHub's `/releases/latest`. */
    STABLE,

    /** Stable releases plus the prerelease builds of ready pull requests. */
    PRERELEASE,
}
