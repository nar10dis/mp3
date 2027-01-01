package local.mp3player

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Progress(val done: Int, val total: Int)

data class LibraryState(
    val hasFolder: Boolean,
    /** null tant que le dossier n'a pas été lu une première fois. */
    val tracks: List<Track>? = null,
    val progress: Progress? = null,
    val error: Boolean = false,
)

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val musicFolder = MusicFolder(app)
    private var folder: Uri? = prefs.getString("folder", null)?.toUri()
    private var job: Job? = null

    private val _state = MutableStateFlow(LibraryState(hasFolder = folder != null))
    val state = _state.asStateFlow()

    fun chooseFolder(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        // Garde l'accès après un redémarrage. L'écriture servira à modifier titres et pochettes.
        val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(uri, access)
        folder?.takeIf { it != uri }?.let { old ->
            if (resolver.persistedUriPermissions.any { it.uri == old }) {
                resolver.releasePersistableUriPermission(old, access)
            }
        }
        folder = uri
        prefs.edit { putString("folder", uri.toString()) }
        _state.value = LibraryState(hasFolder = true)
        refresh()
    }

    /** Relit le dossier, pour voir les mp3 ajoutés ou supprimés entre-temps. */
    fun refresh() {
        val tree = folder ?: return
        val previous = job
        job = viewModelScope.launch {
            previous?.cancel()
            previous?.join()
            try {
                val tracks = musicFolder.load(tree) { done, total ->
                    _state.update { it.copy(progress = Progress(done, total)) }
                }
                _state.value = LibraryState(hasFolder = true, tracks = tracks)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LibraryViewModel", "Lecture du dossier impossible", e)
                _state.value = LibraryState(hasFolder = true, error = true)
            }
        }
    }
}
