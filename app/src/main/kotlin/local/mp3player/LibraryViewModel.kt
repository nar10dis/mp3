package local.mp3player

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.File

data class Progress(val done: Int, val total: Int)

data class LibraryState(
    val folder: Uri?,
    val sort: Sort,
    /** null tant que le dossier n'a pas été lu une première fois. */
    val tracks: List<Track>? = null,
    val data: LibraryData? = null,
    val progress: Progress? = null,
    val error: Boolean = false,
) {
    val hasFolder: Boolean get() = folder != null
}

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val musicFolder = MusicFolder(app)
    private val editor = SafeEditor(app)
    private var job: Job? = null

    /** Empêche de lire le dossier pendant qu'on y écrit. */
    private val files = Mutex()

    private val _state = MutableStateFlow(
        LibraryState(
            folder = prefs.getString("folder", null)?.toUri(),
            sort = Sort.entries.find { it.name == prefs.getString("sort", null) } ?: Sort.TITLE_ASC,
        ),
    )
    val state = _state.asStateFlow()

    fun chooseFolder(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        // Garde l'accès après un redémarrage, en écriture aussi pour modifier titres et pochettes.
        val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(uri, access)
        _state.value.folder?.takeIf { it != uri }?.let { old ->
            if (resolver.persistedUriPermissions.any { it.uri == old }) {
                resolver.releasePersistableUriPermission(old, access)
            }
        }
        prefs.edit { putString("folder", uri.toString()) }
        _state.value = LibraryState(uri, _state.value.sort)
        refresh()
    }

    fun setSort(sort: Sort) {
        prefs.edit { putString("sort", sort.name) }
        _state.update { it.copy(sort = sort) }
    }

    /** Relit le dossier, pour voir les fichiers ajoutés ou supprimés entre-temps. */
    fun refresh(): Job? {
        val tree = _state.value.folder ?: return null
        val previous = job
        return viewModelScope.launch {
            previous?.cancel()
            previous?.join()
            try {
                files.withLock {
                    withContext(NonCancellable) { editor.recover() }
                    val tracks = musicFolder.load(tree) { done, total ->
                        _state.update { it.copy(progress = Progress(done, total)) }
                    }
                    val seen = tracks.associate { it.fileName to it.modified }
                    val stored = _state.value.data ?: loadData(tree)
                    var before: LibraryData? = null
                    _state.update {
                        before = it.data
                        it.copy(
                            tracks = tracks, progress = null, error = false,
                            data = (it.data ?: stored).withSeen(seen, System.currentTimeMillis()),
                        )
                    }
                    _state.value.data?.let { if (it != before) withContext(NonCancellable) { saveData(tree, it) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LibraryViewModel", "Lecture du dossier impossible", e)
                _state.update { it.copy(tracks = null, progress = null, error = true) }
            }
        }.also { job = it }
    }

    fun putTag(tag: Tag) = updateData { it.putTag(tag) }

    fun removeTag(id: Int) = updateData { it.removeTag(id) }

    fun toggleTag(track: Track, id: Int) = updateData { it.toggleTag(track.fileName, id) }

    fun saveTrack(track: Track, title: String, artist: String, cover: Bitmap?, player: PlayerViewModel) {
        val tree = _state.value.folder ?: return
        val newTitle = title.trim()
        val newArtist = artist.trim()
        val infoChanged = newTitle != track.title || newArtist != track.artist.orEmpty()
        if (!infoChanged && cover == null) return

        viewModelScope.launch {
            try {
                // Une écriture commencée va au bout, même si l'écran est fermé.
                files.withLock {
                    withContext(NonCancellable) {
                        if (cover != null) {
                            musicFolder.writeCover(tree, track, withContext(Dispatchers.Default) { cover.toJpeg() })
                        }
                        if (infoChanged) {
                            player.beginEdit(track.id)
                            editor.writeInfo(track, newTitle, newArtist)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LibraryViewModel", "Modification impossible : ${track.fileName}", e)
                Toast.makeText(getApplication(), R.string.save_error, Toast.LENGTH_LONG).show()
            }
            refresh()?.join()
            player.endEdit(_state.value.tracks?.find { it.id == track.id } ?: track)
        }
    }

    /** La pochette de covers/ à effacer avec le morceau, sauf si un autre l'utilise (a.mp3 et a.m4a). */
    fun ownCover(track: Track): Uri? =
        track.cover?.takeIf { cover -> _state.value.tracks.orEmpty().none { it.id != track.id && it.cover == cover } }

    /** Efface du téléphone le fichier et sa pochette. */
    fun deleteTrack(track: Track, player: PlayerViewModel) {
        viewModelScope.launch {
            try {
                files.withLock { withContext(NonCancellable) { musicFolder.delete(track, ownCover(track)) } }
                player.removeFromQueue(track.id)
                _state.update { state -> state.copy(tracks = state.tracks?.filter { it.id != track.id }) }
                updateData { it.forget(track.fileName) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LibraryViewModel", "Suppression impossible : ${track.fileName}", e)
                Toast.makeText(getApplication(), R.string.delete_error, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun updateData(change: (LibraryData) -> LibraryData) {
        val current = _state.value
        val tree = current.folder ?: return
        if (current.data == null) return
        _state.update { it.copy(data = it.data?.let(change)) }
        viewModelScope.launch {
            files.withLock {
                // Le tout dernier état, qui a pu changer pendant l'attente.
                val latest = _state.value
                if (latest.folder == tree && latest.data != null) {
                    withContext(NonCancellable) { saveData(tree, latest.data) }
                }
            }
        }
    }

    /** La copie interne fait foi ; celle du dossier de musique sert après une réinstallation. */
    private suspend fun loadData(tree: Uri): LibraryData {
        val local = withContext(Dispatchers.IO) { dataFile(tree).takeIf { it.exists() }?.readText() }
        return parse(local) ?: parse(musicFolder.readData(tree)) ?: LibraryData()
    }

    private fun parse(text: String?): LibraryData? = try {
        text?.let(LibraryData::fromJson)
    } catch (e: JSONException) {
        Log.w("LibraryViewModel", "Fichier de tags abîmé", e)
        null
    }

    private suspend fun saveData(tree: Uri, data: LibraryData) {
        val json = data.toJson()
        withContext(Dispatchers.IO) {
            val file = dataFile(tree)
            val temporary = File(file.path + ".tmp")
            temporary.writeText(json)
            temporary.renameTo(file)
        }
        try {
            musicFolder.writeData(tree, json)
        } catch (e: Exception) {
            Log.w("LibraryViewModel", "Copie des tags impossible dans le dossier de musique", e)
        }
    }

    private fun dataFile(tree: Uri) =
        File(getApplication<Application>().filesDir, "library-${Uri.encode(tree.toString()).hashCode()}.json")
}
