package com.meteor.memory.backup

import com.meteor.memory.feature.settings.AppSettings
import com.meteor.memory.feature.settings.DarkMode
import com.meteor.memory.feature.settings.FontScale
import com.meteor.memory.feature.settings.HapticStrength
import com.meteor.memory.feature.settings.UpdateChannel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSnapshotCodecTest {

    private val settings = AppSettings(
        darkMode = DarkMode.DARK,
        dynamicColor = true,
        animationsEnabled = false,
        shadowsEnabled = false,
        blurEnabled = false,
        floatingTabBar = false,
        hapticsEnabled = false,
        hapticsStrength = HapticStrength.STRONG,
        fontScale = FontScale.LARGE,
        hideStatusBar = true,
        verboseLogging = true,
        autoBackupEnabled = false,
        backupRetention = 12,
        autoCheckForUpdates = false,
        updateChannel = UpdateChannel.PRERELEASE,
        notificationsEnabled = false,
        headsUpNotificationsEnabled = false,
        diaryReminderEnabled = false,
        questionReminderEnabled = false,
        updateNotificationEnabled = false,
        peopleTags = setOf("friend", "colleague"),
        aiEnabled = true,
        aiProvider = "deepseek",
        aiModel = "deepseek-chat",
        aiReasoning = "high",
        aiWriteEnabled = true,
        aiWriteDiary = false,
        aiWritePeople = true,
        aiTtsVoice = "tide",
        aiTotalPromptTokens = 11L,
        aiTotalCompletionTokens = 22L,
        aiTotalCacheHitTokens = 33L,
        aiTotalCacheMissTokens = 44L,
        aiTotalElapsedMs = 55L,
        aiTotalRequests = 6,
        onboardingCompleted = true,
        drawerOrder = listOf("search", "questions", "album", "people", "ai"),
        drawerVisibleItems = setOf("search", "questions", "album"),
    )

    @Test
    fun `snapshot survives an encode and decode round trip`() {
        assertEquals(settings, SettingsSnapshotCodec.decode(SettingsSnapshotCodec.encode(settings)))
    }

    @Test
    fun `missing fields fall back to the app defaults`() {
        assertEquals(AppSettings(), SettingsSnapshotCodec.decode("{}"))
    }

    @Test
    fun `a snapshot without a channel restores the stable channel`() {
        // The channel is additive: a backup written before ADR-079 must not
        // silently put the importing device on prereleases.
        val decoded = SettingsSnapshotCodec.decode("""{"version":1,"autoCheckForUpdates":true}""")

        assertEquals(UpdateChannel.STABLE, decoded.updateChannel)
    }

    @Test
    fun `a snapshot without the master switch keeps notifications on`() {
        val decoded = SettingsSnapshotCodec.decode("""{"version":1,"darkMode":"DARK"}""")

        assertEquals(DarkMode.DARK, decoded.darkMode)
        assertTrue(decoded.notificationsEnabled)
        // Upgrades and older backups enable heads-up by default (ADR-087).
        assertTrue(decoded.headsUpNotificationsEnabled)
        // The new fine-grained switches default on so an upgrade keeps the
        // reminders the old build already sent.
        assertTrue(decoded.diaryReminderEnabled)
        assertTrue(decoded.questionReminderEnabled)
        assertTrue(decoded.updateNotificationEnabled)
        assertTrue(decoded.hapticsEnabled)
        assertEquals(HapticStrength.MEDIUM, decoded.hapticsStrength)
        assertTrue(decoded.shadowsEnabled)
        assertTrue(decoded.blurEnabled)
        // Drawer defaults are restored for snapshots written before 1.7.4.
        assertEquals(AppSettings.DEFAULT_DRAWER_ORDER, decoded.drawerOrder)
        assertEquals(AppSettings.DEFAULT_DRAWER_ORDER.toSet(), decoded.drawerVisibleItems)
    }

    @Test
    fun `a snapshot's tab bar choice is restored`() {
        // The switch was retired for a while and is back (ADR-089), under the
        // same key, so a backup written while it existed still decides how the
        // home bar looks.
        val decoded = SettingsSnapshotCodec.decode(
            """{"version":1,"hideStatusBar":true,"floatingTabBar":false}""",
        )

        assertTrue(decoded.hideStatusBar)
        assertFalse(decoded.floatingTabBar)
    }

    @Test
    fun `an empty drawer visibility set stays empty instead of falling back to all`() {
        val decoded = SettingsSnapshotCodec.decode(
            """{"version":1,"drawerOrder":["search"],"drawerVisibleItems":[]}""",
        )

        assertEquals(listOf("search"), decoded.drawerOrder)
        assertTrue(decoded.drawerVisibleItems.isEmpty())
    }

    @Test
    fun `unknown fields and newer versions are ignored, known fields still load`() {
        val decoded = SettingsSnapshotCodec.decode(
            """{"version":99,"futureField":true,"darkMode":"LIGHT","notificationsEnabled":false}""",
        )

        assertEquals(DarkMode.LIGHT, decoded.darkMode)
        assertFalse(decoded.notificationsEnabled)
    }

    @Test
    fun `snapshot never contains an api key`() {
        val encoded = SettingsSnapshotCodec.encode(settings)
        val root = JSONObject(encoded)

        assertFalse(encoded.contains("apiKey", ignoreCase = true))
        assertFalse(encoded.contains("api_key", ignoreCase = true))
        assertFalse(root.keys().asSequence().any { it.contains("key", ignoreCase = true) })
    }

    @Test
    fun `an api key injected into an old snapshot is dropped on re-encode`() {
        val decoded = SettingsSnapshotCodec.decode(
            """{"version":1,"apiKey":"sk-should-not-survive","darkMode":"DARK"}""",
        )

        assertEquals(DarkMode.DARK, decoded.darkMode)
        assertFalse(SettingsSnapshotCodec.encode(decoded).contains("apiKey", ignoreCase = true))
    }
}
