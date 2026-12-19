package com.meteor.memory.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateServiceCacheTest {

    private val current = requireNotNull(ReleaseVersion.parse("1.8.1"))

    @Test
    fun `cached update file name carries a newer release version`() {
        assertEquals(
            ReleaseVersion.parse("1.8.2"),
            UpdateService.cachedUpdateVersionOf("meteor-1.8.2.apk", current),
        )
    }

    @Test
    fun `older, current, partial and foreign cache files are ignored`() {
        assertNull(UpdateService.cachedUpdateVersionOf("meteor-1.8.1.apk", current))
        assertNull(UpdateService.cachedUpdateVersionOf("meteor-1.8.0.apk", current))
        assertNull(UpdateService.cachedUpdateVersionOf("meteor-1.8.2.apk.part", current))
        assertNull(UpdateService.cachedUpdateVersionOf("other-1.8.2.apk", current))
        assertNull(UpdateService.cachedUpdateVersionOf("meteor-not-a-version.apk", current))
    }

    @Test
    fun `prerelease candidates sort against the running version`() {
        val stable = requireNotNull(ReleaseVersion.parse("1.8.2"))

        assertNull(UpdateService.cachedUpdateVersionOf("meteor-1.8.2-rc.1.apk", stable))
        assertEquals(
            ReleaseVersion.parse("1.8.2"),
            UpdateService.cachedUpdateVersionOf("meteor-1.8.2.apk", current),
        )
        assertEquals(
            ReleaseVersion.parse("1.8.3-rc.1"),
            UpdateService.cachedUpdateVersionOf("meteor-1.8.3-rc.1.apk", current),
        )
    }
}
