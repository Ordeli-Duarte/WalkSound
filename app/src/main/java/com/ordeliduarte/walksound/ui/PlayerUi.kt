package com.ordeliduarte.walksound.ui

import android.widget.Toast
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.ImageUrls
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.player.PlayerViewModel

@Composable
fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    var dragX by remember { mutableFloatStateOf(0f) }
    // Enquanto toca, atualiza o progresso uma vez por segundo
    LaunchedEffect(vm.isPlaying) {
        while (vm.isPlaying) {
            vm.refreshPosition()
            delay(1000)
        }
    }
    if (!vm.hasMedia) return
    val progress = if (vm.durationMs > 0) (vm.positionMs.toFloat() / vm.durationMs).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(2.dp)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Deslizar para o lado pula de música (direita = anterior, esquerda = próxima)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragX = 0f },
                    onDragEnd = {
                        if (dragX > 120f) vm.previous() else if (dragX < -120f) vm.next()
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f }
                ) { _, amount -> dragX += amount }
            }
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = vm.artwork,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                vm.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                if (vm.buffering) stringResource(R.string.player_loading) else vm.artist.removeSuffix(" - Topic"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
            )
        }
        IconButton(onClick = vm::previous) {
            Icon(Icons.Default.SkipPrevious, contentDescription = stringResource(R.string.player_prev))
        }
        IconButton(onClick = vm::togglePlay) {
            Icon(
                if (vm.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = stringResource(if (vm.isPlaying) R.string.player_pause else R.string.player_play)
            )
        }
        IconButton(onClick = vm::next) {
            Icon(Icons.Default.SkipNext, contentDescription = stringResource(R.string.player_next))
        }
    }
    }
}

/**
 * Player em tela cheia. A tela rola: em cima ficam a capa e os controles; a letra fica
 * embaixo, como no Spotify. Tocar no nome do artista abre a página dele.
 */
@Composable
fun FullPlayer(vm: PlayerViewModel, onClose: () -> Unit, onOpenArtist: (String) -> Unit) {
    BackHandler(onBack = onClose)

    var speedMenu by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var lyricsExpanded by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val asciiCols = remember { AsciiPrefs.load(context) }
    var moreMenu by remember { mutableStateOf(false) }
    var menuPage by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    val saver = rememberPlayerSaver()
    val shareScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var addTarget by remember { mutableStateOf<Track?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }

    val duration = vm.durationMs.coerceAtLeast(1L).toFloat()
    val shown = (if (dragging) dragValue else vm.positionMs.toFloat()).coerceIn(0f, duration)
    val dim = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
    val accent = MaterialTheme.colorScheme.primary
    val isDownloaded = vm.currentId in vm.downloadedUrls
    val isDownloading = vm.currentId in vm.downloading
    val artistName = vm.artist.removeSuffix(" - Topic").trim()

    // A capa cabe na tela sem empurrar os controles para fora
    val config = LocalConfiguration.current
    val coverSize = minOf(config.screenWidthDp - 48, (config.screenHeightDp * 0.40f).toInt()).dp

    // Carrega a letra quando o player abre e quando a música muda
    LaunchedEffect(vm.currentId) { vm.loadLyrics() }

    // O Surface define a cor padrão dos ícones e textos (branco sobre o fundo escuro)
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.player_close))
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { shareSong(context, shareScope, vm.currentTrack()) }) {
                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.menu_share_song))
                }
                Box {
                    IconButton(onClick = { moreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.player_more))
                    }
                    DropdownMenu(
                        expanded = moreMenu,
                        onDismissRequest = { moreMenu = false; menuPage = 0 }
                    ) {
                        when (menuPage) {
                            0 -> {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.edit_song)) },
                                    onClick = { moreMenu = false; editing = true }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.cover_menu)) },
                                    trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                                    onClick = { menuPage = 1 }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.lyrics_menu)) },
                                    trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                                    onClick = { menuPage = 2 }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save_song)) },
                                    onClick = { moreMenu = false; saver.saveSong(context, vm) }
                                )
                            }
                            1 -> {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_back)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                                    onClick = { menuPage = 0 }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save_cover)) },
                                    onClick = { moreMenu = false; menuPage = 0; saver.saveCover(context, vm) }
                                )
                                AsciiPrefs.options.filter { it > 0 }.forEach { cols ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.save_cover_ascii, cols)) },
                                        onClick = { moreMenu = false; menuPage = 0; saver.saveAscii(context, vm, cols) }
                                    )
                                }
                            }
                            else -> {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_back)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                                    onClick = { menuPage = 0 }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.lyrics_copy)) },
                                    onClick = {
                                        moreMenu = false; menuPage = 0
                                        val text = lyricsText(vm)
                                        if (text == null) {
                                            Toast.makeText(context, R.string.lyrics_none, Toast.LENGTH_SHORT).show()
                                        } else {
                                            clipboard.setText(AnnotatedString(text))
                                            Toast.makeText(context, R.string.lyrics_copied, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save_lyrics_txt)) },
                                    onClick = {
                                        moreMenu = false; menuPage = 0
                                        if (!saver.saveLyricsText(context, vm)) {
                                            Toast.makeText(context, R.string.lyrics_none, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save_lyrics_image)) },
                                    onClick = {
                                        moreMenu = false; menuPage = 0
                                        if (!saver.saveLyricsImage(context, vm)) {
                                            Toast.makeText(context, R.string.lyrics_none, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
            if (editing) AudioEditorScreen(vm) { editing = false }
            Spacer(Modifier.height(8.dp))

            // Capa em alta qualidade, ou desenhada em ASCII
            if (asciiCols > 0) {
                AsciiCover(
                    model = ImageUrls.large(vm.artwork),
                    cols = asciiCols,
                    modifier = Modifier.size(coverSize).clip(RoundedCornerShape(16.dp))
                )
            } else {
                AsyncImage(
                    model = ImageUrls.large(vm.artwork),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(coverSize)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }
            Spacer(Modifier.height(8.dp))
            Spacer(Modifier.height(20.dp))

            Text(
                vm.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (vm.buffering) {
                Text(stringResource(R.string.player_loading), style = MaterialTheme.typography.bodyLarge, color = dim)
            } else {
                Text(
                    artistName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = artistName.isNotEmpty()) { onOpenArtist(artistName) }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Spacer(Modifier.height(8.dp))

            Slider(
                value = shown,
                onValueChange = {
                    dragging = true
                    dragValue = it
                },
                onValueChangeFinished = {
                    vm.seekTo(dragValue.toLong())
                    dragging = false
                },
                valueRange = 0f..duration
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(shown.toLong()), style = MaterialTheme.typography.bodySmall, color = dim)
                Text(formatTime(duration.toLong()), style = MaterialTheme.typography.bodySmall, color = dim)
            }
            Spacer(Modifier.height(8.dp))

            // Controles principais
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = vm::toggleShuffle) {
                    Icon(
                        Icons.Default.Shuffle,
                        contentDescription = stringResource(R.string.player_shuffle),
                        tint = if (vm.shuffle) accent else dim
                    )
                }
                IconButton(onClick = vm::previous) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = stringResource(R.string.player_prev), modifier = Modifier.size(36.dp))
                }
                FilledIconButton(onClick = vm::togglePlay, modifier = Modifier.size(72.dp)) {
                    Icon(
                        if (vm.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(if (vm.isPlaying) R.string.player_pause else R.string.player_play),
                        modifier = Modifier.size(40.dp)
                    )
                }
                IconButton(onClick = vm::next) {
                    Icon(Icons.Default.SkipNext, contentDescription = stringResource(R.string.player_next), modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = vm::cycleRepeat) {
                    Icon(
                        if (vm.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = stringResource(R.string.player_repeat),
                        tint = if (vm.repeatMode == Player.REPEAT_MODE_OFF) dim else accent
                    )
                }
            }

            // Funções dedicadas: velocidade, playlist e download
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    TextButton(onClick = { speedMenu = true }) {
                        Icon(
                            Icons.Default.Speed,
                            contentDescription = stringResource(R.string.player_speed),
                            tint = if (vm.speed == 1f) dim else accent
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(speedLabel(vm.speed), color = if (vm.speed == 1f) dim else accent)
                    }
                    DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                        SPEEDS.forEach { value ->
                            DropdownMenuItem(
                                text = { Text(speedLabel(value)) },
                                onClick = {
                                    vm.changeSpeed(value)
                                    speedMenu = false
                                }
                            )
                        }
                    }
                }

                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(R.string.queue_title), tint = dim)
                }

                IconButton(onClick = { if (vm.currentId.isNotEmpty()) addTarget = vm.currentTrack() }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.playlist_add), tint = dim)
                }

                IconButton(onClick = vm::toggleDownloadCurrent, enabled = !isDownloading) {
                    when {
                        isDownloading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        isDownloaded -> Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = stringResource(R.string.player_downloaded),
                            tint = accent
                        )
                        else -> Icon(
                            Icons.Default.Download,
                            contentDescription = stringResource(R.string.player_download),
                            tint = dim
                        )
                    }
                }
            }

            vm.playbackError?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.play_error, it),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }

            // Letra, embaixo: role a tela para ler
            Spacer(Modifier.height(24.dp))
            LyricsCard(
                vm = vm,
                expanded = lyricsExpanded,
                onExpandedChange = { lyricsExpanded = it },
                scrollState = scrollState,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(32.dp))
        }
    }

    AddToPlaylistDialog(vm, addTarget) { addTarget = null }
    if (showQueue) QueueDialog(vm) { showQueue = false }
}

/** Fila de reprodução: toque numa música para pular para ela; setas movem e o X tira da fila. */
@Composable
private fun QueueDialog(vm: PlayerViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.queue_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = dialogMaxHeight())) {
                itemsIndexed(vm.queue) { index, track ->
                    val current = index == vm.queueIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                vm.jumpTo(index)
                                onDismiss()
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                track.artist.removeSuffix(" - Topic"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        if (index > 0) {
                            IconButton(onClick = { vm.moveInQueue(index, index - 1) }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Default.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.queue_move_up),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (index < vm.queue.size - 1) {
                            IconButton(onClick = { vm.moveInQueue(index, index + 1) }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.queue_move_down),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = { vm.removeFromQueue(index) }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.queue_remove),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.player_close)) }
        }
    )
}

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun speedLabel(value: Float): String =
    (if (value % 1f == 0f) value.toInt().toString() else value.toString()) + "×"
