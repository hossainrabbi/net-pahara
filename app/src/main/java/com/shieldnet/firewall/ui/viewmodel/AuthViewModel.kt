package com.shieldnet.firewall.ui.viewmodel

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import com.shieldnet.firewall.data.preferences.ParentalPreferencesRepository
import com.shieldnet.firewall.data.preferences.PinHasher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AuthViewModel(
    private val preferencesRepository: ParentalPreferencesRepository
) : ViewModel() {

    val isPinConfigured: StateFlow<Boolean> = preferencesRepository.isPinConfigured
    val pinLength: StateFlow<Int> = preferencesRepository.pinLength
    val isBiometricEnabled: StateFlow<Boolean> = preferencesRepository.isBiometricEnabled

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private var isSystemScreenOpen = false
    private var leftAppAtElapsedMillis: Long? = null

    /** Call before opening a system screen from this app; coming straight back needs no PIN. */
    fun onOpeningSystemScreen() {
        isSystemScreenOpen = true
    }

    /** Locks when the app leaves the foreground, unless the parent went to a system screen. */
    fun onAppBackgrounded() {
        if (isSystemScreenOpen) {
            leftAppAtElapsedMillis = SystemClock.elapsedRealtime()
        } else {
            lockSession()
        }
    }

    fun onAppForegrounded() {
        val leftAt = leftAppAtElapsedMillis
        if (leftAt != null && SystemClock.elapsedRealtime() - leftAt > SYSTEM_SCREEN_GRACE_MILLIS) {
            lockSession()
        }
        leftAppAtElapsedMillis = null
    }

    /** The app is in use again, so the next exit must lock. */
    fun onAppResumed() {
        isSystemScreenOpen = false
    }

    fun lockSession() {
        if (preferencesRepository.isPinConfigured.value) {
            _isUnlocked.value = false
        }
    }

    fun createInitialPin(pin: String): Boolean {
        if (!PinHasher.isValidPinFormat(pin)) return false
        val saved = preferencesRepository.setupOrUpdatePin(pin)
        if (saved) {
            _isUnlocked.value = true
        }
        return saved
    }

    fun verifyAndUnlock(candidatePin: String): Boolean {
        val valid = preferencesRepository.verifyPin(candidatePin)
        if (valid) {
            _isUnlocked.value = true
        }
        return valid
    }

    fun verifyPinOnly(candidatePin: String): Boolean {
        return preferencesRepository.verifyPin(candidatePin)
    }

    fun pinLockoutRemainingMillis(): Long = preferencesRepository.pinLockoutRemainingMillis()

    fun onBiometricAuthenticated() {
        preferencesRepository.clearFailedAttempts()
        _isUnlocked.value = true
    }

    fun changePin(currentPin: String, newPin: String): ChangePinResult {
        if (!preferencesRepository.verifyPin(currentPin)) {
            return ChangePinResult.WRONG_CURRENT_PIN
        }
        if (!PinHasher.isValidPinFormat(newPin)) {
            return ChangePinResult.INVALID_NEW_PIN
        }
        val updated = preferencesRepository.setupOrUpdatePin(newPin)
        return if (updated) ChangePinResult.SUCCESS else ChangePinResult.INVALID_NEW_PIN
    }

    fun setBiometricEnabled(enabled: Boolean) {
        preferencesRepository.setBiometricEnabled(enabled)
    }

    private companion object {
        const val SYSTEM_SCREEN_GRACE_MILLIS = 60_000L
    }
}

enum class ChangePinResult {
    SUCCESS,
    WRONG_CURRENT_PIN,
    INVALID_NEW_PIN
}
