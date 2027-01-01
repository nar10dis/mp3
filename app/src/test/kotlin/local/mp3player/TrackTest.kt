package local.mp3player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun `ne garde que les fichiers audio`() {
        assertTrue(isAudio("A.MP3"))
        assertTrue(isAudio("ma.chanson.m4a"))
        assertFalse(isAudio("a.jpg"))
        assertFalse(isAudio("mp3"))
    }

    @Test fun `la pochette porte le nom du mp3`() {
        assertEquals("ma.chanson", coverBaseName("ma.chanson.jpg"))
        assertEquals("x", coverBaseName("x.JPEG"))
        assertNull(coverBaseName("x.png"))
    }

    @Test fun `affiche le temps`() {
        assertEquals("0:00", formatTime(-5))
        assertEquals("1:24", formatTime(84_999))
        assertEquals("75:03", formatTime(4_503_000))
    }

    @Test fun `la molette part du haut et tourne vers la droite`() {
        assertEquals(0f, wheelFraction(0f, -10f), 0.001f)
        assertEquals(0.25f, wheelFraction(10f, 0f), 0.001f)
        assertEquals(0.5f, wheelFraction(0f, 10f), 0.001f)
        assertEquals(0.75f, wheelFraction(-10f, 0f), 0.001f)
    }

    @Test fun `la molette s'arrête aux extrémités`() {
        assertEquals(1f, dragFraction(0.98f, 0.02f), 0f)
        assertEquals(0f, dragFraction(0.02f, 0.98f), 0f)
        assertEquals(0.4f, dragFraction(0.3f, 0.4f), 0f)
    }
}
