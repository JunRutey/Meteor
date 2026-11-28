package com.meteor.memory.core.crypto

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The gate degrades on purpose below API 30 and whenever the stricter
 * authenticator set is unavailable; these cases are the difference between a
 * locked archive and an owner who cannot get back in.
 */
class LockAuthModeTest {

    @Test
    fun `below API 30 the prompt cannot carry a CryptoObject`() {
        // Per-use device-credential authorization starts at API 30, so an
        // API 26-29 device with only a PIN must still be able to unlock.
        assertEquals(LockAuthMode.PLAIN, chooseAuthMode(sdkInt = 26, cryptoAuthenticatorsAvailable = true, hasBinding = false))
        assertEquals(LockAuthMode.PLAIN, chooseAuthMode(sdkInt = 29, cryptoAuthenticatorsAvailable = true, hasBinding = true))
    }

    @Test
    fun `strong biometric or lock screen missing degrades the prompt`() {
        // Class 2 biometrics are refused by a CryptoObject prompt, so a device
        // that only reports BIOMETRIC_WEAK lands here.
        assertEquals(LockAuthMode.PLAIN, chooseAuthMode(sdkInt = 33, cryptoAuthenticatorsAvailable = false, hasBinding = false))
    }

    @Test
    fun `API 30 and above without a stored proof enrolls`() {
        assertEquals(LockAuthMode.ENROLL, chooseAuthMode(sdkInt = 30, cryptoAuthenticatorsAvailable = true, hasBinding = false))
        assertEquals(LockAuthMode.ENROLL, chooseAuthMode(sdkInt = 35, cryptoAuthenticatorsAvailable = true, hasBinding = false))
    }

    @Test
    fun `API 30 and above with a stored proof verifies`() {
        assertEquals(LockAuthMode.VERIFY, chooseAuthMode(sdkInt = 30, cryptoAuthenticatorsAvailable = true, hasBinding = true))
        assertEquals(LockAuthMode.VERIFY, chooseAuthMode(sdkInt = 35, cryptoAuthenticatorsAvailable = true, hasBinding = true))
    }
}
