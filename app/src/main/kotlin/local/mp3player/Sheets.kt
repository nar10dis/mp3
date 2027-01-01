package local.mp3player

import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
    onSave: (title: String, artist: String, tags: Set<Int>, cover: Bitmap?) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(track.title) }
    var artist by remember { mutableStateOf(track.artist.orEmpty()) }
    var chosen by remember { mutableStateOf(data.assigned[track.fileName].orEmpty()) }
    var picked by remember { mutableStateOf<Bitmap?>(null) }
    var creating by remember { mutableStateOf(false) }
    val editable = canEditInfo(track.fileName)

    val current by produceState<Bitmap?>(null, track) { value = loadCover(context, track.uri, track.cover) }
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                picked = readPickedImage(context, uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("EditSheet", "Image illisible : $uri", e)
                Toast.makeText(context, R.string.cover_error, Toast.LENGTH_LONG).show()
            }
        }
    }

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
                OutlinedChip(stringResource(R.string.choose_cover), R.drawable.ic_photo) { picker.launch(arrayOf("image/*")) }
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
                if (tag.id in chosen) TagChip(tag, icon = R.drawable.ic_check) { chosen = chosen - tag.id }
                else OutlinedChip(tag.name) { chosen = chosen + tag.id }
            }
            OutlinedChip(stringResource(R.string.new_tag), R.drawable.ic_plus) { creating = true }
        }
        MainButton(stringResource(R.string.save)) {
            onSave(title, artist, chosen, picked)
            onClose()
        }
    }
    if (creating) {
        TagSheet(
            null, data,
            onSave = { tag ->
                library.putTag(tag)
                chosen = chosen + tag.id
            },
            onDelete = {},
        ) { creating = false }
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
