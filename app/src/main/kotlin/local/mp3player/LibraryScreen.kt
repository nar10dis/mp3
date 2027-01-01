package local.mp3player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(viewModel: LibraryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.chooseFolder(uri)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (state.hasFolder) {
                        TextButton(onClick = { picker.launch(null) }) {
                            Text(stringResource(R.string.change_folder))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val tracks = state.tracks
        val progress = state.progress
        when {
            !state.hasFolder -> Message(stringResource(R.string.welcome), padding) { picker.launch(null) }
            state.error -> Message(stringResource(R.string.folder_error), padding) { picker.launch(null) }
            tracks == null -> Message(
                progress?.let { stringResource(R.string.scanning, it.done, it.total) }.orEmpty(),
                padding,
            )
            tracks.isEmpty() -> Message(stringResource(R.string.empty_folder), padding)
            else -> TrackList(tracks, padding)
        }
    }
}

@Composable
private fun TrackList(tracks: List<Track>, padding: PaddingValues) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        items(tracks, key = { it.uri.toString() }) { track ->
            Text(
                text = track.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun Message(text: String, padding: PaddingValues, onChooseFolder: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(text, textAlign = TextAlign.Center)
        if (onChooseFolder != null) {
            Button(onClick = onChooseFolder) { Text(stringResource(R.string.choose_folder)) }
        }
    }
}
