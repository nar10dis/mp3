package local.mp3player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackTest {
    @Test fun `affiche titre - artiste`() = assertEquals("One More Time - Daft Punk", trackLabel("One More Time", "Daft Punk"))

    @Test fun `sans artiste affiche le titre seul`() {
        assertEquals("Demo", trackLabel("Demo", null))
        assertEquals("Demo", trackLabel("Demo", " "))
    }

    @Test fun `sans titre prend le nom du fichier`() {
        assertEquals("ma.chanson", titleOrFileName(null, "ma.chanson.mp3"))
        assertEquals("x", titleOrFileName("  ", "x.mp3"))
        assertEquals("Vrai titre", titleOrFileName(" Vrai titre ", "x.mp3"))
    }

    @Test fun `ne garde que les mp3`() {
        assertTrue(isMp3("A.MP3"))
        assertFalse(isMp3("a.jpg"))
        assertFalse(isMp3("mp3"))
    }
}
