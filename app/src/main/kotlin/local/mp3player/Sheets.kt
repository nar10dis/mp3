package local.mp3player

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
        containerColor = Color.White,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconAction(R.drawable.ic_x, stringResource(R.string.close), onClose)
            }
            content()
        }
    }
}

@Composable
private fun MainButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(top = 20.dp).height(48.dp), enabled) { Text(text) }

@Composable
fun SettingsSheet(
    folder: Uri?, data: LibraryData, library: LibraryViewModel, onChooseFolder: () -> Unit, onClose: () -> Unit,
) {
    var edited by remember { mutableStateOf<Tag?>(null) }
    var creating by remember { mutableStateOf(false) }

    Sheet(stringResource(R.string.settings), onClose) {
        FieldLabel(stringResource(R.string.music_folder))
        Row(
            Modifier.fieldBox().clickable(onClick = onChooseFolder).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(folder?.let(::folderPath).orEmpty(), Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_folder), stringResource(R.string.choose_folder))
        }
        LinkAction(R.drawable.ic_refresh, stringResource(R.string.rescan)) {
            library.refresh()
            onClose()
        }
        FieldLabel(stringResource(R.string.my_tags))
        data.tags.forEach { tag ->
            Row(
                Modifier.fillMaxWidth().clickable { edited = tag }.heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { TagChip(tag) }
                Icon(painterResource(R.drawable.ic_pencil), stringResource(R.string.edit_tag))
            }
            HorizontalDivider(color = Palette.Line)
        }
        LinkAction(R.drawable.ic_plus, stringResource(R.string.new_tag)) { creating = true }
    }
    if (creating) TagSheet(null, data, library::putTag, onDelete = {}) { creating = false }
    edited?.let { tag ->
        TagSheet(tag, data, library::putTag, onDelete = { library.removeTag(tag.id) }) { edited = null }
    }
}

@Composable
fun EditSheet(
    track: Track,
    data: LibraryData,
    library: LibraryViewModel,
    onSave: (title: String, artist: String, cover: Bitmap?) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf(track.title) }
    var artist by rememberSaveable { mutableStateOf(track.artist.orEmpty()) }
    val assigned = data.assigned[track.fileName].orEmpty()
    var picked by remember { mutableStateOf<Bitmap?>(null) }
    var toCrop by remember { mutableStateOf<Bitmap?>(null) }
    var creating by remember { mutableStateOf(false) }
    val editable = canEditInfo(track.fileName)

    val current by produceState<Bitmap?>(null, track) { value = loadCover(context, track.uri, track.cover) }
    val useImage = { uri: Uri ->
        scope.launch {
            try {
                toCrop = readPickedImage(context, uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("EditSheet", "Image illisible : $uri", e)
                Toast.makeText(context, R.string.cover_error, Toast.LENGTH_LONG).show()
            }
        }
    }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> if (uri != null) useImage(uri) }
    val camera = rememberLauncherForActivityResult(TakeCoverPhoto) { taken -> if (taken) useImage(photoUri(context)) }
    var confirmDelete by remember { mutableStateOf(false) }
    var choosingCover by remember { mutableStateOf(false) }

    Sheet(stringResource(R.string.edit), onClose) {
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val preview = picked ?: current
            CoverImage(remember(preview) { preview?.asImageBitmap() }, 76.dp, 5.dp)
            Column {
                Text(
                    track.fileName, style = MaterialTheme.typography.bodySmall, color = Palette.Gray,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Box {
                    OutlinedChip(stringResource(R.string.choose_cover), R.drawable.ic_photo) { choosingCover = true }
                    DropdownMenu(choosingCover, { choosingCover = false }, containerColor = Color.White) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.from_gallery)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_photo), null) },
                            onClick = {
                                choosingCover = false
                                gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.from_camera)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_camera), null) },
                            onClick = {
                                choosingCover = false
                                try {
                                    camera.launch(photoUri(context))
                                } catch (e: ActivityNotFoundException) {
                                    Log.w("EditSheet", "Pas d'appareil photo", e)
                                    Toast.makeText(context, R.string.no_camera, Toast.LENGTH_LONG).show()
                                }
                            },
                        )
                    }
                }
            }
        }
        FieldLabel(stringResource(R.string.title))
        InputField(title, { title = it }, enabled = editable)
        FieldLabel(stringResource(R.string.artist))
        InputField(artist, { artist = it }, enabled = editable)
        if (!editable) FieldLabel(stringResource(R.string.info_read_only))
        FieldLabel(stringResource(R.string.tags))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            data.tags.forEach { tag ->
                // Enregistré dès l'appui, sans attendre le bouton Enregistrer.
                val toggle = { library.toggleTag(track, tag.id) }
                if (tag.id in assigned) TagChip(tag, icon = R.drawable.ic_check, onClick = toggle)
                else OutlinedChip(tag.name, onClick = toggle)
            }
            OutlinedChip(stringResource(R.string.new_tag), R.drawable.ic_plus) { creating = true }
        }
        MainButton(stringResource(R.string.save)) {
            onSave(title, artist, picked)
            onClose()
        }
        LinkAction(R.drawable.ic_trash, stringResource(R.string.delete_track)) { confirmDelete = true }
    }
    toCrop?.let { image ->
        CropDialog(image, onCancel = { toCrop = null }) { square ->
            toCrop = null
            scope.launch { picked = image.cropped(square) }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_track_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                val withCover = library.ownCover(track) != null
                Text(
                    stringResource(
                        if (withCover) R.string.delete_track_cover_text else R.string.delete_track_text, track.fileName,
                    ),
                )
            },
            confirmButton = {
                TextButton({ onDelete(); onClose() }) { Text(stringResource(R.string.delete), color = Palette.Danger) }
            },
            dismissButton = {
                TextButton({ confirmDelete = false }) { Text(stringResource(R.string.cancel), color = Palette.Ink) }
            },
            containerColor = Color.White,
        )
    }
    if (creating) {
        TagSheet(
            null, data,
            onSave = { tag ->
                library.putTag(tag)
                library.toggleTag(track, tag.id)
            },
            onDelete = {},
        ) { creating = false }
    }
}

private fun photoUri(context: Context): Uri {
    val file = File(context.cacheDir, "camera/photo.jpg").apply { parentFile?.mkdirs() }
    return FileProvider.getUriForFile(context, context.packageName + ".files", file)
}

/** Autorise explicitement l'appareil photo à écrire dans notre fichier. */
private object TakeCoverPhoto : TakePicture() {
    override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
        clipData = ClipData.newRawUri(null, input)
        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(player: PlayerViewModel, onClose: () -> Unit) {
    val queue by player.queue.collectAsStateWithLifecycle()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
        containerColor = Color.White,
    ) {
        Row(Modifier.padding(start = 18.dp, end = 6.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.queue), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconAction(R.drawable.ic_x, stringResource(R.string.close), onClose)
        }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            itemsIndexed(queue, key = { _, item -> item.id }) { index, item ->
                Column(Modifier.padding(horizontal = 18.dp)) {
                    if (index == 0) FieldLabel(stringResource(R.string.now_playing))
                    if (index == 1) FieldLabel(stringResource(R.string.up_next))
                }
                val playing = index == 0
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (playing) Palette.Green else Color.Transparent)
                        .clickable(enabled = !playing) { player.playFromQueue(item.id) }
                        .heightIn(min = 52.dp)
                        .padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        trackLabel(item.title, item.artist), Modifier.weight(1f),
                        color = if (playing) Palette.GreenInk else Palette.Ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (!playing) {
                        IconAction(
                            R.drawable.ic_x, stringResource(R.string.remove_from_queue),
                            { player.removeFromQueue(item.id) }, tint = Palette.Gray,
                        )
                    }
                }
                HorizontalDivider(color = Palette.Line)
            }
            if (queue.size == 1) item {
                Text(stringResource(R.string.queue_empty), Modifier.padding(18.dp), color = Palette.Gray)
            }
        }
    }
}

/** [tag] null = création. */
@Composable
private fun TagSheet(tag: Tag?, data: LibraryData, onSave: (Tag) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(tag?.name.orEmpty()) }
    var color by remember { mutableStateOf(tag?.color ?: TagColor.GREEN) }
    var confirmDelete by remember { mutableStateOf(false) }
    val taken = data.nameTaken(name, except = tag?.id)
    val result = Tag(tag?.id ?: data.nextTagId(), name.trim(), color)

    Sheet(stringResource(if (tag == null) R.string.new_tag else R.string.edit_tag), onClose) {
        FieldLabel(stringResource(R.string.name))
        InputField(name, { name = it })
        if (taken) FieldLabel(stringResource(R.string.tag_exists))
        FieldLabel(stringResource(R.string.color))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TagColor.entries.forEach { option ->
                val label = stringResource(option.label)
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .selectable(selected = option == color) { color = option }
                        .semantics { contentDescription = label }
                        .border(2.dp, if (option == color) Palette.Ink else Color.Transparent, CircleShape)
                        .padding(5.dp)
                        .background(option.background, CircleShape),
                )
            }
        }
        if (result.name.isNotEmpty()) {
            FieldLabel(stringResource(R.string.preview))
            TagChip(result)
        }
        MainButton(
            stringResource(if (tag == null) R.string.create_tag else R.string.save),
            enabled = result.name.isNotEmpty() && !taken,
        ) {
            onSave(result)
            onClose()
        }
        if (tag != null) {
            LinkAction(
                R.drawable.ic_trash,
                stringResource(if (confirmDelete) R.string.delete_tag_confirm else R.string.delete_tag),
            ) {
                if (confirmDelete) {
                    onDelete()
                    onClose()
                } else {
                    confirmDelete = true
                }
            }
        }
    }
}

/** "primary:Music/mp3" -> "/Music/mp3" */
private fun folderPath(tree: Uri): String = "/" + DocumentsContract.getTreeDocumentId(tree).substringAfter(':')
