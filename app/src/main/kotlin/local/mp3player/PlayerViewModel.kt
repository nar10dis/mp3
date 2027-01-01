package local.mp3player

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.os.bundleOf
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

    // On mélange la file nous-mêmes : le mélange de Media3 place le titre en cours n'importe où, même en dernier.
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private var shuffle = prefs.getBoolean("shuffle", false)

    /** Titres glissés vers la droite, à lire ensuite. */
    private val askedNext = mutableSetOf<String>()

    /** Le titre en cours, puis ceux à suivre. */
    private val _queue = MutableStateFlow<List<QueueItem>>(emptyList())
    val queue = _queue.asStateFlow()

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
                publishQueue(it)
            }
        }, ContextCompat.getMainExecutor(app))
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) publishQueue(player)
        }
    }

    private fun publishQueue(player: Player) {
        _queue.value = (player.currentMediaItemIndex until player.mediaItemCount).map { i ->
            val item = player.getMediaItemAt(i)
            QueueItem(item.mediaId, item.mediaMetadata.title?.toString().orEmpty(), item.mediaMetadata.artist?.toString())
        }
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
                shuffle = shuffle,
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
            val item = player.getMediaItemAt(i)
            if (item.mediaId == track.id) player.replaceMediaItem(i, track.toMediaItem(item.order))
        }
        if (player.currentMediaItem?.mediaId == track.id) {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            showCover(player.currentMediaItem)
        }
    }

    /** Joue ce titre, puis la suite de la liste (ou tout le reste, mélangé, en mode aléatoire). */
    fun play(tracks: List<Track>, track: Track) {
        val player = controller ?: return
        askedNext.clear()
        val items = tracks.mapIndexed { i, it -> it.toMediaItem(order = i) }
        val index = tracks.indexOf(track)
        if (shuffle) {
            player.setMediaItems(listOf(items[index]) + shuffleAround(items, index).after, 0, 0)
        } else {
            player.setMediaItems(items, index, 0)
        }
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

    fun toggleShuffle() {
        val player = controller ?: return
        shuffle = !shuffle
        prefs.edit { putBoolean("shuffle", shuffle) }
        if (player.mediaItemCount > 0) {
            val items = List(player.mediaItemCount) { player.getMediaItemAt(it) }
            val index = player.currentMediaItemIndex
            val around = if (shuffle) shuffleAround(items, index) else restoreAround(items, index) { it.order }
            // On ne touche pas au titre en cours, pour ne pas couper la musique.
            player.removeMediaItems(index + 1, items.size)
            player.removeMediaItems(0, index)
            player.addMediaItems(0, around.before)
            player.addMediaItems(around.after)
        }
        publish(player)
    }

    /** Place le titre juste après celui en cours ; s'il n'y a rien en lecture, il démarre. */
    fun playNext(track: Track) {
        val player = controller ?: return
        if (player.mediaItemCount == 0) return play(listOf(track), track)
        val current = player.currentMediaItemIndex
        val ids = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
        if (ids[current] == track.id) return
        val position = nextPosition(ids, current, askedNext, track.id)
        when (val from = ids.indexOf(track.id)) {
            -1 -> player.addMediaItem(position, track.toMediaItem(player.getMediaItemAt(current).order))
            else -> player.moveMediaItem(from, if (from < position) position - 1 else position)
        }
        askedNext += track.id
        val message = getApplication<Application>().getString(R.string.added_next, track.title)
        Toast.makeText(getApplication(), message, Toast.LENGTH_SHORT).show()
    }

    fun playFromQueue(id: String) {
        val player = controller ?: return
        player.seekTo(player.indexOf(id) ?: return, 0)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    fun removeFromQueue(id: String) {
        controller?.run { removeMediaItem(indexOf(id) ?: return) }
    }

    private fun Player.indexOf(id: String) = (0 until mediaItemCount).find { getMediaItemAt(it).mediaId == id }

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

    /** Place du titre dans la liste d'origine, pour la retrouver quand on coupe l'aléatoire. */
    private val MediaItem.order: Int get() = mediaMetadata.extras?.getInt(ORDER) ?: 0

    private fun Track.toMediaItem(order: Int) = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setArtist(artist).setArtworkUri(cover)
                .setExtras(bundleOf(ORDER to order)).build(),
        )
        .build()

    private companion object {
        const val ORDER = "order"
    }
}
