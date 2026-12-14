package org.ascensionassociation.fltr.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Small choices about the app's screens, kept across launches. */
class UiPrefs private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /**
     * The parent tapped "Got it" on the Devices tab's guide to finding each
     * child's devices: it stays folded away behind an info button by the title.
     */
    var devicesGuideHidden by mutableStateOf(prefs.getBoolean(KEY_DEVICES_GUIDE_HIDDEN, false))
        private set

    fun hideDevicesGuide() {
        devicesGuideHidden = true
        prefs.edit { putBoolean(KEY_DEVICES_GUIDE_HIDDEN, true) }
    }

    companion object {
        private const val KEY_DEVICES_GUIDE_HIDDEN = "devices_guide_hidden"

        @Volatile private var instance: UiPrefs? = null

        fun get(context: Context): UiPrefs =
            instance ?: synchronized(this) { instance ?: UiPrefs(context.applicationContext).also { instance = it } }
    }
}
