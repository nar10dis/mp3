package local.mp3player

import android.net.Uri
import androidx.core.net.toUri

data class Track(
    /** Adresse du fichier, qui sert aussi d'identifiant. */
    val id: String,
    val fileName: String,
    val title: String,
    val artist: String?,
    /** Le jpg du dossier covers, s'il existe. */
    val cover: Uri?,
    val modified: Long,
) {
    val uri: Uri get() = id.toUri()
    val label: String get() = trackLabel(title, artist)
}

private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav")

fun isAudio(fileName: String): Boolean = fileName.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS

/** Sans titre dans le fichier, on affiche le nom du fichier sans son extension. */
fun titleOrFileName(title: String?, fileName: String): String =
    title?.trim()?.ifEmpty { null } ?: fileName.substringBeforeLast('.')

fun trackLabel(title: String, artist: String?): String =
    if (artist.isNullOrBlank()) title else "$title - $artist"

/** "chanson.jpg" -> "chanson" ; null si ce n'est pas un jpg. */
fun coverBaseName(fileName: String): String? =
    if (fileName.endsWith(".jpg", true) || fileName.endsWith(".jpeg", true)) fileName.substringBeforeLast('.') else null

fun formatTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
