package local.mp3player

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.Collator
import java.util.concurrent.atomic.AtomicInteger

/** Lit les mp3 situés directement dans le dossier choisi (pas dans ses sous-dossiers). */
class MusicFolder(private val context: Context) {

    private data class Entry(val id: String, val name: String, val size: Long, val modified: Long)
    private data class Tags(val title: String?, val artist: String?)

    // Ouvrir chaque mp3 est lent : on garde ses infos tant que le fichier n'a pas changé.
    private val cacheFile = File(context.filesDir, "tags-cache.json")
    private val readers = Dispatchers.IO.limitedParallelism(4)

    suspend fun load(tree: Uri, onProgress: (done: Int, total: Int) -> Unit): List<Track> =
        withContext(Dispatchers.IO) {
            val entries = list(tree)
            val cache = readCache()
            val done = AtomicInteger()

            val results = coroutineScope {
                entries.map { entry ->
                    async(readers) {
                        ensureActive()
                        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, entry.id)
                        val tags = cache.tagsFor(entry) ?: readTags(uri)
                        onProgress(done.incrementAndGet(), entries.size)
                        Triple(entry, uri, tags)
                    }
                }.awaitAll()
            }

            writeCache(results.mapNotNull { (entry, _, tags) -> tags?.let { entry to it } })

            val collator = Collator.getInstance()
            results.map { (entry, uri, tags) ->
                Track(
                    uri = uri,
                    fileName = entry.name,
                    title = titleOrFileName(tags?.title, entry.name),
                    artist = tags?.artist?.trim()?.ifEmpty { null },
                )
            }.sortedWith { a, b -> collator.compare(a.label, b.label) }
        }

    private fun list(tree: Uri): List<Entry> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree),
        )
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_MIME_TYPE,
        )
        val cursor = context.contentResolver.query(children, columns, null, null, null)
            ?: throw IOException("Dossier illisible")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val name = it.getString(1) ?: continue
                    if (it.getString(4) == Document.MIME_TYPE_DIR || !isMp3(name)) continue
                    add(Entry(it.getString(0), name, it.getLong(2), it.getLong(3)))
                }
            }
        }
    }

    /** Renvoie null si le fichier est illisible ; il reste listé sous son nom de fichier. */
    private fun readTags(uri: Uri): Tags? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            Tags(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            )
        } catch (e: RuntimeException) {
            Log.w("MusicFolder", "Infos illisibles : $uri", e)
            null
        } finally {
            retriever.release()
        }
    }

    private fun JSONObject.tagsFor(entry: Entry): Tags? {
        val saved = optJSONObject(entry.id) ?: return null
        if (saved.optLong("size") != entry.size || saved.optLong("modified") != entry.modified) return null
        return Tags(saved.stringOrNull("title"), saved.stringOrNull("artist"))
    }

    private fun JSONObject.stringOrNull(key: String) = if (has(key)) getString(key) else null

    private fun readCache(): JSONObject = try {
        if (cacheFile.exists()) JSONObject(cacheFile.readText()) else JSONObject()
    } catch (e: JSONException) {
        Log.w("MusicFolder", "Cache abîmé, il sera reconstruit", e)
        JSONObject()
    }

    private fun writeCache(items: List<Pair<Entry, Tags>>) {
        val json = JSONObject()
        items.forEach { (entry, tags) ->
            json.put(
                entry.id,
                JSONObject()
                    .put("size", entry.size)
                    .put("modified", entry.modified)
                    .put("title", tags.title) // put() ignore les valeurs null
                    .put("artist", tags.artist),
            )
        }
        cacheFile.writeText(json.toString())
    }
}
