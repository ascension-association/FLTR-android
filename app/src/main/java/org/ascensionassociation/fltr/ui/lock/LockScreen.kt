package org.ascensionassociation.fltr.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.ui.components.Astronaut

/** Shown instead of the app until the parent unlocks it. */
@Composable
fun LockScreen(error: String?, canUnlock: Boolean, onUnlock: () -> Unit, onSetUpLock: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Astronaut(Modifier.widthIn(max = 180.dp).fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Text("FLTR is locked", style = MaterialTheme.typography.headlineSmall)
            Text(
                if (canUnlock) "Unlock with your fingerprint, or your phone's PIN, pattern or password."
                else "FLTR needs your phone to have a screen lock (a fingerprint, PIN, pattern or password), " +
                    "so only you can change your family's settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (canUnlock && !error.isNullOrEmpty() && error != "no-lock") {
                Spacer(Modifier.height(8.dp))
                Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(24.dp))
            if (canUnlock) {
                Button(shape = MaterialTheme.shapes.small, onClick = onUnlock, modifier = Modifier.height(52.dp)) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Unlock")
                }
            } else {
                Button(shape = MaterialTheme.shapes.small, onClick = onSetUpLock, modifier = Modifier.height(52.dp)) {
                    Text("Set up a screen lock")
                }
            }
        }
    }
}
