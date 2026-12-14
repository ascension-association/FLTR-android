package org.ascensionassociation.fltr.ui.appliance

import org.ascensionassociation.fltr.data.ProtocolCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagedAppsTest {

    private val all = listOf(
        ProtocolCategory("Media", listOf("Netflix", "YouTube", "YouTubeUpload")),
        ProtocolCategory("Children", listOf("YouTubeKids")),
        ProtocolCategory("SocialNetwork", listOf("Facebook", "Instagram")),
        ProtocolCategory("Network", listOf("DNS", "NTP")),
    )
    private val cats = familyCategories(all)

    @Test
    fun offersOnlyFamilyCategoriesInOrder() {
        assertEquals(listOf("Media", "SocialNetwork", "Children"), cats.map { it.name })
        assertEquals("Social media", cats[1].label)
    }

    @Test
    fun readsTheDefaultListAndWritesItBackTheSame() {
        val sel = ManagedSelection.from(listOf("YouTube", "YouTubeUpload", "YouTubeKids"), cats)
        assertTrue(sel.has("youtube"))
        assertFalse(sel.has("Netflix"))
        assertEquals(2, sel.count(cats[0]))
        // Listed by name, it stays by name, although that's all of Kids' apps.
        assertEquals(listOf("YouTube", "YouTubeUpload", "YouTubeKids"), sel.toList(cats))
        // A whole category chosen in the app is sent as category:NAME.
        assertEquals(listOf("category:Media", "YouTubeKids"), sel.toggleAll(cats[0], true).toList(cats))
    }

    @Test
    fun categoryEntriesExpandAndUnknownEntriesAreKept() {
        val sel = ManagedSelection.from(listOf("category:socialnetwork", "TikTok", "category:Network"), cats)
        assertTrue(sel.has("Facebook") && sel.has("Instagram"))
        assertEquals(listOf("TikTok", "category:Network"), sel.kept)
        assertEquals(listOf("TikTok", "category:Network", "category:SocialNetwork"), sel.toList(cats))
    }

    @Test
    fun togglingProtocolsAndCategories() {
        var sel = ManagedSelection.from(emptyList(), cats)
        assertTrue(sel.isEmpty)
        sel = sel.toggleAll(cats[0], true).toggle("YouTube", false)
        assertEquals(listOf("Netflix", "YouTubeUpload"), sel.toList(cats))
        sel = sel.toggleAll(cats[0], false)
        assertTrue(sel.isEmpty)
    }

    @Test
    fun labels() {
        assertEquals("Social media", entryLabel("category:SocialNetwork"))
        assertEquals("Network", entryLabel("category:Network"))
        assertEquals("YouTube", entryLabel("YouTube"))
        assertEquals("now manages Social media, TikTok", friendlyCategories("now manages category:SocialNetwork, TikTok"))
    }

    @Test
    fun coverageShowsWhatIsntCounted() {
        // FLTR's default: every family category, whole.
        val everything = coverage(listOf("category:Media", "category:SocialNetwork", "category:Children"), cats)
        assertTrue(everything.all { it.all })
        // Social media unticked, and only YouTube of video sites.
        val some = coverage(listOf("YouTube", "category:Children"), cats).associateBy { it.category.name }
        assertEquals(1, some.getValue("Media").counted)
        assertFalse(some.getValue("Media").all || some.getValue("Media").none)
        assertTrue(some.getValue("SocialNetwork").none)
        assertTrue(some.getValue("Children").all)
    }
}
