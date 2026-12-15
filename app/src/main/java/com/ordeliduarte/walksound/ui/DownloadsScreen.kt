package com.ordeliduarte.walksound.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.AppStorage
import com.ordeliduarte.walksound.data.StorageStats
import com.ordeliduarte.walksound.player.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val MusicColor = Color(0xFF6C5CE7)
private val CoversColor = Color(0xFF1FB86B)
private val LyricsColor = Color(0xFFF2B705)
private val CacheColor = Color(0xFF90A4AE)

@Composable
fun DownloadsPage(vm: PlayerViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var confirmRemoveAll by remember { mutableStateOf(false) }

    val stats by produceState<StorageStats?>(null, vm.downloads, refresh) {
        value = withContext(Dispatchers.IO) { AppStorage.stats(context) }
    }
    val done = remember(vm.downloads) { vm.downloads.filter { it.isDone } }
    val failed = remember(vm.downloads) { vm.downloads.filter { !it.isDone } }
    val recommended = remember(vm.plays, vm.downloadedUrls) {
        vm.plays
            .filter { it.url !in vm.downloadedUrls && it.count > 0 }
            .sortedByDescending { it.count }
            .take(5)
    }

    fun fmtSize(bytes: Long): String = Formatter.formatShortFileSize(context, bytes)

    PageFrame(stringResource(R.string.settings_downloads), onBack) {

        // ---------- Armazenamento ----------
        SettingsCard {
            Text(stringResource(R.string.storage_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            val s = stats
            if (s == null) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                StorageBar(
                    listOf(
                        s.music to MusicColor,
                        s.covers to CoversColor,
                        s.lyrics to LyricsColor,
                        s.cache to CacheColor
                    )
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.storage_total_fmt, fmtSize(s.appTotal), fmtSize(s.free)),
                    style = MaterialTheme.typography.bodySmall,
                    color = dim()
                )
                Spacer(Modifier.height(8.dp))
                LegendRow(MusicColor, stringResource(R.string.storage_music), fmtSize(s.music))
                LegendRow(CoversColor, stringResource(R.string.storage_covers), fmtSize(s.covers))
                LegendRow(LyricsColor, stringResource(R.string.storage_lyrics), fmtSize(s.lyrics))
                LegendRow(CacheColor, stringResource(R.string.storage_cache), fmtSize(s.cache))
            }
        }

        // ---------- Downloads ----------
        SettingsCard {
            Text(stringResource(R.string.dl_section), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            InfoRow(
                stringResource(R.string.dl_downloaded),
                stringResource(R.string.dl_downloaded_info, done.size, fmtSize(done.sumOf { it.size }))
            )
            InfoRow(stringResource(R.string.dl_source), "YouTube Music")

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // Falhas (inclusive de músicas que você salvou mas ainda não baixaram)
            Text(stringResource(R.string.dl_failed), fontWeight = FontWeight.SemiBold)
            if (failed.isEmpty()) {
                Text(stringResource(R.string.dl_failed_empty), style = MaterialTheme.typography.bodySmall, color = dim())
            } else {
                failed.forEach { item ->
                    SongLine(
                        cover = item.thumbnail,
                        title = item.title,
                        subtitle = item.artist,
                        busy = item.url in vm.downloading,
                        action = stringResource(R.string.dl_retry),
                        playing = item.url == vm.currentId,
                        onRemove = { vm.removeDownload(item.url) }
                    ) { vm.download(item.toTrack()) }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            // Recomendados
            Text(stringResource(R.string.dl_recommended), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.dl_recommended_desc), style = MaterialTheme.typography.bodySmall, color = dim())
            if (recommended.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.dl_recommended_empty), style = MaterialTheme.typography.bodySmall, color = dim())
            } else {
                recommended.forEach { stat ->
                    SongLine(
                        cover = stat.thumbnail,
                        title = stat.title,
                        subtitle = stat.artist,
                        busy = stat.url in vm.downloading,
                        action = stringResource(R.string.menu_download),
                        playing = stat.url == vm.currentId
                    ) { vm.download(stat.toTrack()) }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            OutlinedButton(
                onClick = { confirmRemoveAll = true },
                enabled = vm.downloads.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.dl_remove_all)) }
        }

        // ---------- Limpeza ----------
        SettingsCard {
            Text(stringResource(R.string.clean_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.clean_cache_desc), style = MaterialTheme.typography.bodySmall, color = dim())
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { AppStorage.clearCache(context) }
                        refresh++
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                val cache = stats?.cache
                Text(
                    stringResource(R.string.clean_cache) + if (cache != null) " (${fmtSize(cache)})" else ""
                )
            }
        }
    }

    if (confirmRemoveAll) {
        AlertDialog(
            onDismissRequest = { confirmRemoveAll = false },
            title = { Text(stringResource(R.string.dl_remove_all_title)) },
            text = { Text(stringResource(R.string.dl_remove_all_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemoveAll = false
                    scope.launch {
                        withContext(Dispatchers.IO) { vm.removeAllDownloads() }
                        refresh++
                    }
                }) { Text(stringResource(R.string.dl_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveAll = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

/** Barra de uso colorida: uma cor para cada tipo de dado. */
@Composable
private fun StorageBar(segments: List<Pair<Long, Color>>) {
    val total = segments.sumOf { it.first }
    Row(
        Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (total > 0) {
            segments.filter { it.first > 0 }.forEach { (bytes, color) ->
                Box(
                    Modifier
                        .weight(bytes.toFloat())
                        .fillMaxHeight()
                        .background(color)
                )
            }
        }
    }
}

@Composable
private fun LegendRow(color: Color, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(label, modifier = Modifier.weight(1f))
        Text(value, color = dim())
    }
}

@Composable
private fun SongLine(
    cover: String?,
    title: String,
    subtitle: String,
    busy: Boolean,
    action: String,
    playing: Boolean,
    onRemove: (() -> Unit)? = null,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        AsyncImage(
            model = cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (playing) MaterialTheme.colorScheme.primary else Color.Unspecified
            )
            Text(
                subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = dim()
            )
        }
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            TextButton(onClick = onAction) { Text(action) }
        }
        if (onRemove != null && !busy) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cover_remove_item))
            }
        }
    }
}
