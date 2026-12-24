package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import com.ordeliduarte.walksound.data.Track
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.player.PlayerViewModel

/** Biblioteca: "Músicas baixadas" e as suas playlists. O botão + cria uma playlist nova. */
@Composable
fun LibraryScreen(
    vm: PlayerViewModel,
    onOpenPlaylist: (String) -> Unit,
    onOpenDownloaded: () -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val sort = PlaylistSort.from(vm.librarySort)
    // Cada playlist vira uma "faixa" só para reaproveitar a ordenação e o arrastar
    val rows = remember(vm.playlists, sort, vm.libraryOrder, vm.plays) {
        val lastPlayed = vm.plays.associate { it.url to it.lastPlayed }
        val position = vm.libraryOrder.withIndex().associate { it.value to it.index }
        val base = vm.playlists.sortedBy { position[it.id] ?: -1 }
        val sorted = when (sort) {
            PlaylistSort.Custom -> base
            PlaylistSort.Az -> java.text.Collator.getInstance().let { c -> base.sortedWith { a, b -> c.compare(a.name, b.name) } }
            PlaylistSort.Newest -> base.sortedByDescending { it.createdAt }
            PlaylistSort.Oldest -> base.sortedBy { it.createdAt }
            PlaylistSort.Played -> base.sortedByDescending { p -> p.tracks.maxOfOrNull { lastPlayed[it.url] ?: 0L } ?: 0L }
        }
        sorted.map { Track(it.id, it.name, "", 0L, it.tracks.firstOrNull()?.thumbnail) }
    }
    val canDrag = editing && sort == PlaylistSort.Custom
    val reorder = rememberReorderState(rows)
    val shown = if (canDrag) reorder.order else rows
    val listState = rememberLazyListState()
    val downloadedCount = remember(vm.downloads) { vm.downloads.count { it.isDone } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.tab_library),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            SortButton(sort) {
                editing = false
                vm.updateLibrarySort(it.key)
            }
            IconButton(onClick = { creating = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.lib_new_playlist))
            }
        }

        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                LibraryRow(
                    cover = null,
                    fallback = Icons.Default.Download,
                    title = stringResource(R.string.dl_downloaded),
                    subtitle = songsCountText(downloadedCount),
                    onClick = onOpenDownloaded
                )
            }
            if (sort == PlaylistSort.Custom && rows.size > 1) {
                item {
                    OrderEditBar(
                        editing = editing,
                        onEdit = { editing = true },
                        onSave = {
                            vm.reorderLibrary(reorder.order.map { it.url })
                            editing = false
                        },
                        onCancel = {
                            reorder.order = rows
                            editing = false
                        }
                    )
                }
            }
            items(shown, key = { it.url }) { entry ->
                val playlist = vm.playlists.firstOrNull { it.id == entry.url } ?: return@items
                LibraryRow(
                    cover = PlaylistCovers.uri(context, playlist.id) ?: playlist.tracks.firstOrNull()?.thumbnail,
                    fallback = Icons.Default.MusicNote,
                    title = playlist.name,
                    subtitle = songsCountText(playlist.tracks.size),
                    playing = vm.hasMedia && vm.playingPlaylistId == playlist.id,
                    onClick = { onOpenPlaylist(playlist.id) },
                    modifier = draggedModifier(reorder, entry.url),
                    dragHandle = if (canDrag) {
                        { DragHandle(entry.url, reorder, listState) {} }
                    } else null
                )
            }
            if (vm.playlists.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.lib_no_playlists),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }

    if (creating) {
        NameDialog(
            title = stringResource(R.string.lib_new_playlist),
            confirmLabel = stringResource(R.string.playlist_create),
            initial = "",
            onConfirm = { name ->
                vm.createPlaylist(name)
                creating = false
            },
            onDismiss = { creating = false }
        )
    }
}

@Composable
fun LibraryRow(
    cover: String?,
    fallback: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandle: (@Composable () -> Unit)? = null,
    /** É a playlist que está tocando: nome, ícone e capa ficam em destaque. */
    playing: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (playing) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (cover != null) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(fallback, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    Icon(
                        Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (playing) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (playing) MaterialTheme.colorScheme.primary else Color.Unspecified
                )
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
        dragHandle?.invoke()
    }
}
