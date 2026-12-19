package com.meteor.memory.feature.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryTest {

    @Test
    fun hapticsDefaultOnAndPersistIndependently() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        val defaults = repository.settings.first()
        assertTrue(defaults.hapticsEnabled)
        assertEquals(HapticStrength.MEDIUM, defaults.hapticsStrength)
        assertTrue(defaults.shadowsEnabled)
        assertTrue(defaults.blurEnabled)
        assertTrue(defaults.floatingTabBar)

        repository.setHapticsEnabled(false)
        repository.setHapticsStrength(HapticStrength.STRONG)
        repository.setShadowsEnabled(false)
        repository.setBlurEnabled(false)

        val updated = repository.settings.first()
        assertFalse(updated.hapticsEnabled)
        assertEquals(HapticStrength.STRONG, updated.hapticsStrength)
        assertFalse(updated.shadowsEnabled)
        assertFalse(updated.blurEnabled)
        // Turning haptics off must not turn interface animations off with it.
        assertTrue(updated.animationsEnabled)
    }

    @Test
    fun backupSnapshotRestoresHapticsPreference() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        repository.applyBackupSnapshot(
            AppSettings(
                hapticsEnabled = false,
                hapticsStrength = HapticStrength.LIGHT,
                shadowsEnabled = false,
                blurEnabled = false,
            ),
        )

        val restored = repository.settings.first()
        assertFalse(restored.hapticsEnabled)
        assertEquals(HapticStrength.LIGHT, restored.hapticsStrength)
        assertFalse(restored.shadowsEnabled)
        assertFalse(restored.blurEnabled)
    }

    @Test
    fun floatingTabBarDefaultsOnAndHonoursTheRetiredSwitchKey() = runBlocking {
        val repository = SettingsRepository(FakePreferencesDataStore(mutablePreferencesOf()))

        assertTrue(repository.settings.first().floatingTabBar)

        repository.setFloatingTabBar(false)

        assertFalse(repository.settings.first().floatingTabBar)

        // The key is the one the retired switch of the same name wrote, so an
        // install that turned the floating bar off back then keeps the docked
        // bar it asked for (ADR-089).
        val legacy = SettingsRepository(
            FakePreferencesDataStore(
                mutablePreferencesOf(booleanPreferencesKey("floating_tab_bar") to false),
            ),
        )

        assertFalse(legacy.settings.first().floatingTabBar)
    }

    @Test
    fun screenshotProtectionFollowsAppLockUntilSetExplicitly() = runBlocking {
        val store = FakePreferencesDataStore(
            mutablePreferencesOf(booleanPreferencesKey("app_lock_enabled") to true),
        )
        val repository = SettingsRepository(store)

        // An upgrade from a build without the switch keeps the old protection.
        assertTrue(repository.settings.first().screenshotProtectionEnabled)

        repository.setScreenshotProtectionEnabled(false)

        // The user's explicit choice wins and no longer follows the lock.
        assertFalse(repository.settings.first().screenshotProtectionEnabled)
        repository.setAppLockEnabled(false)
        assertFalse(repository.settings.first().screenshotProtectionEnabled)
    }

    @Test
    fun screenshotProtectionCanBeEnabledWithoutAppLock() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        assertFalse(repository.settings.first().screenshotProtectionEnabled)

        repository.setScreenshotProtectionEnabled(true)

        assertTrue(repository.settings.first().screenshotProtectionEnabled)
    }

    @Test
    fun defaultPeopleTagsAreSeededOnlyOnce() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        repository.seedPeopleTags(listOf("family", "friend", "former"))
        // The edit page may be the next screen opened; the marker must make the
        // second call a no-op instead of adding or resurrecting anything.
        repository.seedPeopleTags(listOf("family", "friend", "former", "other"))

        assertEquals(
            setOf("family", "friend", "former"),
            repository.settings.first().peopleTags,
        )
    }

    @Test
    fun deletedDefaultPeopleTagIsNotSeededAgain() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)
        val defaults = listOf("family", "friend", "former")

        repository.seedPeopleTags(defaults)
        repository.removePeopleTag("friend")
        repository.seedPeopleTags(defaults)

        assertEquals(setOf("family", "former"), repository.settings.first().peopleTags)
    }

    @Test
    fun seedingPeopleTagsKeepsTagsRememberedBeforeTheUpgrade() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        repository.addPeopleTag("colleague")
        repository.seedPeopleTags(listOf(" family ", "", "friend", "former"))

        assertEquals(
            setOf("colleague", "family", "friend", "former"),
            repository.settings.first().peopleTags,
        )
    }

    @Test
    fun peopleTagsPersistAndRemoveIdempotently() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        repository.addPeopleTag("colleague")
        repository.addPeopleTag("classmate")
        repository.addPeopleTag("colleague")
        assertEquals(
            setOf("colleague", "classmate"),
            repository.settings.first().peopleTags,
        )

        // Removing a tag that was never remembered is a no-op.
        repository.removePeopleTag("missing")
        assertEquals(
            setOf("colleague", "classmate"),
            repository.settings.first().peopleTags,
        )

        repository.removePeopleTag("colleague")
        repository.removePeopleTag("colleague")
        assertEquals(setOf("classmate"), repository.settings.first().peopleTags)
    }

    @Test
    fun notificationsMasterSwitchUsesLegacyReminderValue() = runBlocking {
        val store = FakePreferencesDataStore(
            mutablePreferencesOf(booleanPreferencesKey("diary_reminder_enabled") to false),
        )
        val repository = SettingsRepository(store)

        assertFalse(repository.settings.first().notificationsEnabled)

        repository.migrateNotificationsMasterSwitch()

        assertFalse(repository.settings.first().notificationsEnabled)
    }

    @Test
    fun notificationsMasterSwitchDefaultsOnWhenLegacyKeyWasNeverTouched() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        assertTrue(repository.settings.first().notificationsEnabled)

        repository.migrateNotificationsMasterSwitch()

        assertTrue(repository.settings.first().notificationsEnabled)
    }

    @Test
    fun notificationSubSwitchesDefaultOnAndPersistIndependently() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        val defaults = repository.settings.first()
        assertTrue(defaults.diaryReminderEnabled)
        assertTrue(defaults.questionReminderEnabled)
        assertTrue(defaults.updateNotificationEnabled)

        repository.setDiaryReminderEnabled(false)
        repository.setQuestionReminderEnabled(false)
        repository.setUpdateNotificationEnabled(false)

        val updated = repository.settings.first()
        assertFalse(updated.diaryReminderEnabled)
        assertFalse(updated.questionReminderEnabled)
        assertFalse(updated.updateNotificationEnabled)
        // The master switch is a separate switch, not implied by the sub ones.
        assertTrue(updated.notificationsEnabled)
    }

    @Test
    fun headsUpNotificationsDefaultOnAndPersistIndependently() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        assertTrue(repository.settings.first().headsUpNotificationsEnabled)

        repository.setHeadsUpNotificationsEnabled(false)

        val updated = repository.settings.first()
        assertFalse(updated.headsUpNotificationsEnabled)
        // Turning the banner off must not mute the reminders themselves.
        assertTrue(updated.notificationsEnabled)
        assertTrue(updated.diaryReminderEnabled)
        assertTrue(updated.questionReminderEnabled)
        assertTrue(updated.updateNotificationEnabled)
    }

    @Test
    fun backupSnapshotRestoresHeadsUpNotificationChoice() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        repository.applyBackupSnapshot(AppSettings(headsUpNotificationsEnabled = false))

        assertFalse(repository.settings.first().headsUpNotificationsEnabled)
    }

    @Test
    fun drawerConfigDefaultsToEveryItemAndPersistsOrderAndVisibility() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        val defaults = repository.settings.first()
        assertEquals(AppSettings.DEFAULT_DRAWER_ORDER, defaults.drawerOrder)
        assertEquals(
            AppSettings.DEFAULT_DRAWER_ORDER.toSet(),
            defaults.drawerVisibleItems,
        )

        repository.setDrawerConfig(
            order = listOf("search", "album", "questions"),
            visibleItems = setOf("search", "album"),
        )

        val updated = repository.settings.first()
        assertEquals(listOf("search", "album", "questions"), updated.drawerOrder)
        assertEquals(setOf("search", "album"), updated.drawerVisibleItems)
    }

    @Test
    fun albumSortModeDefaultsToImportDate() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        assertEquals("IMPORT_DATE", repository.settings.first().albumSortMode)
    }

    @Test
    fun albumSortModePersistsAndRejectsUnknownNames() = runBlocking {
        val store = FakePreferencesDataStore(mutablePreferencesOf())
        val repository = SettingsRepository(store)

        repository.setAlbumSortMode("SOURCE_DATE")
        assertEquals("SOURCE_DATE", repository.settings.first().albumSortMode)

        repository.setAlbumSortMode("IMPORT_DATE")
        assertEquals("IMPORT_DATE", repository.settings.first().albumSortMode)

        // Unknown names are ignored and the previous value is kept.
        repository.setAlbumSortMode("NEWEST")
        assertEquals("IMPORT_DATE", repository.settings.first().albumSortMode)
    }

    @Test
    fun backupSnapshotKeepsDeviceSecurityPreferences() = runBlocking {
        val store = FakePreferencesDataStore(
            mutablePreferencesOf(
                booleanPreferencesKey("app_lock_enabled") to true,
                booleanPreferencesKey("screenshot_protection_enabled") to true,
            ),
        )
        val repository = SettingsRepository(store)

        repository.applyBackupSnapshot(
            AppSettings(
                darkMode = DarkMode.DARK,
                appLockEnabled = false,
                screenshotProtectionEnabled = false,
                notificationsEnabled = false,
            ),
        )

        val restored = repository.settings.first()
        assertEquals(DarkMode.DARK, restored.darkMode)
        assertFalse(restored.notificationsEnabled)
        // Device-bound security choices are never imported from a backup.
        assertTrue(restored.appLockEnabled)
        assertTrue(restored.screenshotProtectionEnabled)
    }

    private class FakePreferencesDataStore(
        initial: Preferences,
    ) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)

        override val data: Flow<Preferences> = state

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }
}
