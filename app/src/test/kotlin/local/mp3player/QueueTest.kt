package local.mp3player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class QueueTest {
    private val list = (0..19).toList()

    @Test fun `l'aleatoire joue tous les autres titres apres celui en cours`() {
        for (current in listOf(0, 7, 19)) {
            val around = shuffleAround(list, current, Random(1))
            assertEquals(emptyList<Int>(), around.before)
            assertEquals(list - current, around.after.sorted())
            assertNotEquals(list - current, around.after)
        }
    }

    @Test fun `couper l'aleatoire remet l'ordre de la liste`() {
        val mixed = listOf(7) + shuffleAround(list, 7, Random(1)).after
        assertEquals(Around((0..6).toList(), (8..19).toList()), restoreAround(mixed, 0) { it })
    }

    @Test fun `lire ensuite garde l'ordre des glissements`() {
        val ids = listOf("a", "b", "c", "d", "e")
        assertEquals(2, nextPosition(ids, 1, emptySet(), "e"))
        assertEquals(3, nextPosition(listOf("a", "b", "e", "c", "d"), 1, setOf("e"), "d"))
        // Glisser deux fois le même titre ne le déplace pas.
        assertEquals(2, nextPosition(listOf("a", "b", "e", "c", "d"), 1, setOf("e"), "e"))
        assertEquals(5, nextPosition(ids, 4, emptySet(), "a"))
    }
}
