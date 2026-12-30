package com.example.security

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

val LocalAppLockEnabled = staticCompositionLocalOf { false }

@Composable
fun SyncDialogSecureFlag() {
    val secure = LocalAppLockEnabled.current
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    LaunchedEffect(dialogWindow, secure) {
        if (secure) {
            dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

/**
 * Process-scoped lock state so configuration changes (rotation, theme/language switch)
 * preserve an active unlocked session while cold launches and >= 1 minute in the background
 * require re-authentication.
 */
object AppLockSession {
    const val BACKGROUND_TIMEOUT_MS: Long = 60_000L

    @Volatile
    var isUnlockedInProcess: Boolean = false
        private set

    @Volatile
    private var backgroundedAtElapsedMs: Long? = null

    fun markUnlocked() {
        isUnlockedInProcess = true
        backgroundedAtElapsedMs = null
    }

    fun markLocked() {
        isUnlockedInProcess = false
    }

    fun markBackgrounded(nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
        backgroundedAtElapsedMs = nowElapsedMs
    }

    fun clearBackgroundTimestamp() {
        backgroundedAtElapsedMs = null
    }

    fun shouldLockOnForeground(
        appLockEnabled: Boolean,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Boolean {
        if (!appLockEnabled) return false
        if (!isUnlockedInProcess) return true
        val bgTime = backgroundedAtElapsedMs ?: return false
        return (nowElapsedMs - bgTime) >= BACKGROUND_TIMEOUT_MS
    }
}

object AppLockManager {

    /**
     * Checks whether the device supports biometric authentication or a secure device screen lock
     * (PIN, pattern, or password) across API 24+.
     */
    fun canAuthenticate(context: Context): Boolean {
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isDeviceSecure = keyguardManager?.isDeviceSecure == true
        val biometricManager = BiometricManager.from(context)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            biometricManager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS ||
                isDeviceSecure
        } else {
            val hasBiometric = biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            ) == BiometricManager.BIOMETRIC_SUCCESS
            hasBiometric || isDeviceSecure
        }
    }

    /**
     * Launches AndroidX BiometricPrompt with device PIN/pattern/password fallback
     * across API 24–37+.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (String?) -> Unit
    ) {
        if (!canAuthenticate(activity)) {
            onFailure(null)
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onFailure(errString.toString())
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                // System prompt remains open for retry or PIN fallback
            }
        }

        try {
            val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                promptInfoBuilder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                promptInfoBuilder.setDeviceCredentialAllowed(true)
            }

            val biometricPrompt = BiometricPrompt(activity, executor, callback)
            biometricPrompt.authenticate(promptInfoBuilder.build())
        } catch (e: Exception) {
            onFailure(e.message)
        }
    }
}
