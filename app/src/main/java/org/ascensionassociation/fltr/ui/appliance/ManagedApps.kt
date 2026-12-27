package org.ascensionassociation.fltr.ui.appliance

import org.ascensionassociation.fltr.data.ProtocolCategory

/**
 * The nDPI categories a parent can leave out of screen time, in the order
 * shown. The rest (Web, Network, System, Cloud and so on) hold what most of
 * the internet runs on and always count, so the app doesn't offer them. The
 * appliance has the same list (optionalCategories in its internal/api).
 */
private val FAMILY_CATEGORIES = linkedMapOf(
    "Media" to "Video sites",
    "SocialNetwork" to "Social media",
    "Streaming" to "Streaming services",
    "Video" to "Video",
    "Game" to "Games",
    "Chat" to "Messaging",
    "VoIP" to "Calls",
    "Music" to "Music",
    "Shopping" to "Shopping",
    "ArtifIntelligence" to "AI chatbots",
    "Children" to "Kids' apps",
    "Download" to "Downloads and file sharing",
    "VPN" to "VPNs",
    "Crypto_Currency" to "Crypto",
)

/** Notes for categories whose contents might surprise a parent. */
private val NOTES = mapOf(
    "Video" to "Includes video calls such as Zoom.",
    "Chat" to "Untick so messaging doesn't use up their time.",
    "VoIP" to "Left out at first, so calling you doesn't use up their time.",
    "VPN" to "VPNs can be used to get around FLTR.",
    "Children" to "YouTube Kids is here.",
    "Media" to "YouTube is here.",
)

private const val CATEGORY_PREFIX = "category:"

/** A category as the app shows it. */
data class ManagedCategory(
    val name: String,
    val label: String,
    val note: String?,
    val protocols: List<String>,
)

/** The categories a parent can choose from, among those the appliance knows. */
fun familyCategories(all: List<ProtocolCategory>): List<ManagedCategory> {
    val byName = all.associateBy { it.name.lowercase() }
    return FAMILY_CATEGORIES.mapNotNull { (name, label) ->
        byName[name.lowercase()]?.takeIf { it.protocols.isNotEmpty() }?.let {
            ManagedCategory(it.name, label, NOTES[name], it.protocols)
        }
    }
}

/** A friendly name for an nDPI category: "Games" for "Game", "Websites" for "Web". */
fun categoryLabel(category: String): String = when (category) {
    "Web" -> "Websites"
    else -> FAMILY_CATEGORIES.entries.firstOrNull { it.key.equals(category, ignoreCase = true) }?.value ?: category.replace('_', ' ')
}

/** A friendly name for a list entry: "Social media" for "category:SocialNetwork". */
fun entryLabel(entry: String): String {
    val cat = entry.removePrefixIgnoringCase(CATEGORY_PREFIX) ?: return entry
    return FAMILY_CATEGORIES.entries.firstOrNull { it.key.equals(cat, ignoreCase = true) }?.value ?: cat
}

/**
 * What the parent is choosing: the protocols picked in the family categories,
 * plus [kept], entries outside them (from -protocols or rules) that the app
 * leaves as they are.
 */
data class ManagedSelection(
    val chosen: Set<String>,
    val kept: List<String>,
    /** Protocols the appliance's list names one by one, kept that way when still chosen. */
    val named: Set<String> = emptySet(),
) {

    fun has(protocol: String) = protocol.lowercase() in chosen

    fun toggle(protocol: String, on: Boolean) =
        copy(chosen = if (on) chosen + protocol.lowercase() else chosen - protocol.lowercase())

    fun toggleAll(category: ManagedCategory, on: Boolean) = copy(
        chosen = if (on) chosen + category.protocols.map { it.lowercase() }
        else chosen - category.protocols.map { it.lowercase() }.toSet(),
    )

    fun count(category: ManagedCategory) = category.protocols.count { has(it) }

    /**
     * The list to send: a whole category as "category:NAME", which also covers
     * protocols nDPI adds to it later, otherwise each protocol by name. A
     * category the appliance listed by its protocols' names stays that way, so
     * saving doesn't rewrite what didn't change.
     */
    fun toList(categories: List<ManagedCategory>): List<String> =
        kept + categories.flatMap { c ->
            val on = c.protocols.filter { has(it) }
            val allNamed = c.protocols.all { it.lowercase() in named }
            if (on.size == c.protocols.size && !allNamed) listOf(CATEGORY_PREFIX + c.name) else on
        }

    val isEmpty get() = chosen.isEmpty() && kept.isEmpty()

    companion object {
        /** Reads the appliance's list against the family [categories]. */
        fun from(list: List<String>, categories: List<ManagedCategory>): ManagedSelection {
            val chosen = mutableSetOf<String>()
            val kept = mutableListOf<String>()
            val named = mutableSetOf<String>()
            val known = categories.flatMap { it.protocols }.associateBy { it.lowercase() }
            for (entry in list) {
                val cat = entry.removePrefixIgnoringCase(CATEGORY_PREFIX)
                if (cat != null) {
                    val c = categories.firstOrNull { it.name.equals(cat, ignoreCase = true) }
                    if (c != null) chosen += c.protocols.map { it.lowercase() } else kept += entry
                } else if (entry.lowercase() in known) {
                    chosen += entry.lowercase()
                    named += entry.lowercase()
                } else {
                    kept += entry
                }
            }
            return ManagedSelection(chosen, kept, named)
        }
    }
}

/** How much of a family category a list counts toward screen time. */
data class CategoryCoverage(val category: ManagedCategory, val counted: Int) {
    val all: Boolean get() = counted == category.protocols.size
    val none: Boolean get() = counted == 0
}

/**
 * Each family category's coverage by [list] (the protocols in effect), in
 * the order shown. FLTR counts everything at first but calls,
 * so the app shows the exceptions: what isn't counted, or only partly.
 */
fun coverage(list: List<String>, categories: List<ManagedCategory>): List<CategoryCoverage> {
    val selection = ManagedSelection.from(list, categories)
    return categories.map { CategoryCoverage(it, selection.count(it)) }
}

private fun String.removePrefixIgnoringCase(prefix: String): String? =
    if (startsWith(prefix, ignoreCase = true)) substring(prefix.length) else null

/** Turns "category:SocialNetwork" in FLTR's words into "Social media". */
fun friendlyCategories(text: String): String =
    Regex("category:([A-Za-z0-9_-]+)").replace(text) { entryLabel(it.value) }
