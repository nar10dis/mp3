package local.mp3player

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // L'appli est toujours claire, même si le téléphone est en mode sombre.
        val light = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(light, light)
        super.onCreate(savedInstanceState)
        setContent { Mp3Theme { LibraryScreen() } }
    }
}
