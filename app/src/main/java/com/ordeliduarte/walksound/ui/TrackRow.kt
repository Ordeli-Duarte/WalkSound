package com.ordeliduarte.walksound.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.player.PlayerViewModel

/** Uma ação do menu de três pontinhos de uma música. */
data class RowAction(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** Ações padrão de uma música: baixar / remover download e adicionar a uma playlist (+ extras da tela). */
@Composable
fun trackActions(
    vm: PlayerViewModel,
    track: Track,
    onAddToPlaylist: (Track) -> Unit,
    extra: List<RowAction> = emptyList()
): List<RowAction> {
    val downloaded = track.url in vm.downloadedUrls
    val busy = track.url in vm.downloading
    val downloadLabel = stringResource(
        when {
            busy -> R.string.dl_downloading
            downloaded -> R.string.menu_remove_download
            else -> R.string.menu_download
        }
    )
    val addLabel = stringResource(R.string.playlist_add)
    val shareLabel = stringResource(R.string.menu_share_song)
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return listOf(
        RowAction(downloadLabel, enabled = !busy) {
            if (downloaded) vm.removeDownload(track.url) else vm.download(track)
        },
        RowAction(addLabel) { onAddToPlaylist(track) },
        RowAction(shareLabel) { shareSong(context, scope, track) }
    ) + extra
}

/**
 * Linha de música: capa, título (com o pontinho de "disponível offline"), artista e um
 * único menu de três pontinhos com as ações.
 */
@Composable
fun TrackRow(
    track: Track,
    downloaded: Boolean,
    downloading: Boolean,
    showDuration: Boolean,
    actions: List<RowAction>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** É a música em reprodução: o nome fica destacado na cor escolhida. */
    playing: Boolean = false,
    dragHandle: (@Composable () -> Unit)? = null,
    /** Linha extra embaixo do artista (por exemplo, quem adicionou a música). */
    note: String? = null,
    /** Pequeno selo antes do menu (por exemplo, a foto de quem adicionou). */
    badge: (@Composable () -> Unit)? = null
) {
    var menu by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        AsyncImage(
            model = track.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    downloading -> {
                        CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    downloaded -> {
                        OfflineDot()
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Text(
                    track.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (playing) MaterialTheme.colorScheme.primary else Color.Unspecified,
                    fontWeight = if (playing) FontWeight.Bold else null
                )
            }
            Text(
                track.artist.removeSuffix(" - Topic"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
            if (note != null) {
                Text(
                    note,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        badge?.invoke()
        if (showDuration && track.durationSec > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                formatTime(track.durationSec * 1000),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
        dragHandle?.invoke()
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                actions.forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.label) },
                        enabled = action.enabled,
                        onClick = {
                            menu = false
                            action.onClick()
                        }
                    )
                }
            }
        }
    }
}
