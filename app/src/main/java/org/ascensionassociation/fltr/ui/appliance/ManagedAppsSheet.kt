package org.ascensionassociation.fltr.ui.appliance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.data.ProtocolList

/**
 * Choose what FLTR manages, by category, with each category opening up to
 * its apps. Nothing changes on the appliance until Save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagedAppsSheet(
    protocols: ProtocolList?,
    unsupported: Boolean,
    onSave: (List<String>?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Screen time categories", style = MaterialTheme.typography.titleLarge)
            Text(
                "Everything online counts toward each person's daily time, websites too, except the ones unticked here. " +
                    "FLTR starts with only Calls unticked. Untick any others you don't want counted, or open one to choose " +
                    "its apps one by one. Once someone's time runs out, they have no internet, not even for unticked ones.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            when {
                unsupported -> Text(
                    "Your FLTR appliance is too old to change this from the app. Update FLTR, or set -protocols in FLTR_ARGS on the appliance.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                protocols == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                else -> Chooser(protocols, onSave)
            }
        }
    }
}

@Composable
private fun Chooser(protocols: ProtocolList, onSave: (List<String>?) -> Unit) {
    val categories = remember(protocols) { familyCategories(protocols.categories) }
    val initial = remember(protocols) { ManagedSelection.from(protocols.protocols, categories) }
    var selection by remember(protocols) { mutableStateOf(initial) }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val list = selection.toList(categories)
    val changed = list != initial.toList(categories)

    Column {
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(categories, key = { it.name }) { c ->
                val n = selection.count(c)
                val open = expanded[c.name] == true
                Row(
                    Modifier.fillMaxWidth().clickable { expanded[c.name] = !open }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TriStateCheckbox(
                        state = when (n) {
                            0 -> ToggleableState.Off
                            c.protocols.size -> ToggleableState.On
                            else -> ToggleableState.Indeterminate
                        },
                        onClick = { selection = selection.toggleAll(c, n < c.protocols.size) },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(c.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            listOfNotNull(
                                when (n) {
                                    0 -> examples(c.protocols)
                                    c.protocols.size -> "All ${c.protocols.size}"
                                    else -> "$n of ${c.protocols.size}"
                                },
                                c.note,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { expanded[c.name] = !open }) {
                        Icon(
                            if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (open) "Hide ${c.label} apps" else "Show ${c.label} apps",
                        )
                    }
                }
                if (open) {
                    Column(Modifier.padding(start = 36.dp)) {
                        c.protocols.forEach { p ->
                            Row(
                                Modifier.fillMaxWidth().clickable { selection = selection.toggle(p, !selection.has(p)) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = selection.has(p), onCheckedChange = { selection = selection.toggle(p, it) })
                                Text(p, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            if (selection.kept.isNotEmpty()) {
                item {
                    Text(
                        "Also managed, set on the appliance: " + selection.kept.joinToString(", ") { entryLabel(it) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (selection.isEmpty) {
            Text(
                "Choose at least one. To stop limiting someone's time, turn off their daily time instead.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (protocols.custom) {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { onSave(null) }) { Text("Use FLTR's default") }
            }
            Spacer(Modifier.weight(1f))
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = { onSave(list) },
                enabled = changed && !selection.isEmpty,
            ) { Text("Save") }
        }
    }
}

/** "Facebook, Instagram, TikTok and 16 more". */
private fun examples(protocols: List<String>): String {
    val shown = protocols.take(3)
    val more = protocols.size - shown.size
    return shown.joinToString(", ") + if (more > 0) " and $more more" else ""
}
