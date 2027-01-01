package local.mp3player

import org.junit.Assert.assertEquals
import org.junit.Test

class CropTest {
    @Test fun `sans geste, garde le carre central`() {
        assertEquals(CropSquare(500, 0, 1000), cropSquare(2000, 1000, 1f, 0f, 0f))
        assertEquals(CropSquare(0, 250, 1000), cropSquare(1000, 1500, 1f, 0f, 0f))
    }

    @Test fun `pousser l'image a droite montre sa partie gauche`() {
        val offset = limitOffset(9f, 2000, 1000, 1f)
        assertEquals(CropSquare(0, 0, 1000), cropSquare(2000, 1000, 1f, offset, 0f))
        assertEquals(CropSquare(1000, 0, 1000), cropSquare(2000, 1000, 1f, -offset, 0f))
    }

    @Test fun `le zoom reduit le carre et reste dans l'image`() {
        assertEquals(CropSquare(750, 250, 500), cropSquare(2000, 1000, 2f, 0f, 0f))
        val corner = limitOffset(-9f, 1000, 1000, 2f)
        assertEquals(CropSquare(1500, 500, 500), cropSquare(2000, 1000, 2f, limitOffset(-9f, 2000, 1000, 2f), corner))
    }
}
