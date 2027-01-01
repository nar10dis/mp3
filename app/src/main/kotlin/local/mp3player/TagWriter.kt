package local.mp3player

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.mp3.MP3File
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag as FileTag
import org.jaudiotagger.tag.TagOptionSingleton
import java.io.File
import java.io.IOException
import java.util.logging.Level
import java.util.logging.Logger

private val EDITABLE_EXTENSIONS = setOf("mp3", "m4a", "flac", "ogg")

fun canEditInfo(fileName: String): Boolean = fileName.substringAfterLast('.', "").lowercase() in EDITABLE_EXTENSIONS

private val logger = Logger.getLogger("org.jaudiotagger").apply { level = Level.OFF } // très bavard

/** Écrit titre et artiste dans [file], puis le relit pour s'assurer qu'il est resté valide. */
fun writeFileInfo(file: File, title: String, artist: String) {
    logger.level = Level.OFF
    TagOptionSingleton.getInstance().isAndroid = true
    val audio = AudioFileIO.read(file)
    val length = audio.audioHeader.trackLength
    audio.tagOrCreateAndSetDefault.setInfo(title, artist)
    // Certains vieux mp3 ont les infos en double, dans un second format.
    (audio as? MP3File)?.iD3v1Tag?.setInfo(title, artist)
    audio.commit()

    val check = AudioFileIO.read(file)
    if (check.tag?.getFirst(FieldKey.TITLE).orEmpty() != title || check.audioHeader.trackLength != length) {
        throw IOException("Le fichier modifié n'est pas valide")
    }
}

private fun FileTag.setInfo(title: String, artist: String) {
    if (title.isEmpty()) deleteField(FieldKey.TITLE) else setField(FieldKey.TITLE, title)
    if (artist.isEmpty()) deleteField(FieldKey.ARTIST) else setField(FieldKey.ARTIST, artist)
}
