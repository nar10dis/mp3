package local.mp3player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Modifie un fichier de musique sans risquer de le perdre : on travaille sur une copie, et l'original
 * reste sauvegardé jusqu'à la fin. Si l'appli est coupée pendant l'écriture, [recover] le remet en place.
 */
class SafeEditor(private val context: Context) {
    private val folder = File(context.filesDir, "edit").apply { mkdirs() }
    private val backup = File(folder, "backup")

    /** N'existe que pendant le remplacement du fichier ; contient son adresse. */
    private val target = File(folder, "target.txt")

    suspend fun writeInfo(track: Track, title: String, artist: String) = withContext(Dispatchers.IO) {
        recover()
        val copy = File(context.cacheDir, "edit." + track.fileName.substringAfterLast('.').lowercase())
        try {
            val input = context.contentResolver.openInputStream(track.uri) ?: throw IOException("Fichier illisible")
            input.use { source -> backup.outputStream().use { source.copyTo(it) } }
            backup.copyTo(copy, overwrite = true)
            writeFileInfo(copy, title, artist)

            target.writeText(track.id)
            try {
                replace(track.uri, copy)
            } catch (e: Exception) {
                recover()
                throw e
            }
            target.delete()
            backup.delete()
        } finally {
            copy.delete()
        }
    }

    suspend fun recover() = withContext(Dispatchers.IO) {
        if (!target.exists()) return@withContext
        try {
            replace(target.readText().toUri(), backup)
        } catch (e: FileNotFoundException) {
            Log.w("SafeEditor", "Le fichier à restaurer n'existe plus", e)
        }
        target.delete()
        backup.delete()
    }

    private fun replace(uri: Uri, source: File) {
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Écriture impossible")
        output.use { out -> source.inputStream().use { it.copyTo(out) } }
        val written = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
        if (written != source.length()) throw IOException("Écriture incomplète")
    }
}
