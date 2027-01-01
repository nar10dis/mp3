package local.mp3player

import kotlin.random.Random

data class QueueItem(val id: String, val title: String, val artist: String?)

/** Ce qui entoure le titre en cours dans la file. */
data class Around<T>(val before: List<T>, val after: List<T>)

/** Le titre en cours passe en tête et tous les autres, mélangés, viennent après lui. */
fun <T> shuffleAround(items: List<T>, current: Int, random: Random = Random): Around<T> =
    Around(emptyList(), items.filterIndexed { i, _ -> i != current }.shuffled(random))

/** Remet la file dans l'ordre de la liste, autour du titre en cours. */
fun <T> restoreAround(items: List<T>, current: Int, order: (T) -> Int): Around<T> {
    val (before, after) = items.filterIndexed { i, _ -> i != current }.sortedBy(order)
        .partition { order(it) < order(items[current]) }
    return Around(before, after)
}
