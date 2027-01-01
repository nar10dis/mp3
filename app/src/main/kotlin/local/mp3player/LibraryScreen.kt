package local.mp3player

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun LibraryScreen(library: LibraryViewModel = viewModel(), player: PlayerViewModel = viewModel()) {
    val state by library.state.collectAsStateWithLifecycle()
    val nowPlaying by player.nowPlaying.collectAsStateWithLifecycle()
    val cover by player.cover.collectAsStateWithLifecycle()
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) library.chooseFolder(uri)
    }
    val chooseFolder = { picker.launch(state.folder) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { library.refresh() }

    Surface(Modifier.fillMaxSize()) {
        Box {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Header(showSettingsButton = state.hasFolder) { showSettings = true }
                Box(Modifier.weight(1f)) {
                    Library(state, nowPlaying?.id, chooseFolder) { tracks, track ->
                        if (track.uri.toString() == nowPlaying?.id) showPlayer = true else player.play(tracks, track)
                    }
                }
                nowPlaying?.let { playing ->
                    NowPlayingBar(playing, cover, player) { showPlayer = true }
                }
            }
            AnimatedVisibility(
                visible = showPlayer && nowPlaying != null,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                BackHandler { showPlayer = false }
                nowPlaying?.let { PlayerScreen(it, cover, player) { showPlayer = false } }
            }
        }
    }
    if (showSettings) {
        SettingsSheet(state.folder, chooseFolder, library::refresh) { showSettings = false }
    }
}

@Composable
private fun Header(showSettingsButton: Boolean, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 4.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.music), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        if (showSettingsButton) IconAction(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
    }
}

@Composable
private fun Library(
    state: LibraryState,
    playingId: String?,
    onChooseFolder: () -> Unit,
    onPlay: (List<Track>, Track) -> Unit,
) {
    val tracks = state.tracks
    when {
        !state.hasFolder -> Message(
            stringResource(R.string.no_folder), stringResource(R.string.no_folder_help), onChooseFolder,
        )
        state.error -> Message(null, stringResource(R.string.folder_error), onChooseFolder)
        tracks == null -> state.progress?.let {
            Message(null, stringResource(R.string.scanning, it.done, it.total))
        }
        tracks.isEmpty() -> Message(null, stringResource(R.string.empty_folder), onChooseFolder)
        else -> LazyColumn(Modifier.fillMaxSize()) {
            items(tracks, key = { it.uri.toString() }) { track ->
                TrackRow(track, active = track.uri.toString() == playingId) { onPlay(tracks, track) }
            }
            // Sans bande de lecture, la fin de la liste doit rester au-dessus des boutons d'Android.
            if (playingId == null) item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun TrackRow(track: Track, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(if (active) Palette.Green else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            track.label,
            Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            color = if (active) Palette.GreenInk else Palette.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = Palette.Line)
    }
}

@Composable
private fun NowPlayingBar(playing: NowPlaying, cover: ImageBitmap?, player: PlayerViewModel, onOpen: () -> Unit) {
    Column(Modifier.background(Palette.Bar).clickable(onClick = onOpen).navigationBarsPadding()) {
        HorizontalDivider(color = Palette.BarLine)
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp).height(72.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(cover, 48.dp, 5.dp)
            Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                TitleAndArtist(playing, MaterialTheme.typography.titleMedium)
            }
            PlayPause(playing.isPlaying, player::togglePlay)
            IconAction(R.drawable.ic_player_skip_forward, stringResource(R.string.next), player::next)
        }
    }
}

@Composable
fun TitleAndArtist(playing: NowPlaying, titleStyle: TextStyle) {
    Text(playing.title, style = titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (!playing.artist.isNullOrBlank()) {
        Text(
            playing.artist, style = MaterialTheme.typography.bodySmall, color = Palette.Gray,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CoverImage(cover: ImageBitmap?, size: Dp, corner: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner)).background(Palette.Green),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Image(painterResource(R.drawable.ic_note), null, Modifier.fillMaxSize(0.65f))
        }
    }
}

@Composable
fun PlayPause(isPlaying: Boolean, onClick: () -> Unit) = IconAction(
    if (isPlaying) R.drawable.ic_player_pause else R.drawable.ic_player_play,
    stringResource(if (isPlaying) R.string.pause else R.string.play),
    onClick,
)

@Composable
fun IconAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Palette.Ink,
) {
    IconButton(onClick, modifier.size(48.dp)) { Icon(painterResource(icon), label, tint = tint) }
}

@Composable
private fun Message(title: String?, text: String, onChooseFolder: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        CoverImage(null, 150.dp, 14.dp)
        if (title != null) Text(title, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleLarge)
        Text(text, color = Palette.Gray, textAlign = TextAlign.Center)
        if (onChooseFolder != null) {
            Button(onChooseFolder, Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp)) {
                Text(stringResource(R.string.choose_folder))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(folder: Uri?, onChooseFolder: () -> Unit, onRescan: () -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, dragHandle = null, containerColor = Color.White) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconAction(R.drawable.ic_x, stringResource(R.string.close), onClose)
            }
            Text(
                stringResource(R.string.music_folder), Modifier.padding(top = 8.dp, bottom = 5.dp),
                style = MaterialTheme.typography.bodySmall, color = Palette.Gray,
            )
            val shape = RoundedCornerShape(9.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Palette.Field)
                    .border(1.dp, Palette.FieldLine, shape)
                    .clickable(onClick = onChooseFolder)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(folder?.let(::folderPath).orEmpty(), Modifier.weight(1f))
                Icon(painterResource(R.drawable.ic_folder), stringResource(R.string.choose_folder))
            }
            Row(
                Modifier
                    .padding(top = 8.dp)
                    .clickable { onRescan(); onClose() }
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_refresh), null)
                Text(stringResource(R.string.rescan), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** "primary:Music/mp3" -> "/Music/mp3" */
private fun folderPath(tree: Uri): String = "/" + DocumentsContract.getTreeDocumentId(tree).substringAfter(':')
