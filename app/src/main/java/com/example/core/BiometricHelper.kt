package com.example.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricStatus {
    AVAILABLE,
    NONE_ENROLLED,
    UNAVAILABLE
}

data class BiometricCapabilities(
    val hasFingerprintHardware: Boolean,
    val hasFaceHardware: Boolean,
    val strongStatus: BiometricStatus,
    val anyBiometricStatus: BiometricStatus
) {
    fun statusFor(strongOnly: Boolean): BiometricStatus {
        return if (strongOnly) strongStatus else anyBiometricStatus
    }

    fun summaryText(strongOnly: Boolean): String {
        val activeStatus = statusFor(strongOnly)
        return when (activeStatus) {
            BiometricStatus.AVAILABLE -> when {
                strongOnly -> "Fingerprint only (strong lock)"
                hasFaceHardware && hasFingerprintHardware -> "Fingerprint & Face (phone decides which to show)"
                hasFaceHardware -> "Face recognition available"
                else -> "Fingerprint & Face requested (phone decides)"
            }
            BiometricStatus.NONE_ENROLLED -> when {
                hasFaceHardware && hasFingerprintHardware -> "Add Fingerprint or Face in phone Settings"
                hasFingerprintHardware -> "Add a Fingerprint in phone Settings"
                hasFaceHardware -> "Add Face recognition in phone Settings"
                else -> "No biometrics set up on this device"
            }
            BiometricStatus.UNAVAILABLE -> "Biometrics unavailable on this device"
        }
    }
}

object BiometricHelper {
    private const val STRONG_OR_WEAK =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK

    private const val STRONG_ONLY = BiometricManager.Authenticators.BIOMETRIC_STRONG

    fun getStatus(context: Context, strongOnly: Boolean = false): BiometricStatus {
        val manager = BiometricManager.from(context)
        val authenticators = if (strongOnly) STRONG_ONLY else STRONG_OR_WEAK
        return mapCanAuthenticate(manager.canAuthenticate(authenticators))
    }

    fun getCapabilities(context: Context): BiometricCapabilities {
        val pm = context.packageManager
        val manager = BiometricManager.from(context)
        return BiometricCapabilities(
            hasFingerprintHardware = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT),
            hasFaceHardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                pm.hasSystemFeature(PackageManager.FEATURE_FACE)
            } else {
                false
            },
            strongStatus = mapCanAuthenticate(manager.canAuthenticate(STRONG_ONLY)),
            anyBiometricStatus = mapCanAuthenticate(manager.canAuthenticate(STRONG_OR_WEAK))
        )
    }

    private fun mapCanAuthenticate(result: Int): BiometricStatus {
        return when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NONE_ENROLLED
            else -> BiometricStatus.UNAVAILABLE
        }
    }

    fun showPrompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        strongOnly: Boolean = false,
        onSuccess: () -> Unit,
        onFallbackToPin: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (LockStateManager.isBiometricPromptActive) return
        val authenticators = if (strongOnly) STRONG_ONLY else STRONG_OR_WEAK
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                LockStateManager.isBiometricPromptActive = false
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                LockStateManager.isBiometricPromptActive = false
                when (errorCode) {
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_CANCELED -> onFallbackToPin()
                    else -> onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                // System prompt keeps listening and vibrates automatically
            }
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(authenticators)
            .setConfirmationRequired(false)
            .build()

        LockStateManager.isBiometricPromptActive = true
        runCatching {
            BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
        }.onFailure {
            LockStateManager.isBiometricPromptActive = false
            onFallbackToPin()
        }
    }
}
