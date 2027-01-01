package local.mp3player

import android.net.Uri

data class Track(
    val uri: Uri,
    val fileName: String,
    val title: String,
    val artist: String?,
) {
    val label: String get() = trackLabel(title, artist)
}

fun isMp3(fileName: String): Boolean = fileName.endsWith(".mp3", ignoreCase = true)

/** Sans titre dans le fichier, on affiche le nom du fichier sans son extension. */
fun titleOrFileName(title: String?, fileName: String): String =
    title?.trim()?.ifEmpty { null } ?: fileName.substringBeforeLast('.')

fun trackLabel(title: String, artist: String?): String =
    if (artist.isNullOrBlank()) title else "$title - $artist"
