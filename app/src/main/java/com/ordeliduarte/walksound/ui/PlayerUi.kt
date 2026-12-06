package com.ordeliduarte.walksound.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.player.PlayerViewModel

@Composable
fun MiniPlayer(vm: PlayerViewModel, onOpen: () -> Unit) {
    if (!vm.hasMedia) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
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
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                if (vm.buffering) stringResource(R.string.player_loading) else vm.artist,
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

@Composable
fun FullPlayer(vm: PlayerViewModel, onClose: () -> Unit) {
    BackHandler(onBack = onClose)

    var showLyrics by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = vm.durationMs.coerceAtLeast(1L).toFloat()
    val shown = (if (dragging) dragValue else vm.positionMs.toFloat()).coerceIn(0f, duration)
    val dim = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
    val accent = MaterialTheme.colorScheme.primary
    val isDownloaded = vm.currentId in vm.downloadedUrls
    val isDownloading = vm.currentId in vm.downloading

    // Carrega a letra quando o painel está aberto e a música muda
    LaunchedEffect(vm.currentId, showLyrics) {
        if (showLyrics) vm.loadLyrics()
    }

    // O Surface define a cor padrão dos ícones e textos (branco sobre o fundo escuro).
    // Sem ele, os ícones sem cor própria ficavam pretos sobre o fundo preto.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth()) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.player_close))
                }
            }

            // A capa ocupa o espaço que sobrar, para os controles nunca saírem da tela
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (showLyrics) {
                    LyricsPanel(vm, Modifier.fillMaxSize())
                } else {
                    AsyncImage(
                        model = vm.artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
            }

            Text(
                vm.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                if (vm.buffering) stringResource(R.string.player_loading) else vm.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(
                        Icons.Default.MusicNote,
                        contentDescription = stringResource(R.string.player_lyrics),
                        tint = if (showLyrics) accent else dim
                    )
                }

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
            Spacer(Modifier.height(8.dp))
        }
    }
}

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun speedLabel(value: Float): String =
    (if (value % 1f == 0f) value.toInt().toString() else value.toString()) + "×"
