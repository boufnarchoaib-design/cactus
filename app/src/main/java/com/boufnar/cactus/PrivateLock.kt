package com.boufnar.cactus

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi

/** Asks for the fingerprint, face or screen lock of the phone. Cactus never sees any of them. */
object PrivateLock {
    /** Android 9 can only ask for a fingerprint, which would lock out people without one. */
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun hasScreenLock(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    @RequiresApi(Build.VERSION_CODES.Q)
    fun ask(activity: Activity, onUnlocked: () -> Unit) {
        val prompt = BiometricPrompt.Builder(activity).setTitle(activity.getString(R.string.unlock_private)).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            } else {
                @Suppress("DEPRECATION")
                setDeviceCredentialAllowed(true)
            }
        }.build()
        prompt.authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlocked()
        })
    }
}
