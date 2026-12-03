package org.ascensionassociation.fltr.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * Light or dark. Follows the phone's setting ("System") unless the parent
 * picks one on the Settings tab; a phone that doesn't say gets dark.
 */
class ThemePrefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("theme", Context.MODE_PRIVATE)

    /** The parent's choice, or null to follow the phone. */
    var dark by mutableStateOf(if (prefs.contains(KEY_DARK)) prefs.getBoolean(KEY_DARK, true) else null)
        private set

    /** Dark or light, or with null, follow the phone again. */
    fun choose(context: Context, dark: Boolean?) {
        this.dark = dark
        prefs.edit { if (dark == null) remove(KEY_DARK) else putBoolean(KEY_DARK, dark) }
        // So the splash screen and window match next time too (Android 12+).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
                when (dark) {
                    null -> UiModeManager.MODE_NIGHT_AUTO
                    true -> UiModeManager.MODE_NIGHT_YES
                    false -> UiModeManager.MODE_NIGHT_NO
                },
            )
        }
    }

    companion object {
        private const val KEY_DARK = "dark"

        @Volatile private var instance: ThemePrefs? = null

        fun get(context: Context): ThemePrefs =
            instance ?: synchronized(this) { instance ?: ThemePrefs(context.applicationContext).also { instance = it } }

        /** Whether the phone asks for dark: yes for dark, no for light, and dark when it doesn't say. */
        fun systemDark(uiMode: Int): Boolean = (uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_NO
    }
}
