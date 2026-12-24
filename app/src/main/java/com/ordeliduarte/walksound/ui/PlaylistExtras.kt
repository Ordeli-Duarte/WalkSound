package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Person
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.chat.ChatMedia
import com.ordeliduarte.walksound.chat.ChatViewModel
import com.ordeliduarte.walksound.data.Playlist
import com.ordeliduarte.walksound.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Capas escolhidas pela pessoa para as playlists. */
object PlaylistCovers {
    var version by mutableIntStateOf(0)
        private set

    private fun file(context: Context, id: String) = File(File(context.filesDir, "playlist_covers").apply { mkdirs() }, "$id.jpg")

    /** Endereço da capa escolhida, ou null se a playlist usa a capa da primeira música. */
    fun uri(context: Context, id: String): String? {
        version // observa mudanças
        return file(context, id).takeIf { it.exists() }?.let { Uri.fromFile(it).toString() }
    }

    fun remove(context: Context, id: String) {
        file(context, id).delete()
        version++
    }

    suspend fun save(context: Context, id: String, source: Uri): Boolean {
        val saved = withContext(Dispatchers.IO) {
            ChatMedia.compress(context, source, 720, 150_000)?.also { file(context, id).writeBytes(it) } != null
        }
        if (saved) version++
        return saved
    }

    /** Usa a capa de uma música da playlist. */
    suspend fun saveFromUrl(context: Context, id: String, url: String) {
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(720).build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return
        val bitmap = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return
        withContext(Dispatchers.IO) {
            file(context, id).outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
        }
        version++
    }
}

/** Galeria, câmera ou a capa de uma música da própria playlist. */
@Composable
fun CoverDialog(playlist: Playlist, visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fromSong by remember { mutableStateOf(false) }
    val cameraFile = remember { File(File(context.cacheDir, "camera").apply { mkdirs() }, "cover.jpg") }
    val cameraUri = remember { FileProvider.getUriForFile(context, context.packageName + ".fileprovider", cameraFile) }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { PlaylistCovers.save(context, playlist.id, uri) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) scope.launch { PlaylistCovers.save(context, playlist.id, Uri.fromFile(cameraFile)) }
    }

    if (!visible) return
    AlertDialog(
        onDismissRequest = {
            fromSong = false
            onDismiss()
        },
        title = { Text(stringResource(R.string.cover_change)) },
        text = {
            if (fromSong) {
                LazyColumn(Modifier.heightIn(max = dialogMaxHeight())) {
                    items(playlist.tracks.filter { it.thumbnail != null }) { track: Track ->
                        Text(
                            track.title,
                            modifier = Modifier.fillMaxWidth().clickable {
                                val url = track.thumbnail ?: return@clickable
                                scope.launch {
                                    PlaylistCovers.saveFromUrl(context, playlist.id, url)
                                    fromSong = false
                                    onDismiss()
                                }
                            }.padding(vertical = 10.dp)
                        )
                    }
                }
            } else {
                Column {
                    TextButton(onClick = {
                        onDismiss()
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(stringResource(R.string.cover_gallery)) }
                    TextButton(onClick = {
                        onDismiss()
                        try {
                            camera.launch(cameraUri)
                        } catch (e: Exception) {
                            Toast.makeText(context, R.string.chat_error, Toast.LENGTH_SHORT).show()
                        }
                    }) { Text(stringResource(R.string.cover_camera)) }
                    TextButton(onClick = { fromSong = true }) { Text(stringResource(R.string.cover_song)) }
                    TextButton(onClick = {
                        PlaylistCovers.remove(context, playlist.id)
                        onDismiss()
                    }) { Text(stringResource(R.string.cover_remove)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Envia a playlist para um dos contatos aceitos. */
@Composable
fun SharePlaylistDialog(chat: ChatViewModel, playlist: Playlist, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val contacts = chat.chats.filter { !it.isPending }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_playlist)) },
        text = {
            Column {
                if (contacts.isEmpty()) Text(stringResource(R.string.share_no_contacts))
                LazyColumn(Modifier.heightIn(max = dialogMaxHeight())) {
                    items(contacts, key = { it.chatId }) { contact ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                chat.sharePlaylistTo(contact, playlist) { ok ->
                                    Toast.makeText(context, if (ok) R.string.share_sent else R.string.chat_error, Toast.LENGTH_SHORT).show()
                                }
                                onDismiss()
                            }.padding(vertical = 12.dp)
                        ) { Text(chat.displayName(contact.otherId)) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Minha foto de perfil (ou um ícone, se ainda não escolhi). */
@Composable
fun MyAvatar(size: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val file = remember { File(context.filesDir, "profile.jpg").takeIf { it.exists() } }
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        if (file != null) {
            coil.compose.AsyncImage(model = file, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Person, contentDescription = null, modifier = Modifier.size(size * 0.7f))
        }
    }
}
