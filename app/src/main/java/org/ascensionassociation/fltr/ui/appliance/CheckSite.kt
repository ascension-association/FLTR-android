package org.ascensionassociation.fltr.ui.appliance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.data.SiteCheck
import org.ascensionassociation.fltr.ui.components.StickerCard

/** The answer to a site check in a few words, and the reasons, one per line. */
data class SiteVerdict(val title: String, val details: List<String>)

/** Says what [c] found, for a parent. */
fun siteVerdict(c: SiteCheck): SiteVerdict {
    val onList = listOfNotNull(c.category?.takeIf { it.isNotBlank() }, c.list?.takeIf { it.isNotBlank() }?.let { "on $it" })
        .joinToString(", ").replaceFirstChar { it.uppercase() }.takeIf { it.isNotEmpty() }
    val title = when {
        c.blocked -> "${c.host} is blocked"
        c.noAddress -> "${c.host} may not open"
        c.allowed -> "${c.host} is allowed by you"
        c.unknown -> "${c.host} isn't on FLTR's lists"
        else -> "${c.host} isn't blocked"
    }
    val details = buildList {
        if (c.blocked || c.allowed) onList?.let { add("$it.") }
        when {
            c.addressBlocked -> add("Its servers are at internet addresses FLTR blocks, such as those of a blocked country, so allowing the site won't open it.")
            c.blocked && c.locked -> add("FLTR always blocks this kind of site, so it can't be allowed.")
            c.noAddress -> add(
                (if (c.allowed) "You allowed it" else "It isn't on FLTR's lists") + ", but the family-safe DNS service FLTR " +
                    "uses gives no address for it. Check the spelling. If the site is real, that service may be blocking it."
            )
            c.unknown -> add("FLTR couldn't look up its address just now. Try again in a moment.")
        }
        if (!c.blocked) {
            if (c.safeSearch) add("Safe search or restricted mode is always on there.")
            val app = c.app?.takeIf { it.isNotBlank() }
            add(
                when {
                    !c.screenTime -> "Doesn't count toward screen time, because ${app ?: "it"} is unticked in Screen time categories."
                    app != null -> "Counts toward screen time, as $app."
                    else -> "Counts toward screen time."
                }
            )
        }
        if (c.loading && !c.blocked) add("FLTR started a moment ago and is still loading its lists. Check again in a few minutes.")
    }
    return SiteVerdict(title, details)
}

/** Look up whether a site is blocked, and why, before anyone runs into it; one that can be allowed has a button for it. */
@Composable
internal fun CheckSiteCard(
    onCheck: (domain: String, onResult: (SiteCheck?) -> Unit) -> Unit,
    onAllow: (domain: String, onDone: () -> Unit) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SiteCheck?>(null) }
    val check: (String) -> Unit = { site ->
        if (!checking && site.contains('.')) {
            checking = true
            onCheck(site) {
                result = it
                checking = false
            }
        }
    }
    StickerCard(Modifier.fillMaxWidth()) {
        Text("Check a site", style = MaterialTheme.typography.titleMedium)
        Text(
            "See whether FLTR blocks a site at home, and why.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it.trim().take(500) // a whole address can be pasted
                    result = null
                },
                placeholder = { Text("e.g. example.com") },
                singleLine = true,
                enabled = !checking,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { check(text) }),
                modifier = Modifier.weight(1f),
            )
            Button(shape = MaterialTheme.shapes.small, onClick = { check(text) }, enabled = !checking && text.contains('.')) {
                if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Check")
            }
        }
        result?.let { c ->
            val verdict = siteVerdict(c)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Icon(
                    when {
                        c.blocked -> Icons.Rounded.Block
                        c.noAddress || c.unknown -> Icons.Rounded.Info
                        else -> Icons.Rounded.Check
                    },
                    contentDescription = null,
                    tint = if (c.blocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(verdict.title, style = MaterialTheme.typography.bodyLarge)
                    verdict.details.forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (c.canAllow) {
                        OutlinedButton(
                            shape = MaterialTheme.shapes.small,
                            enabled = !checking,
                            onClick = { onAllow(c.domain) { check(c.domain) } },
                        ) { Text("Allow on every device") }
                    }
                }
            }
        }
    }
}
