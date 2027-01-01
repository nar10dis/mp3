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

/** Lit les fichiers audio situés directement dans le dossier choisi (pas dans ses sous-dossiers). */
class MusicFolder(private val context: Context) {

    private data class Entry(
        val id: String, val name: String, val size: Long, val modified: Long, val isFolder: Boolean,
    )
    private data class Tags(val title: String?, val artist: String?)

    // Ouvrir chaque fichier est lent : on garde ses infos tant que le fichier n'a pas changé.
    private val cacheFile = File(context.filesDir, "tags-cache.json")
    private val readers = Dispatchers.IO.limitedParallelism(4)

    suspend fun load(tree: Uri, onProgress: (done: Int, total: Int) -> Unit): List<Track> =
        withContext(Dispatchers.IO) {
            val content = list(tree, DocumentsContract.getTreeDocumentId(tree))
            val entries = content.filter { !it.isFolder && isAudio(it.name) }
            val covers = content.coversFolder()
                ?.let { folder -> list(tree, folder.id).filter { !it.isFolder } }
                .orEmpty()
                .mapNotNull { file -> coverBaseName(file.name)?.let { it to file.id } }
                .toMap()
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
                    id = uri.toString(),
                    fileName = entry.name,
                    title = titleOrFileName(tags?.title, entry.name),
                    artist = tags?.artist?.trim()?.ifEmpty { null },
                    cover = covers[entry.name.substringBeforeLast('.')]
                        ?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) },
                    modified = entry.modified,
                )
            }.sortedWith { a, b -> collator.compare(a.label, b.label) }
        }

    private fun list(tree: Uri, folderId: String): List<Entry> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folderId)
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
                    val isFolder = it.getString(4) == Document.MIME_TYPE_DIR
                    add(Entry(it.getString(0), name, it.getLong(2), it.getLong(3), isFolder))
                }
            }
        }
    }

    private fun List<Entry>.coversFolder() =
        find { it.isFolder && it.name.equals(COVERS_FOLDER, ignoreCase = true) }

    /** Enregistre la pochette dans covers/, sous le nom exact du morceau, à la place de l'ancienne. */
    suspend fun writeCover(tree: Uri, track: Track, jpeg: ByteArray) = withContext(Dispatchers.IO) {
        val root = DocumentsContract.getTreeDocumentId(tree)
        val folderId = list(tree, root).coversFolder()?.id
            ?: DocumentsContract.getDocumentId(create(tree, root, Document.MIME_TYPE_DIR, COVERS_FOLDER))
        val name = track.fileName.substringBeforeLast('.')
        val old = list(tree, folderId).filter { !it.isFolder && coverBaseName(it.name) == name }
            .map { DocumentsContract.buildDocumentUriUsingTree(tree, it.id) }
        write(old.firstOrNull() ?: create(tree, folderId, "image/jpeg", "$name.jpg"), jpeg)
        // nom.jpg et nom.jpeg peuvent coexister : il ne doit rester que la nouvelle.
        old.drop(1).forEach { DocumentsContract.deleteDocument(context.contentResolver, it) }
    }

    /** Efface le morceau, puis [cover] s'il y en a une. */
    suspend fun delete(track: Track, cover: Uri?) = withContext(Dispatchers.IO) {
        if (!DocumentsContract.deleteDocument(context.contentResolver, track.uri)) {
            throw IOException("Suppression refusée : ${track.fileName}")
        }
        if (cover != null) {
            try {
                DocumentsContract.deleteDocument(context.contentResolver, cover)
            } catch (e: Exception) {
                Log.w("MusicFolder", "Pochette non supprimée : $cover", e) // le morceau, lui, l'est bien
            }
        }
    }

    suspend fun readData(tree: Uri): String? = withContext(Dispatchers.IO) {
        findData(tree)?.let { uri -> context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }
    }

    suspend fun writeData(tree: Uri, text: String) = withContext(Dispatchers.IO) {
        val uri = findData(tree)
            ?: create(tree, DocumentsContract.getTreeDocumentId(tree), "application/json", DATA_FILE)
        write(uri, text.encodeToByteArray())
    }

    private fun findData(tree: Uri): Uri? = list(tree, DocumentsContract.getTreeDocumentId(tree))
        .find { it.name == DATA_FILE }
        ?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it.id) }

    private fun create(tree: Uri, parentId: String, mimeType: String, name: String): Uri =
        DocumentsContract.createDocument(
            context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, parentId), mimeType, name,
        ) ?: throw IOException("Création impossible : $name")

    private fun write(uri: Uri, bytes: ByteArray) {
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Écriture impossible : $uri")
        output.use { it.write(bytes) }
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

    private companion object {
        const val COVERS_FOLDER = "covers"
        const val DATA_FILE = "mp3-tags.json"
    }
}
