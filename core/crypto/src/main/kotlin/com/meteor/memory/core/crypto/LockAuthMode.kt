package com.meteor.memory.core.crypto

/**
 * How [EncryptedPrefsAppLock] should drive the system prompt.
 *
 * The plain variants exist because the platform cannot always bind a
 * `CryptoObject` to the prompt: per-use Keystore authorization accepts the
 * device credential only from Android 11 (API 30), so an API 26–29 device whose
 * only credential is a lock-screen PIN would otherwise be unable to unlock at
 * all. Degrading the gate is always better than locking the owner out.
 */
internal enum class LockAuthMode {
    /** Prompt only; the result carries no `CryptoObject`. */
    PLAIN,

    /** Prompt with a `CryptoObject` and store the encrypted proof. */
    ENROLL,

    /** Prompt with a `CryptoObject` and decrypt the stored proof. */
    VERIFY,
}

/** Device credential only joins a `CryptoObject` from Android 11 (API 30). */
private const val CRYPTO_BINDING_MIN_SDK = 30

/**
 * Pure decision table, kept free of Android types so it can be unit tested on
 * the JVM.
 *
 * @param sdkInt `Build.VERSION.SDK_INT` of the current device.
 * @param cryptoAuthenticatorsAvailable whether
 *   `BiometricManager.canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)`
 *   reports success.
 * @param hasBinding whether an encrypted proof is already stored.
 */
internal fun chooseAuthMode(
    sdkInt: Int,
    cryptoAuthenticatorsAvailable: Boolean,
    hasBinding: Boolean,
): LockAuthMode = when {
    sdkInt < CRYPTO_BINDING_MIN_SDK -> LockAuthMode.PLAIN
    !cryptoAuthenticatorsAvailable -> LockAuthMode.PLAIN
    hasBinding -> LockAuthMode.VERIFY
    else -> LockAuthMode.ENROLL
}
