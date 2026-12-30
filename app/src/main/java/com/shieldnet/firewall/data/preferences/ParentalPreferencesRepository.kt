package com.shieldnet.firewall.data.preferences

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ParentalPreferencesRepository(context: Context) {

    private val storageContext: Context =
        context.applicationContext.createDeviceProtectedStorageContext()

    private val prefs: SharedPreferences = createSecurePreferences(storageContext)

    private val _isPinConfigured = MutableStateFlow(hasStoredPin())
    val isPinConfigured: StateFlow<Boolean> = _isPinConfigured.asStateFlow()

    private val _pinLength = MutableStateFlow(prefs.getInt(KEY_PIN_LENGTH, 4).coerceIn(4, 6))
    val pinLength: StateFlow<Int> = _pinLength.asStateFlow()

    private val _isBiometricEnabled = MutableStateFlow(prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false))
    val isBiometricEnabled: StateFlow<Boolean> = _isBiometricEnabled.asStateFlow()

    private val _isMasterFirewallEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_MASTER_FIREWALL_ENABLED, true)
    )
    val isMasterFirewallEnabled: StateFlow<Boolean> = _isMasterFirewallEnabled.asStateFlow()

    /** End of a timed pause, or null when protection is on or paused without a limit. */
    private val _pausedUntilEpochMillis = MutableStateFlow(readLong(KEY_PAUSED_UNTIL))
    val pausedUntilEpochMillis: StateFlow<Long?> = _pausedUntilEpochMillis.asStateFlow()

    /** When auto-block was turned on, or null while it is off. */
    private val _autoBlockNewAppsSince = MutableStateFlow(readLong(KEY_AUTO_BLOCK_SINCE))
    val autoBlockNewAppsSince: StateFlow<Long?> = _autoBlockNewAppsSince.asStateFlow()

    private fun readLong(key: String): Long? = prefs.getLong(key, 0L).takeIf { it > 0L }

    private fun hasStoredPin(): Boolean {
        val hash = prefs.getString(KEY_PIN_HASH, null)
        val salt = prefs.getString(KEY_PIN_SALT, null)
        return !hash.isNullOrBlank() && !salt.isNullOrBlank()
    }

    fun setupOrUpdatePin(newPin: String): Boolean {
        if (!PinHasher.isValidPinFormat(newPin)) return false
        val salt = PinHasher.generateSaltBase64()
        val hash = PinHasher.hashPinSha256(newPin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .putInt(KEY_PIN_LENGTH, newPin.length)
            .apply()
        _pinLength.value = newPin.length
        _isPinConfigured.value = true
        return true
    }

    /** Checks the PIN. Always false during a lockout, even for the right PIN. */
    @Synchronized
    fun verifyPin(candidatePin: String): Boolean {
        if (pinLockoutRemainingMillis() > 0L) return false
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val isValid = PinHasher.verifyPin(candidatePin, salt, expectedHash)
        if (isValid) {
            clearFailedAttempts()
        } else {
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1)
                .putLong(KEY_LAST_FAILURE_ELAPSED, SystemClock.elapsedRealtime())
                .commit()
        }
        return isValid
    }

    fun clearFailedAttempts() {
        prefs.edit().remove(KEY_FAILED_ATTEMPTS).remove(KEY_LAST_FAILURE_ELAPSED).apply()
    }

    /** Uses time since boot, so changing the phone clock cannot shorten a lockout. */
    @Synchronized
    fun pinLockoutRemainingMillis(): Long {
        val duration = PinLockout.durationMillis(prefs.getInt(KEY_FAILED_ATTEMPTS, 0))
        if (duration == 0L) return 0L
        val now = SystemClock.elapsedRealtime()
        var failedAt = prefs.getLong(KEY_LAST_FAILURE_ELAPSED, 0L)
        if (failedAt > now) { // The phone was restarted: start the wait again.
            failedAt = now
            prefs.edit().putLong(KEY_LAST_FAILURE_ELAPSED, now).apply()
        }
        return (failedAt + duration - now).coerceAtLeast(0L)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        _isBiometricEnabled.value = enabled
    }

    fun resumeFirewall() {
        prefs.edit().putBoolean(KEY_MASTER_FIREWALL_ENABLED, true).remove(KEY_PAUSED_UNTIL).apply()
        _pausedUntilEpochMillis.value = null
        _isMasterFirewallEnabled.value = true
    }

    fun pauseFirewall(durationMillis: Long?) {
        val until = durationMillis?.let { System.currentTimeMillis() + it }
        prefs.edit()
            .putBoolean(KEY_MASTER_FIREWALL_ENABLED, false)
            .putLong(KEY_PAUSED_UNTIL, until ?: 0L)
            .apply()
        _pausedUntilEpochMillis.value = until
        _isMasterFirewallEnabled.value = false
    }

    fun resumeIfPauseExpired() {
        val until = _pausedUntilEpochMillis.value ?: return
        if (System.currentTimeMillis() >= until) resumeFirewall()
    }

    fun setAutoBlockNewApps(enabled: Boolean) {
        val since = if (enabled) System.currentTimeMillis() else null
        prefs.edit().putLong(KEY_AUTO_BLOCK_SINCE, since ?: 0L).apply()
        _autoBlockNewAppsSince.value = since
    }

    fun isMasterFirewallEnabledSnapshot(): Boolean {
        return prefs.getBoolean(KEY_MASTER_FIREWALL_ENABLED, true)
    }

    companion object {
        private const val TAG = "ParentalPrefsRepo"
        private const val ENCRYPTED_PREFS_FILE = "shieldnet_parental_secure_prefs"
        private const val FALLBACK_PREFS_FILE = "shieldnet_parental_fallback_prefs"

        private const val KEY_PIN_HASH = "parent_pin_sha256_hash"
        private const val KEY_PIN_SALT = "parent_pin_salt"
        private const val KEY_PIN_LENGTH = "parent_pin_length"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_unlock_enabled"
        private const val KEY_MASTER_FIREWALL_ENABLED = "master_firewall_enabled"
        private const val KEY_PAUSED_UNTIL = "paused_until_epoch_millis"
        private const val KEY_AUTO_BLOCK_SINCE = "auto_block_new_apps_since"
        private const val KEY_FAILED_ATTEMPTS = "pin_failed_attempts"
        private const val KEY_LAST_FAILURE_ELAPSED = "pin_last_failure_elapsed"

        @Suppress("DEPRECATION")
        private fun createSecurePreferences(deviceProtectedContext: Context): SharedPreferences {
            return try {
                val masterKey = MasterKey.Builder(deviceProtectedContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()

                EncryptedSharedPreferences.create(
                    deviceProtectedContext,
                    ENCRYPTED_PREFS_FILE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e: Exception) {
                Log.w(TAG, "EncryptedSharedPreferences unavailable, falling back to salted SHA-256 prefs", e)
                deviceProtectedContext.getSharedPreferences(FALLBACK_PREFS_FILE, Context.MODE_PRIVATE)
            }
        }
    }
}
