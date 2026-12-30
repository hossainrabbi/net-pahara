package com.shieldnet.firewall.util

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.shieldnet.firewall.R

object BiometricAuthHelper {

    fun promptBiometric(
        activity: FragmentActivity,
        localizedContext: Context = activity,
        title: String = localizedContext.getString(R.string.bio_title),
        subtitle: String = localizedContext.getString(R.string.bio_subtitle),
        negativeButtonText: String = localizedContext.getString(R.string.bio_negative),
        onAuthenticated: () -> Unit,
        onErrorMessage: (String?) -> Unit = {}
    ) {
        if (!SystemPermissionHelper.isBiometricReady(activity)) {
            onErrorMessage(localizedContext.getString(R.string.bio_not_enrolled))
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onAuthenticated()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                val ignoredCodes = setOf(
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_CANCELED
                )
                if (errorCode !in ignoredCodes) {
                    onErrorMessage(errString.toString())
                }
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .setNegativeButtonText(negativeButtonText)
            .setConfirmationRequired(false)
            .build()

        runCatching {
            BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
        }.onFailure {
            onErrorMessage(localizedContext.getString(R.string.bio_failed_fallback))
        }
    }
}
