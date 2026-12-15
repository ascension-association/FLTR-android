package org.ascensionassociation.fltr.ui.family

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import org.ascensionassociation.fltr.data.HomePause
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.util.formatClock

/** How long a pause of the whole home can last, in seconds; 0 is until resumed. */
private val pauseChoices = listOf(
    "30 minutes" to 30 * 60L,
    "1 hour" to 60 * 60L,
    "2 hours" to 2 * 60 * 60L,
    "Until I resume it" to 0L,
)

/**
 * The home screen's pause button for the whole home's internet, for dinner
 * or family time; once paused, until when, and a button to resume.
 */
@Composable
internal fun HomePauseCard(pause: HomePause, onPause: (Long) -> Unit, onResume: () -> Unit, now: Instant = Instant.now()) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (choosing) {
        PauseHomeDialog(onPause = { choosing = false; onPause(it) }, onDismiss = { choosing = false })
    }
    val paused = pause.pausedAt(now)
    val colors = MaterialTheme.colorScheme
    StickerCard(Modifier.fillMaxWidth(), color = if (paused) colors.tertiaryContainer else colors.surfaceContainerLowest) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.PauseCircle,
                contentDescription = null,
                tint = if (paused) colors.onTertiaryContainer else colors.tertiary,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (paused) "Internet paused" else "Pause the internet",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (paused) colors.onTertiaryContainer else colors.onSurface,
                )
                Text(
                    homePauseLine(pause, now),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (paused) colors.onTertiaryContainer else colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(10.dp))
            if (paused) {
                Button(shape = MaterialTheme.shapes.small, onClick = onResume) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Resume")
                }
            } else {
                FilledTonalButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = { choosing = true },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.tertiaryContainer,
                        contentColor = colors.onTertiaryContainer,
                    ),
                ) { Text("Pause") }
            }
        }
    }
}

/** The card's second line: until when it's paused, or what pausing does. */
internal fun homePauseLine(pause: HomePause, now: Instant): String = when {
    !pause.pausedAt(now) -> "Everyone's devices at home, for dinner or family time"
    pause.untilTime != null -> "For the whole home until ${formatClock(pause.untilTime!!)}"
    else -> "For the whole home until you resume it"
}

@Composable
private fun PauseHomeDialog(onPause: (Long) -> Unit, onDismiss: () -> Unit) {
    var picked by rememberSaveable { mutableIntStateOf(1) } // an hour: dinner
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pause the internet") },
        text = {
            Column {
                Text(
                    "Every device at home goes offline. Phones with the FLTR app, like this one, and smart home devices stay online.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                pauseChoices.forEachIndexed { i, (label, _) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { picked = i }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = picked == i, onClick = { picked = i })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { Button(shape = MaterialTheme.shapes.small, onClick = { onPause(pauseChoices[picked].second) }) { Text("Pause") } },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}
