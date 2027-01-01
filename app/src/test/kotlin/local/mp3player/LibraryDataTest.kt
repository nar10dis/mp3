package local.mp3player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryDataTest {
    private val calm = Tag(1, "Calme", TagColor.PURPLE)
    private val road = Tag(2, "Route", TagColor.ORANGE)
    private val data = LibraryData(listOf(calm, road)).toggleTag("a.m4a", 1).toggleTag("a.m4a", 2).toggleTag("b.mp3", 2)

    private fun track(file: String, title: String, artist: String? = null, modified: Long = 0) =
        Track(file, file, title, artist, cover = null, modified = modified)

    private val tracks = listOf(
        track("a.m4a", "Été", "Zoé", 30), track("b.mp3", "Minuit modem", "Les Satellites", 10), track("c.mp3", "Nuit", null, 20),
    )

    private fun visible(tag: Int? = null, query: String = "", sort: Sort = Sort.TITLE_ASC, data: LibraryData = this.data) =
        visibleTracks(tracks, data, tag, query, sort).map { it.fileName }

    @Test fun `le json restitue tout`() {
        val full = data.withSeen(mapOf("a.m4a" to 5L), now = 9)
        assertEquals(full, LibraryData.fromJson(full.toJson()))
    }

    @Test fun `supprimer un tag le retire des titres`() {
        val left = data.removeTag(2)
        assertEquals(listOf(calm), left.tagsOf("a.m4a"))
        assertFalse("b.mp3" in left.assigned)
    }

    @Test fun `modifier un tag garde sa place`() =
        assertEquals(listOf("Zen", "Route"), data.putTag(calm.copy(name = "Zen")).tags.map { it.name })

    @Test fun `refuse deux tags du meme nom`() {
        assertTrue(data.nameTaken(" calme ", except = null))
        assertFalse(data.nameTaken("Calme", except = 1))
    }

    @Test fun `la date d'ajout ne bouge plus`() {
        val first = LibraryData().withSeen(mapOf("a" to 5L), now = 100)
        val second = first.withSeen(mapOf("a" to 90L, "b" to 7L), now = 200)
        assertEquals(mapOf("a" to 5L, "b" to 200L), second.added)
    }

    @Test fun `un morceau supprime puis remis est nouveau`() {
        val seen = data.withSeen(mapOf("a.m4a" to 5L, "b.mp3" to 6L), now = 9).forget("a.m4a")
        assertEquals(emptyList<Tag>(), seen.tagsOf("a.m4a"))
        assertEquals(50L, seen.withSeen(mapOf("a.m4a" to 5L), now = 50).added["a.m4a"])
    }

    @Test fun `un second appui retire le tag`() {
        assertEquals(listOf(road), data.toggleTag("a.m4a", 1).tagsOf("a.m4a"))
        assertFalse("b.mp3" in data.toggleTag("b.mp3", 2).assigned)
    }

    @Test fun `filtre par tag`() = assertEquals(listOf("a.m4a"), visible(tag = 1))

    @Test fun `cherche sans accents ni majuscules, dans le titre et l'artiste`() {
        assertEquals(listOf("a.m4a"), visible(query = "zoe ETE"))
        assertEquals(listOf("b.mp3"), visible(query = "satel"))
        assertEquals(3, visible(query = " ").size)
        assertEquals(emptyList<String>(), visible(tag = 1, query = "minuit"))
    }

    @Test fun `trie`() {
        assertEquals(listOf("c.mp3", "b.mp3", "a.m4a"), visible(sort = Sort.TITLE_DESC))
        assertEquals(listOf("a.m4a", "c.mp3", "b.mp3"), visible(sort = Sort.ADDED_DESC))
        assertEquals(listOf("b.mp3", "c.mp3", "a.m4a"), visible(sort = Sort.ADDED_ASC))
        // La date retenue passe avant celle du fichier.
        assertEquals("b.mp3", visible(sort = Sort.ADDED_DESC, data = data.copy(added = mapOf("b.mp3" to 99L))).first())
    }
}
