package local.mp3player

import android.app.Application
import android.content.ComponentName
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class NowPlaying(
    val id: String,
    val title: String,
    val artist: String?,
    val isPlaying: Boolean,
    val shuffle: Boolean,
    val repeatMode: Int,
)

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val connection = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java)),
    ).buildAsync()
    private var controller: MediaController? = null
    private var coverJob: Job? = null

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying = _nowPlaying.asStateFlow()

    private val _cover = MutableStateFlow<ImageBitmap?>(null)
    val cover = _cover.asStateFlow()

    val position: Long get() = controller?.currentPosition ?: 0
    val duration: Long get() = controller?.duration?.coerceAtLeast(0) ?: 0

    init {
        connection.addListener({
            if (connection.isCancelled) return@addListener
            controller = connection.get().also {
                it.addListener(listener)
                publish(it)
            }
        }, ContextCompat.getMainExecutor(app))
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        val changed = item?.mediaId != _nowPlaying.value?.id
        _nowPlaying.value = item?.let {
            NowPlaying(
                id = it.mediaId,
                title = it.mediaMetadata.title?.toString().orEmpty(),
                artist = it.mediaMetadata.artist?.toString(),
                isPlaying = player.isPlaying,
                shuffle = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
            )
        }
        if (changed) {
            _cover.value = null
            showCover(item)
        }
    }

    private fun showCover(item: MediaItem?) {
        coverJob?.cancel()
        if (item != null) coverJob = viewModelScope.launch {
            _cover.value = loadCover(getApplication(), item.mediaId.toUri(), item.mediaMetadata.artworkUri)
                ?.asImageBitmap()
        }
    }

    /** Libère le fichier s'il est en cours de lecture, le temps de le réécrire. */
    fun beginEdit(id: String) {
        controller?.run { if (currentMediaItem?.mediaId == id) stop() }
    }

    /** Met à jour la file d'attente, puis reprend la lecture là où elle en était. */
    fun endEdit(track: Track) {
        val player = controller ?: return
        for (i in 0 until player.mediaItemCount) {
            if (player.getMediaItemAt(i).mediaId == track.id) player.replaceMediaItem(i, track.toMediaItem())
        }
        if (player.currentMediaItem?.mediaId == track.id) {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            showCover(player.currentMediaItem)
        }
    }

    /** Joue ce titre, puis la suite de la liste. */
    fun play(tracks: List<Track>, track: Track) {
        val player = controller ?: return
        player.setMediaItems(tracks.map { it.toMediaItem() }, tracks.indexOf(track), 0)
        player.prepare()
        player.play()
    }

    fun togglePlay() {
        val player = controller ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare() // après une erreur
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
            player.play()
        }
    }

    fun next() { controller?.seekToNext() }
    fun previous() { controller?.seekToPrevious() }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun toggleShuffle() { controller?.run { shuffleModeEnabled = !shuffleModeEnabled } }

    /** Non -> toute la liste -> un seul titre. */
    fun cycleRepeat() {
        controller?.run {
            repeatMode = when (repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    override fun onCleared() = MediaController.releaseFuture(connection)

    private fun Track.toMediaItem() = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setArtist(artist).setArtworkUri(cover).build(),
        )
        .build()
}
