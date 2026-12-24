package com.ordeliduarte.walksound.ui

import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import com.ordeliduarte.walksound.data.containsSong
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.player.PlayerViewModel

/** Pede um nome (criar ou renomear playlist). */
@Composable
fun NameDialog(
    title: String,
    confirmLabel: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    hint: String = stringResource(R.string.playlist_name_hint)
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(60) },
                singleLine = true,
                placeholder = { Text(hint) }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                enabled = text.isNotBlank()
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Escolhe a playlist onde a música será adicionada, ou cria uma nova. */
@Composable
fun AddToPlaylistDialog(vm: PlayerViewModel, track: Track?, onDismiss: () -> Unit) {
    if (track == null) return

    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog(
            title = stringResource(R.string.lib_new_playlist),
            confirmLabel = stringResource(R.string.playlist_create),
            initial = "",
            onConfirm = { name ->
                vm.createPlaylist(name, track)
                onDismiss()
            },
            onDismiss = onDismiss
        )
        return
    }

    PlaylistPickerScreen(
        vm = vm,
        title = stringResource(R.string.add_to_playlist_title),
        playlists = vm.playlists,
        onPick = { playlist ->
            vm.addToPlaylist(playlist.id, track)
            onDismiss()
        },
        onDismiss = onDismiss,
        onNew = { creating = true },
        disabled = vm.playlists.filter { it.tracks.containsSong(track.url) }.map { it.id }.toSet()
    )
}
