package org.ascensionassociation.fltr.ui.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity

/**
 * Locks the app behind the phone's own unlock: fingerprint (or face) first,
 * with the phone's PIN, pattern or password as the fallback. Off by default;
 * the parent turns it on from the Settings tab.
 */
class AppLock private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE)

    /** Whether the app asks to unlock when opened. */
    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, false))
        private set

    fun turn(on: Boolean) {
        enabled = on
        prefs.edit { putBoolean(KEY_ENABLED, on) }
    }

    /** False when the phone has no screen lock, so there's nothing to unlock with. */
    fun available(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    /**
     * Asks the parent to unlock. [onResult] gets null on success, or why it
     * didn't work; cancelling isn't an error worth showing, so it gets "".
     */
    fun authenticate(activity: FragmentActivity, title: String, onResult: (String?) -> Unit) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(null)

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    onResult(if (cancelled) "" else errString.toString())
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle("Use your fingerprint, or your phone's PIN")
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build()
        )
    }

    companion object {
        /** Fingerprint or face, else the screen lock. (STRONG with DEVICE_CREDENTIAL isn't supported on Android 9 and 10.) */
        const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

        /** How long the app may be in the background before it locks again. */
        const val GRACE_MILLIS = 30_000L

        private const val KEY_ENABLED = "enabled"

        @Volatile private var instance: AppLock? = null

        fun get(context: Context): AppLock =
            instance ?: synchronized(this) { instance ?: AppLock(context.applicationContext).also { instance = it } }
    }
}
