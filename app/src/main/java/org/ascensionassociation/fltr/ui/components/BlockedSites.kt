package org.ascensionassociation.fltr.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.data.formatCount
import androidx.compose.foundation.layout.Column

/**
 * How many sites the phone's own block lists hold by category, under Basic
 * protection. The appliance's are behind the Protected badge ([BlockedSitesTable]).
 */
@Composable
fun BlockedSitesCard(domains: Map<String, Int>, total: Int) {
    StickerCard(Modifier.fillMaxWidth()) {
        CardTitle(Icons.Rounded.Block, "Blocked sites", "FLTR is protecting you from all of these")
        Spacer(Modifier.height(8.dp))
        BlockedSitesTable(domains, total)
    }
}

/** Sites blocked by category, most first, and in total. */
@Composable
fun BlockedSitesTable(domains: Map<String, Int>, total: Int) {
    Column {
        TableRow("Category", "Sites", header = true)
        domains.entries.sortedByDescending { it.value }.forEach { (cat, n) ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TableRow(cat, formatCount(n))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        TableRow("Total", formatCount(total), header = true)
    }
}

/** One row of a two-column table: a name on the left, a number right-aligned. */
@Composable
private fun TableRow(label: String, value: String, header: Boolean = false) {
    val style = if (header) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = style, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = style, textAlign = TextAlign.End)
    }
}

@Composable
fun CardTitle(icon: ImageVector, title: String, subtitle: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.size(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
    subtitle?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
