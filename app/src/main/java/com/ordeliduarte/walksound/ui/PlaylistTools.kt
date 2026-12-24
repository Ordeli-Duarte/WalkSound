package com.ordeliduarte.walksound.ui

import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ordeliduarte.walksound.data.songKey
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.player.PlayerViewModel
import kotlinx.coroutines.launch

enum class PlaylistSort(val key: String, @StringRes val label: Int) {
    Custom("custom", R.string.sort_custom),
    Az("az", R.string.sort_az),
    Newest("newest", R.string.sort_newest),
    Oldest("oldest", R.string.sort_oldest),
    Played("played", R.string.sort_played);

    companion object {
        fun from(key: String) = entries.firstOrNull { it.key == key } ?: Custom
    }
}

fun sortTracks(
    tracks: List<Track>,
    sort: PlaylistSort,
    addedAt: Map<String, Long>,
    lastPlayed: Map<String, Long>
): List<Track> = when (sort) {
    PlaylistSort.Custom -> tracks
    PlaylistSort.Az -> {
        // Ordem alfabética que respeita acentos
        val collator = java.text.Collator.getInstance()
        tracks.sortedWith { a, b -> collator.compare(a.title, b.title) }
    }
    PlaylistSort.Newest -> tracks.sortedByDescending { addedAt[it.url] ?: 0L }
    PlaylistSort.Oldest -> tracks.sortedBy { addedAt[it.url] ?: 0L }
    PlaylistSort.Played -> tracks.sortedByDescending { lastPlayed[it.url] ?: 0L }
}

fun List<Track>.matching(query: String): List<Track> {
    val q = query.trim()
    return if (q.isEmpty()) this
    else filter { it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true) }
}

/** Caixa de pesquisa e botão de ordenação. */
@Composable
fun PlaylistToolbar(query: String, onQuery: (String) -> Unit, sort: PlaylistSort, onSort: (PlaylistSort) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SongSearchField(query, onQuery, Modifier.weight(1f))
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.sort_title))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                PlaylistSort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(option.label),
                                color = if (option == sort) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            menu = false
                            onSort(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SongSearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        modifier = modifier,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.playlist_search)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                }
            }
        }
    )
}

/** Arrastar músicas pela alça para mudar a ordem. */
class ReorderState(initial: List<Track>) {
    var order by mutableStateOf(initial)
    var draggingUrl by mutableStateOf<String?>(null)
    var offset by mutableFloatStateOf(0f)
}

@Composable
fun rememberReorderState(tracks: List<Track>): ReorderState = remember(tracks) { ReorderState(tracks) }

@Composable
fun DragHandle(url: String, state: ReorderState, list: LazyListState, onDrop: (List<String>) -> Unit) {
    val scope = rememberCoroutineScope()
    val currentState by rememberUpdatedState(state)
    val drop by rememberUpdatedState(onDrop)

    fun finish() {
        currentState.draggingUrl = null
        currentState.offset = 0f
        drop(currentState.order.map { it.url })
    }

    Icon(
        Icons.Default.DragHandle,
        contentDescription = stringResource(R.string.sort_drag),
        modifier = Modifier
            .pointerInput(url) {
                detectDragGestures(
                    onDragStart = {
                        currentState.draggingUrl = url
                        currentState.offset = 0f
                    },
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                    onDrag = { change, amount ->
                        change.consume()
                        val s = currentState
                        s.offset += amount.y
                        val info = list.layoutInfo
                        val me = info.visibleItemsInfo.firstOrNull { it.key == url }
                        if (me != null) {
                            val center = me.offset + me.size / 2 + s.offset.toInt()
                            val target = info.visibleItemsInfo.firstOrNull {
                                it.key != url && center in it.offset..(it.offset + it.size) &&
                                    s.order.any { t -> t.url == it.key }
                            }
                            if (target != null) {
                                val from = s.order.indexOfFirst { it.url == url }
                                val to = s.order.indexOfFirst { it.url == target.key }
                                if (from >= 0 && to >= 0) {
                                    val first = list.firstVisibleItemIndex
                                    val firstOffset = list.firstVisibleItemScrollOffset
                                    s.order = s.order.toMutableList().apply { add(to, removeAt(from)) }
                                    s.offset -= (target.offset - me.offset)
                                    // Impede a lista de "pular" junto com o primeiro item
                                    if (me.index == first || target.index == first) {
                                        scope.launch { list.scrollToItem(first, firstOffset) }
                                    }
                                }
                            }
                            // Rola a lista quando chega perto das bordas
                            val step = when {
                                center > info.viewportEndOffset - me.size && amount.y > 0 -> me.size / 4f
                                center < info.viewportStartOffset + me.size && amount.y < 0 -> -me.size / 4f
                                else -> 0f
                            }
                            if (step != 0f) scope.launch { s.offset += list.scrollBy(step) }
                        }
                    }
                )
            }
            .padding(12.dp)
    )
}

/** Escolhe músicas baixadas para colocar na playlist. */
@Composable
fun AddDownloadedDialog(vm: PlayerViewModel, existing: List<Track>, onAdd: (List<Track>) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    val inPlaylist = remember(existing) { existing.map { songKey(it.url) }.toSet() }
    val available = remember(vm.downloads, inPlaylist) {
        vm.downloads.filter { it.isDone && songKey(it.url) !in inPlaylist }.sortedByDescending { it.addedAt }.map { it.toTrack() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.playlist_add_songs)) },
        text = {
            Column {
                SongSearchField(query, { query = it }, Modifier.fillMaxWidth())
                if (available.isEmpty()) {
                    Text(stringResource(R.string.playlist_no_downloads), modifier = Modifier.padding(top = 16.dp))
                }
                LazyColumn(Modifier.heightIn(max = dialogMaxHeight())) {
                    items(available.matching(query), key = { it.url }) { track ->
                        val checked = track.url in chosen
                        val toggle = { chosen = if (checked) chosen - track.url else chosen + track.url }
                        Row(
                            Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { toggle() })
                            Column {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    track.artist.removeSuffix(" - Topic"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(available.filter { it.url in chosen }) },
                enabled = chosen.isNotEmpty()
            ) { Text(stringResource(R.string.playlist_add_selected)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** A ordem só muda depois de tocar em "Editar ordem", para não arrastar sem querer. */
@Composable
fun OrderEditBar(editing: Boolean, onEdit: () -> Unit, onSave: () -> Unit, onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        if (editing) {
            TextButton(onClick = onSave) { Text(stringResource(R.string.order_save)) }
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        } else {
            TextButton(onClick = onEdit) { Text(stringResource(R.string.order_edit)) }
        }
    }
}

private val fileDurations = java.util.concurrent.ConcurrentHashMap<String, Long>()

private fun readSeconds(path: String): Long = fileDurations[path] ?: run {
    val retriever = android.media.MediaMetadataRetriever()
    val seconds = try {
        retriever.setDataSource(path)
        (retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000
    } catch (e: Exception) {
        0L
    } finally {
        retriever.release()
    }
    if (seconds > 0) fileDurations[path] = seconds
    seconds
}

/** Tempo total das músicas ("3 h 25 min"), ou null enquanto não se sabe. */
@Composable
fun totalDurationText(vm: PlayerViewModel, tracks: List<Track>): String? {
    val total by produceState(0L, tracks, vm.downloads) {
        value = withContext(Dispatchers.IO) {
            val files = vm.downloads.filter { it.isDone }.associate { songKey(it.url) to it.file }
            // Músicas sem duração salva (vindas das baixadas) são lidas do próprio arquivo
            tracks.sumOf { track ->
                if (track.durationSec > 0) track.durationSec
                else files[songKey(track.url)]?.let { readSeconds(it) } ?: 0L
            }
        }
    }
    if (total <= 0) return null
    val minutes = maxOf(total / 60, 1L).toInt()
    return if (minutes >= 60) stringResource(R.string.duration_hours, minutes / 60, minutes % 60)
    else stringResource(R.string.duration_minutes, minutes)
}

/** Só o botão de ordenar (para a Biblioteca). */
@Composable
fun SortButton(sort: PlaylistSort, onSort: (PlaylistSort) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.sort_title))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            PlaylistSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(option.label),
                            color = if (option == sort) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        menu = false
                        onSort(option)
                    }
                )
            }
        }
    }
}
