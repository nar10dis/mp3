package local.mp3player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(playing: NowPlaying, cover: ImageBitmap?, player: PlayerViewModel, onEdit: () -> Unit, onClose: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val time by produceState(player.position to player.duration, playing.id) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = player.position to player.duration
                delay(250)
            }
        }
    }
    val (position, duration) = time
    var dragged by remember { mutableStateOf<Float?>(null) }
    val shownPosition = dragged?.let { (it * duration).toLong() } ?: position

    BoxWithConstraints(
        // Bloque les appuis, qui sinon atteindraient la liste cachée derrière.
        Modifier.fillMaxSize().background(Color.White).pointerInput(Unit) {},
    ) {
        val wheelSize = minOf(maxWidth * 0.68f, maxHeight * 0.42f)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f).background(Palette.Green), contentAlignment = Alignment.Center) {
                if (cover != null) {
                    Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Image(
                        painterResource(R.drawable.ic_note), null,
                        Modifier.statusBarsPadding().padding(top = 32.dp).fillMaxSize(0.8f),
                    )
                }
                IconAction(
                    R.drawable.ic_chevron_down, stringResource(R.string.close), onClose,
                    Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 14.dp, top = 8.dp)
                        .background(Color.White, CircleShape),
                )
                IconAction(
                    R.drawable.ic_dots_vertical, stringResource(R.string.edit), onEdit,
                    Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 14.dp, top = 8.dp)
                        .background(Color.White, CircleShape),
                )
            }
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        TitleAndArtist(playing, MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        stringResource(R.string.time, formatTime(shownPosition), formatTime(duration)),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Gray,
                    )
                }
                Wheel(
                    progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                    size = wheelSize,
                    onSeek = { player.seekTo((it * duration).toLong()) },
                    onDrag = { dragged = it },
                ) {
                    fun active(on: Boolean) = if (on) Palette.GreenStrong else Palette.Ink
                    IconAction(
                        R.drawable.ic_arrows_shuffle, stringResource(R.string.shuffle), player::toggleShuffle,
                        Modifier.align(BiasAlignment(0f, -0.8f)), active(playing.shuffle),
                    )
                    IconAction(
                        if (playing.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_once else R.drawable.ic_repeat,
                        stringResource(R.string.repeat), player::cycleRepeat,
                        Modifier.align(BiasAlignment(0f, 0.8f)), active(playing.repeatMode != Player.REPEAT_MODE_OFF),
                    )
                    IconAction(
                        R.drawable.ic_player_skip_back, stringResource(R.string.previous), player::previous,
                        Modifier.align(BiasAlignment(-0.8f, 0f)),
                    )
                    IconAction(
                        R.drawable.ic_player_skip_forward, stringResource(R.string.next), player::next,
                        Modifier.align(BiasAlignment(0.8f, 0f)),
                    )
                    Box(Modifier.align(Alignment.Center)) { PlayPause(playing.isPlaying, player::togglePlay) }
                }
            }
        }
    }
}
