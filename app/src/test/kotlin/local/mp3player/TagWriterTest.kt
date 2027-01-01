package local.mp3player

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.exceptions.CannotWriteException
import org.jaudiotagger.audio.mp3.MP3File
import org.jaudiotagger.tag.FieldKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TagWriterTest {
    @get:Rule val folder = TemporaryFolder()

    private fun sample(name: String): File {
        val file = File(folder.root, name)
        javaClass.getResourceAsStream("/$name")!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    private fun info(file: File) = AudioFileIO.read(file).tag.let {
        listOf(it.getFirst(FieldKey.TITLE), it.getFirst(FieldKey.ARTIST), it.getFirst(FieldKey.ALBUM))
    }

    @Test fun `ecrit titre et artiste sans toucher au reste`() {
        for (name in listOf("a.mp3", "v1.mp3", "a.m4a", "a.flac", "a.ogg")) {
            val file = sample(name)
            writeFileInfo(file, "Été 日本", "Björk & Cie")
            assertEquals(name, listOf("Été 日本", "Björk & Cie", "Album"), info(file))
        }
    }

    @Test fun `vide l'artiste, aussi dans l'ancien format`() {
        for (name in listOf("a.mp3", "v1.mp3", "a.m4a", "a.flac", "a.ogg")) {
            val file = sample(name)
            writeFileInfo(file, "Titre", "")
            assertEquals(name, listOf("Titre", "", "Album"), info(file))
        }
        val old = sample("v1.mp3").also { writeFileInfo(it, "Titre", "") }
        assertEquals("", (AudioFileIO.read(old) as MP3File).iD3v1Tag.getFirst(FieldKey.ARTIST))
    }

    @Test fun `signale un fichier qu'il ne sait pas modifier`() {
        // Un titre plus long oblige à décaler le contenu, ce qui casserait un m4a fragmenté.
        assertThrows(CannotWriteException::class.java) { writeFileInfo(sample("frag.m4a"), "Un titre bien plus long", "Artiste") }
    }
}
