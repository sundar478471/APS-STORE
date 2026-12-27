package com.abiramipaperstores.inventory.authentication

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricStatus {
    READY,
    NO_HARDWARE,
    NOT_ENROLLED,
    HARDWARE_UNAVAILABLE
}

object BiometricPromptManager {

    fun getBiometricStatus(context: Context): BiometricStatus {
        val biometricManager = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG
        return when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.READY
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NOT_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricStatus.HARDWARE_UNAVAILABLE
            else -> BiometricStatus.HARDWARE_UNAVAILABLE
        }
    }

    fun showBiometricPrompt(
        activity: FragmentActivity,
        title: String = "APS STOCK Biometric Sign-In",
        subtitle: String = "Scan your fingerprint or face to sign in",
        cryptoObject: BiometricPrompt.CryptoObject? = null,
        onSuccess: (BiometricPrompt.AuthenticationResult) -> Unit,
        onError: (String?) -> Unit,
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onError("Activity is no longer valid.")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess(result)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    // If user cancelled or tapped negative button ("Use Password"), close dialog silently without error banner
                    if (
                        (errorCode == BiometricPrompt.ERROR_USER_CANCELED) ||
                        (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) ||
                        (errorCode == BiometricPrompt.ERROR_CANCELED)
                    ) {
                        onError(null) // Silent cancellation
                    } else {
                        val friendlyMsg = mapBiometricErrorCodeToUserMessage(errorCode, errString.toString())
                        onError(friendlyMsg)
                    }
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Use Password")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG) // Weak does not support CryptoObject
            .build()

        if (cryptoObject != null) {
            biometricPrompt.authenticate(promptInfo, cryptoObject)
        } else {
            biometricPrompt.authenticate(promptInfo)
        }
    }

    private fun mapBiometricErrorCodeToUserMessage(errorCode: Int, defaultMsg: String): String {
        return when (errorCode) {
            BiometricPrompt.ERROR_LOCKOUT -> "Too many failed attempts. Please sign in using your password."
            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "Biometric lockout enabled. Please sign in with password or unlock in device settings."
            BiometricPrompt.ERROR_NO_BIOMETRICS -> "No fingerprint or face is enrolled on this device. Please set up biometric authentication in device settings."
            BiometricPrompt.ERROR_HW_UNAVAILABLE -> "Biometric sensor is currently busy or unavailable. Please try again."
            BiometricPrompt.ERROR_HW_NOT_PRESENT -> "Biometric sensor is not supported on this device."
            else -> defaultMsg.ifBlank { "Biometric authentication failed. Please try password login." }
        }
    }
}
