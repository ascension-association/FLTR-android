package org.ascensionassociation.fltr.ui.lock

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Locks the app behind the phone's own unlock, always: fingerprint (or
 * face) first, with the phone's PIN, pattern or password as the fallback.
 * A phone without a screen lock can't open FLTR until it gets one.
 */
class AppLock private constructor() {

    /**
     * Whether the app is unlocked. Only in memory: once Android has ended
     * the app, whoever opens it again unlocks it again.
     */
    private var unlocked = false

    /** When the app went to the background, or 0 while it's in front. */
    private var leftAt = 0L

    fun unlocked() {
        unlocked = true
        leftAt = 0
    }

    fun lock() {
        unlocked = false
    }

    fun left(now: Long = SystemClock.elapsedRealtime()) {
        leftAt = now
    }

    /** The app is in front again: whether it's still unlocked, or was away for [GRACE_MILLIS]. */
    fun stillUnlocked(now: Long = SystemClock.elapsedRealtime()): Boolean {
        if (leftAt > 0 && now - leftAt >= GRACE_MILLIS) unlocked = false
        leftAt = 0
        return unlocked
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

    /**
     * Runs [action] once the parent has unlocked again, for changes that
     * weaken protection: the phone may not be in its parent's hands.
     */
    fun confirm(context: Context, title: String, action: () -> Unit) {
        // In a dialog or sheet, the context wraps the activity's.
        var c: Context? = context
        while (c != null && c !is FragmentActivity) c = (c as? ContextWrapper)?.baseContext
        // Without an activity there's no asking, so the change isn't made.
        val activity = c as? FragmentActivity ?: return
        authenticate(activity, title) { error -> if (error == null) action() }
    }

    companion object {
        /** Fingerprint or face, else the screen lock. (STRONG with DEVICE_CREDENTIAL isn't supported on Android 9 and 10.) */
        const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

        /** How long the app may be in the background before it locks again. */
        const val GRACE_MILLIS = 30_000L

        private val instance = AppLock()

        internal fun forTest() = AppLock()

        fun get(@Suppress("UNUSED_PARAMETER") context: Context): AppLock = instance
    }
}
