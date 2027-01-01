package local.mp3player

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(library: LibraryViewModel = viewModel(), player: PlayerViewModel = viewModel()) {
    val state by library.state.collectAsStateWithLifecycle()
    val nowPlaying by player.nowPlaying.collectAsStateWithLifecycle()
    val cover by player.cover.collectAsStateWithLifecycle()
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var editedId by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf<Int?>(null) }
    var query by rememberSaveable { mutableStateOf<String?>(null) } // null = recherche fermée

    val picker = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) library.chooseFolder(uri)
    }
    val chooseFolder = { picker.launch(state.folder) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { library.refresh() }

    val data = state.data ?: LibraryData()
    val activeFilter = filter.takeIf { id -> data.tags.any { it.id == id } }

    Surface(Modifier.fillMaxSize()) {
        Box {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                BackHandler(enabled = query != null) { query = null }
                Header(state, query, onQuery = { query = it }, onSort = library::setSort) { showSettings = true }
                if (state.tracks != null && data.tags.isNotEmpty()) {
                    TagFilters(data.tags, activeFilter) { filter = it }
                }
                Box(Modifier.weight(1f)) {
                    val shown = remember(state.tracks, data, activeFilter, query, state.sort) {
                        state.tracks?.let { visibleTracks(it, data, activeFilter, query.orEmpty(), state.sort) }
                    }
                    Library(state, shown, data, nowPlaying?.id, chooseFolder, { editedId = it.id }, player::playNext) { track ->
                        if (track.id == nowPlaying?.id) showPlayer = true else player.play(shown.orEmpty(), track)
                    }
                }
                nowPlaying?.let { playing ->
                    NowPlayingBar(playing, cover, player, onQueue = { showQueue = true }) { showPlayer = true }
                }
            }
            AnimatedVisibility(
                visible = showPlayer && nowPlaying != null,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                BackHandler { showPlayer = false }
                nowPlaying?.let { playing ->
                    PlayerScreen(playing, cover, player, onEdit = { editedId = playing.id }) { showPlayer = false }
                }
            }
        }
    }
    if (showQueue) QueueSheet(player) { showQueue = false }
    if (showSettings) {
        SettingsSheet(state.folder, data, library, chooseFolder) { showSettings = false }
    }
    state.tracks?.find { it.id == editedId }?.let { track ->
        EditSheet(
            track, data, library,
            onSave = { title, artist, picked -> library.saveTrack(track, title, artist, picked, player) },
            onDelete = { library.deleteTrack(track, player) },
            onClose = { editedId = null },
        )
    }
}

@Composable
private fun Header(
    state: LibraryState,
    query: String?,
    onQuery: (String?) -> Unit,
    onSort: (Sort) -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 4.dp).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (query != null) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            InputField(
                query, onQuery, Modifier.weight(1f).focusRequester(focus),
                hint = stringResource(R.string.search_hint), action = ImeAction.Search,
            )
            IconAction(R.drawable.ic_x, stringResource(R.string.close), { onQuery(null) })
        } else {
            Text(stringResource(R.string.music), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            if (!state.tracks.isNullOrEmpty()) {
                IconAction(R.drawable.ic_search, stringResource(R.string.search), { onQuery("") })
                SortMenu(state.sort, onSort)
            }
            if (state.hasFolder) IconAction(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
        }
    }
}

@Composable
private fun SortMenu(current: Sort, onSort: (Sort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_arrows_sort, stringResource(R.string.sort), { open = true })
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Color.White) {
            Sort.entries.forEach { sort ->
                val label = when (sort) {
                    Sort.TITLE_ASC -> R.string.sort_title_asc
                    Sort.TITLE_DESC -> R.string.sort_title_desc
                    Sort.ADDED_DESC -> R.string.sort_added_desc
                    Sort.ADDED_ASC -> R.string.sort_added_asc
                }
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = { onSort(sort); open = false },
                    modifier = Modifier.semantics { selected = sort == current },
                    trailingIcon = { if (sort == current) Icon(painterResource(R.drawable.ic_check), null) },
                )
            }
        }
    }
}

@Composable
private fun TagFilters(tags: List<Tag>, active: Int?, onFilter: (Int?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            if (active == null) Chip(stringResource(R.string.all), Palette.Ink, Color.White) { onFilter(null) }
            else OutlinedChip(stringResource(R.string.all)) { onFilter(null) }
        }
        items(tags, key = { it.id }) { tag ->
            TagChip(tag, chosen = tag.id == active) { onFilter(if (tag.id == active) null else tag.id) }
        }
    }
}

@Composable
private fun Library(
    state: LibraryState,
    shown: List<Track>?,
    data: LibraryData,
    playingId: String?,
    onChooseFolder: () -> Unit,
    onEdit: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onPlay: (Track) -> Unit,
) {
    when {
        !state.hasFolder -> Message(
            stringResource(R.string.no_folder), stringResource(R.string.no_folder_help), onChooseFolder,
        )
        state.error -> Message(null, stringResource(R.string.folder_error), onChooseFolder)
        state.tracks == null || shown == null -> state.progress?.let {
            Message(null, stringResource(R.string.scanning, it.done, it.total))
        }
        state.tracks.isEmpty() -> Message(null, stringResource(R.string.empty_folder), onChooseFolder)
        shown.isEmpty() -> Text(
            stringResource(R.string.no_result), Modifier.fillMaxWidth().padding(32.dp),
            color = Palette.Gray, textAlign = TextAlign.Center,
        )
        else -> LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.id }) { track ->
                SwipeToPlayNext({ onPlayNext(track) }) {
                    TrackRow(track, data.tagsOf(track.fileName), track.id == playingId, { onEdit(track) }) { onPlay(track) }
                }
            }
            // Sans bande de lecture, la fin de la liste doit rester au-dessus des boutons d'Android.
            if (playingId == null) item { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

/** Glisser la ligne vers la droite puis relâcher : le titre sera lu ensuite. */
@Composable
private fun SwipeToPlayNext(onPlayNext: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var offset by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val trigger = with(density) { 56.dp.toPx() }
    val fling = with(density) { 400.dp.toPx() }
    val limit = with(density) { 150.dp.toPx() }
    val label = stringResource(R.string.play_next)
    Box(
        Modifier
            .background(Palette.Ink)
            .semantics { customActions = listOf(CustomAccessibilityAction(label) { onPlayNext(); true }) }
            .draggable(
                rememberDraggableState { delta ->
                    val before = offset
                    offset = (before + delta).coerceIn(0f, limit)
                    if (before < trigger && offset >= trigger) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                Orientation.Horizontal,
                onDragStopped = { velocity ->
                    // Un petit coup sec suffit aussi.
                    if (offset >= trigger || (offset > 0 && velocity > fling)) onPlayNext()
                    scope.launch { animate(offset, 0f) { value, _ -> offset = value } }
                },
            ),
    ) {
        Row(
            Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_playlist), null, Modifier.size(20.dp), tint = Color.White)
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White)
        }
        Box(Modifier.offset { IntOffset(offset.roundToInt(), 0) }) { content() }
    }
}

@Composable
private fun TrackRow(track: Track, tags: List<Tag>, active: Boolean, onEdit: () -> Unit, onClick: () -> Unit) {
    val ink = if (active) Palette.GreenInk else Palette.Ink
    Column(
        Modifier.background(if (active) Palette.Green else Color.White).combinedClickable(
            onLongClickLabel = stringResource(R.string.edit), onLongClick = onEdit, onClick = onClick,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(track.label, Modifier.weight(1f), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            tags.forEach { tag ->
                val outline = if (active) Modifier.border(1.5.dp, Color.White, CircleShape) else Modifier
                Box(Modifier.size(12.dp).background(tag.color.background, CircleShape).then(outline))
            }
        }
        HorizontalDivider(color = Palette.Line)
    }
}

@Composable
private fun NowPlayingBar(
    playing: NowPlaying, cover: ImageBitmap?, player: PlayerViewModel, onQueue: () -> Unit, onOpen: () -> Unit,
) {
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
            IconAction(R.drawable.ic_playlist, stringResource(R.string.queue), onQueue)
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
