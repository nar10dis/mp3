package local.mp3player

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

enum class TagColor { SILVER, GOLD, PINK, GREEN, PURPLE, ORANGE, RED }

data class Tag(val id: Int, val name: String, val color: TagColor)

enum class Sort { TITLE_ASC, TITLE_DESC, ADDED_DESC, ADDED_ASC }

/** Ce que les fichiers audio ne contiennent pas : tags et dates d'ajout, par nom de fichier. */
data class LibraryData(
    val tags: List<Tag> = emptyList(),
    val assigned: Map<String, Set<Int>> = emptyMap(),
    val added: Map<String, Long> = emptyMap(),
) {
    fun tagsOf(fileName: String): List<Tag> = assigned[fileName].orEmpty().let { ids -> tags.filter { it.id in ids } }

    /** Associe le tag au morceau, ou le retire s'il y est déjà. */
    fun toggleTag(fileName: String, id: Int): LibraryData {
        val ids = assigned[fileName].orEmpty().let { if (id in it) it - id else it + id }
        return copy(assigned = if (ids.isEmpty()) assigned - fileName else assigned + (fileName to ids))
    }

    fun forget(fileName: String) = copy(assigned = assigned - fileName, added = added - fileName)

    /** Crée le tag, ou le remplace si son id existe déjà. */
    fun putTag(tag: Tag) =
        copy(tags = if (tags.any { it.id == tag.id }) tags.map { if (it.id == tag.id) tag else it } else tags + tag)

    fun removeTag(id: Int) = copy(
        tags = tags.filter { it.id != id },
        assigned = assigned.mapValues { it.value - id }.filterValues { it.isNotEmpty() },
    )

    fun nextTagId() = (tags.maxOfOrNull { it.id } ?: 0) + 1

    fun nameTaken(name: String, except: Int?) = tags.any { it.id != except && it.name.equals(name.trim(), ignoreCase = true) }

    /**
     * Retient quand chaque fichier est apparu, car modifier un titre change la date du fichier.
     * Au tout premier scan, on part de la date du fichier.
     */
    fun withSeen(files: Map<String, Long>, now: Long): LibraryData {
        val new = files - added.keys
        if (new.isEmpty()) return this
        return copy(added = added + if (added.isEmpty()) new else new.mapValues { now })
    }

    fun toJson(): String = JSONObject()
        .put("tags", JSONArray(tags.map { JSONObject().put("id", it.id).put("name", it.name).put("color", it.color.name) }))
        .put("assigned", JSONObject().also { json -> assigned.forEach { (file, ids) -> json.put(file, JSONArray(ids)) } })
        .put("added", JSONObject().also { json -> added.forEach { (file, date) -> json.put(file, date) } })
        .toString(2)

    companion object {
        fun fromJson(text: String): LibraryData {
            val json = JSONObject(text)
            val tags = json.getJSONArray("tags")
            val assigned = json.getJSONObject("assigned")
            val added = json.getJSONObject("added")
            return LibraryData(
                tags = List(tags.length()) { i ->
                    val tag = tags.getJSONObject(i)
                    val color = TagColor.entries.find { it.name == tag.getString("color") } ?: TagColor.SILVER
                    Tag(tag.getInt("id"), tag.getString("name"), color)
                },
                assigned = assigned.keys().asSequence().associateWith { file ->
                    val ids = assigned.getJSONArray(file)
                    List(ids.length()) { ids.getInt(it) }.toSet()
                },
                added = added.keys().asSequence().associateWith { added.getLong(it) },
            )
        }
    }
}

private val ACCENTS = Regex("\\p{Mn}+")

private fun String.simplified() = Normalizer.normalize(this, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()

/** Vrai si tous les mots cherchés sont présents, sans tenir compte des accents ni des majuscules. */
fun matches(query: String, text: String): Boolean {
    val simple = text.simplified()
    return query.simplified().split(' ').all { it in simple }
}

/** [tracks] arrive trié par titre, de A à Z. */
fun visibleTracks(tracks: List<Track>, data: LibraryData, tagId: Int?, query: String, sort: Sort): List<Track> {
    val found = tracks.filter { track ->
        (tagId == null || tagId in data.assigned[track.fileName].orEmpty()) && matches(query, track.label)
    }
    fun added(track: Track) = data.added[track.fileName] ?: track.modified
    return when (sort) {
        Sort.TITLE_ASC -> found
        Sort.TITLE_DESC -> found.reversed()
        Sort.ADDED_DESC -> found.sortedByDescending(::added)
        Sort.ADDED_ASC -> found.sortedBy(::added)
    }
}
