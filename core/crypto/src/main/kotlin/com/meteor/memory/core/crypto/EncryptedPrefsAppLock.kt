package com.meteor.memory.core.crypto

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume

/**
 * Biometric-gated app lock implementing the frozen [AppLock] contract.
 *
 * The enabled flag and the verification material live in an
 * EncryptedSharedPreferences namespace that is separate from the AI key
 * namespace (archive §6), so clearing AI credentials never drops the lock.
 *
 * [requireUnlocked] is an in-memory guard for a single process lifetime; the
 * OS keeps the process warm, so a "locked" session is re-armed on cold start.
 *
 * ## Why the prompt carries a `CryptoObject`
 *
 * A prompt whose callback ignores `AuthenticationResult` only proves that some
 * authentication UI was shown: a hooked process can call the callback directly.
 * The `CryptoObject` binds the prompt to a Keystore key created with
 * `setUserAuthenticationRequired(true)`, so the gate opens only when that key
 * successfully decrypts the stored proof. CodeQL's
 * `java/android/insecure-local-authentication` (CWE-287) encodes exactly this
 * requirement.
 *
 * Per-use key authorization of the device credential starts at Android 11
 * (API 30). [chooseAuthMode] carries the full decision table, and its fallbacks
 * exist because degrading the gate is always better than locking the owner out.
 */
class EncryptedPrefsAppLock(
    private val context: Context,
) : AppLock {

    private val prefs: SharedPreferences by lazy { createPreferences(context) }

    @Volatile
    private var sessionUnlocked: Boolean = false

    override fun isEnabled(): Boolean =
        runCatching { prefs.getBoolean(KEY_ENABLED, false) }.getOrDefault(false)

    override fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) {
            sessionUnlocked = true
            // Disabling the lock drops its verification material too: a stale
            // proof would let a later re-enable skip enrollment.
            clearProof()
        }
    }

    override fun requireUnlocked(): Boolean = !isEnabled() || sessionUnlocked

    override fun lock() {
        sessionUnlocked = false
    }

    override fun isAuthenticationAvailable(): Boolean = canAuthenticate(context)

    override suspend fun unlock(activity: FragmentActivity): Boolean {
        if (!isEnabled()) {
            sessionUnlocked = true
            return true
        }
        if (sessionUnlocked) return true
        if (!canAuthenticate(activity)) {
            // No biometrics and no lock screen: do not silently unlock.
            return false
        }

        // The prompt itself must be built and shown on the main thread; only the
        // Keystore and prefs work is moved off it.
        val granted = attemptUnlock(activity)
        if (granted) sessionUnlocked = true
        return granted
    }

    /**
     * One unlock attempt, including the retry after the Keystore invalidated the
     * key (a new biometric was enrolled since the last unlock).
     */
    private suspend fun attemptUnlock(activity: FragmentActivity): Boolean {
        val mode = withContext(Dispatchers.IO) {
            chooseAuthMode(
                sdkInt = Build.VERSION.SDK_INT,
                cryptoAuthenticatorsAvailable = canAuthenticateWithCrypto(context),
                hasBinding = readProof() != null,
            )
        }
        if (mode == LockAuthMode.PLAIN) return prompt(activity, null) == PromptOutcome.Granted

        val outcome = try {
            prompt(activity, mode)
        } catch (_: KeyPermanentlyInvalidatedException) {
            // The enrollment the key was bound to is gone, so the stored proof can
            // never be decrypted again. Drop both and enroll with the current
            // enrollment instead of failing forever.
            PromptOutcome.Unbindable
        }
        return when (outcome) {
            PromptOutcome.Granted -> true
            PromptOutcome.Denied -> false
            PromptOutcome.Unbindable -> reEnroll(activity)
        }
    }

    /**
     * Replaces an unusable proof with a fresh one.
     *
     * Only reached when the bound prompt cannot be armed at all. Failing closed
     * would strand the archive behind a gate nothing can satisfy, and granting
     * would drop the binding, so the proof is re-created under the current
     * enrollment instead.
     */
    private suspend fun reEnroll(activity: FragmentActivity): Boolean {
        clearProof()
        deleteAuthBoundKey()
        val outcome = try {
            prompt(activity, LockAuthMode.ENROLL)
        } catch (_: KeyPermanentlyInvalidatedException) {
            PromptOutcome.Unbindable
        }
        // Still unbindable: fall back to the unbound prompt rather than locking
        // the owner out over a Keystore quirk.
        return when (outcome) {
            PromptOutcome.Granted -> true
            PromptOutcome.Denied -> false
            PromptOutcome.Unbindable -> prompt(activity, null) == PromptOutcome.Granted
        }
    }

    /**
     * Biometrics (Class 2+, so fingerprint, face and iris all qualify) **or**
     * the lock-screen PIN/pattern/password.
     *
     * The device credential is what keeps a phone without an enrolled
     * fingerprint from becoming impossible to unlock: before it was requested
     * here, such a device could never pass the gate. The androidx backport
     * reports SUCCESS whenever the device is secured, and falls back to the
     * confirm-credential activity itself below API 30.
     */
    private fun canAuthenticate(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Stricter than [canAuthenticate]: a `CryptoObject` refuses Class 2
     * biometrics, so this only succeeds with a strong biometric or a lock
     * screen on API 30 and above.
     */
    private fun canAuthenticateWithCrypto(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            BiometricManager.from(context).canAuthenticate(CRYPTO_AUTHENTICATORS) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Shows the system prompt and completes the proof.
     *
     * [mode] is `null` for the unbound prompt. Every other value must arm a
     * `CryptoObject`; when that is impossible the result is
     * [PromptOutcome.Unbindable] and the caller decides what to do.
     */
    private suspend fun prompt(activity: FragmentActivity, mode: LockAuthMode?): PromptOutcome {
        val arming = mode?.let { withContext(Dispatchers.IO) { arm(it) } }
        // A bound mode whose key cannot be armed is reported to the caller: only
        // it knows whether re-enrolling is allowed [reEnroll]. An invalidated key
        // propagates as an exception because it has the same recovery.
        if (arming == Arming.Unavailable) return PromptOutcome.Unbindable
        val armed = arming as? Arming.Armed
        val armedCipher = armed?.cipher
        // The payload only matters for VERIFY; keeping it beside the cipher means
        // the callback never reads mutable instance state.
        val payload = armed?.payload
        val boundMode = if (armedCipher == null) null else mode

        return suspendCancellableCoroutine { continuation ->
            val settled = AtomicBoolean(false)

            fun finish(outcome: PromptOutcome) {
                if (settled.compareAndSet(false, true) && continuation.isActive) {
                    continuation.resume(outcome)
                }
            }

            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (settled.get()) return
                    if (boundMode == null || armedCipher == null) {
                        finish(PromptOutcome.Granted)
                        return
                    }
                    val authenticated = result.cryptoObject?.cipher
                    val granted = runCatching {
                        completeProof(boundMode, authenticated ?: armedCipher, payload)
                    }.getOrDefault(false)
                    finish(if (granted) PromptOutcome.Granted else PromptOutcome.Denied)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    finish(PromptOutcome.Denied)
                }

                override fun onAuthenticationFailed() {
                    // A single bad finger is not terminal; the prompt stays up.
                }
            }

            val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(activity.getString(R.string.meteor_lock_title))
                .setSubtitle(activity.getString(R.string.meteor_lock_subtitle))
                // No negative button text: it is illegal alongside
                // DEVICE_CREDENTIAL (the system provides Cancel) and it is what
                // unlocks the "Use PIN/pattern/password" fallback, which also
                // covers face unlock on devices that expose it to the prompt.
                .setAllowedAuthenticators(
                    if (armedCipher == null) AUTHENTICATORS else CRYPTO_AUTHENTICATORS,
                )
                .build()

            continuation.invokeOnCancellation {
                if (settled.compareAndSet(false, true)) {
                    prompt.cancelAuthentication()
                }
            }

            if (armedCipher != null) {
                prompt.authenticate(info, BiometricPrompt.CryptoObject(armedCipher))
            } else {
                prompt.authenticate(info)
            }
        }
    }

    /**
     * Arms the key for this prompt.
     *
     * The returned `Cipher` is the one handed to `CryptoObject`: a second
     * instance would belong to a different Keystore operation that the per-use
     * authorization does not cover.
     *
     * Throws [KeyPermanentlyInvalidatedException] unchanged — the caller re-enrols
     * on it. Every other failure means "cannot bind right now" and degrades.
     */
    private fun arm(mode: LockAuthMode): Arming {
        val cipher = try {
            Cipher.getInstance(TRANSFORMATION)
        } catch (_: Exception) {
            return Arming.Unavailable
        }
        val key = try {
            authBoundKey()
        } catch (_: Exception) {
            return Arming.Unavailable
        }

        // `init` is where a key invalidated by a new enrollment fails, and it is
        // also where the per-use authorization window opens.
        try {
            return if (mode == LockAuthMode.VERIFY) {
                val proof = readProof() ?: return Arming.Unavailable
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, proof.iv))
                Arming.Armed(cipher, proof.ciphertext)
            } else {
                cipher.init(Cipher.ENCRYPT_MODE, key)
                Arming.Armed(cipher, null)
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw e
        } catch (_: Exception) {
            return Arming.Unavailable
        }
    }

    /**
     * Runs the authenticated operation. Returns false whenever the operation
     * itself fails, so a prompt that was merely displayed cannot open the app.
     */
    private fun completeProof(mode: LockAuthMode, cipher: Cipher, payload: ByteArray?): Boolean =
        when (mode) {
            LockAuthMode.ENROLL -> {
                val sealed = cipher.doFinal(PROOF_PLAINTEXT)
                writeProof(iv = cipher.iv, ciphertext = sealed)
                true
            }

            LockAuthMode.VERIFY -> {
                val opened = payload?.let { cipher.doFinal(it) }
                val matches = opened != null && opened.contentEquals(PROOF_PLAINTEXT)
                if (!matches) clearProof()
                matches
            }

            // Unreachable: a PLAIN prompt never carries a bound cipher, so the
            // callback short-circuits before calling this.
            LockAuthMode.PLAIN -> false
        }

    /** `(iv, ciphertext)` of the stored proof, or `null` when none is enrolled. */
    private fun readProof(): StoredProof? = runCatching {
        val value = prefs.getString(KEY_PROOF, null) ?: return@runCatching null
        val separator = value.indexOf('|')
        if (separator <= 0) return@runCatching null
        val iv = Base64.decode(value.substring(0, separator), Base64.NO_WRAP)
        val body = Base64.decode(value.substring(separator + 1), Base64.NO_WRAP)
        StoredProof(iv, body)
    }.getOrNull()

    private fun writeProof(iv: ByteArray, ciphertext: ByteArray) {
        val encoded = buildString {
            append(Base64.encodeToString(iv, Base64.NO_WRAP))
            append('|')
            append(Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        }
        prefs.edit().putString(KEY_PROOF, encoded).apply()
    }

    private fun clearProof() {
        runCatching { prefs.edit().remove(KEY_PROOF).apply() }
    }

    private fun deleteAuthBoundKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(LOCK_KEY_ALIAS)) keyStore.deleteEntry(LOCK_KEY_ALIAS)
        }
    }

    private fun authBoundKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(LOCK_KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            LOCK_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            // Per-use authorization (no validity window): every unlock needs a
            // fresh authentication. This is the CWE-287 requirement.
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // API 30 adds per-use device-credential authorization. Below it a
            // per-use key accepts strong biometrics only, which is why
            // [chooseAuthMode] stays on the unbound prompt there.
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
        }

        generator.init(builder.build())
        return generator.generateKey()
    }

    private fun createPreferences(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    /** Keystore output for one stored proof. */
    private class StoredProof(val iv: ByteArray, val ciphertext: ByteArray)

    /** Outcome of arming the auth-bound key for one prompt. */
    private sealed interface Arming {
        /** The cipher is armed and must be passed to `CryptoObject`. */
        class Armed(val cipher: Cipher, val payload: ByteArray?) : Arming

        /** The key cannot be bound right now; the prompt degrades. */
        data object Unavailable : Arming
    }

    /** How one system prompt ended. */
    private enum class PromptOutcome {
        /** Verified against the proof, or the unbound prompt was accepted. */
        Granted,

        /** Cancelled, failed, or the proof did not decrypt. */
        Denied,

        /** The bound prompt could not be armed at all. */
        Unbindable,
    }

    private companion object {
        /** Archive §6: namespace `app_lock`. */
        const val PREFS_NAME = "meteor_app_lock"
        const val KEY_ENABLED = "app_lock_enabled"

        /**
         * The encrypted proof the gate decrypts. Its content is irrelevant; what
         * matters is that producing it requires a Keystore-authorized operation.
         */
        const val KEY_PROOF = "app_lock_proof"

        const val LOCK_KEY_ALIAS = "meteor_app_lock_key"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BITS = 256
        const val TAG_BITS = 128

        val PROOF_PLAINTEXT = "meteor-app-lock-ok".toByteArray(Charsets.UTF_8)

        /**
         * Class 2+ biometrics (fingerprint, face, iris) plus the device
         * credential as the mandatory fallback.
         */
        val AUTHENTICATORS: Int =
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        /**
         * Authenticators a `CryptoObject` prompt accepts: Class 3 biometrics
         * only, plus the device credential on API 30+.
         */
        val CRYPTO_AUTHENTICATORS: Int =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
}
