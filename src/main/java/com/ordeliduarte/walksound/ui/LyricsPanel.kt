package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.player.PlayerViewModel

/**
 * Letra da música, num cartão embaixo do player (como no Spotify). Começa pequeno, mostrando
 * o trecho atual; ao tocar, abre inteiro e a tela acompanha a linha destacada, centralizando-a.
 * Na letra aberta, tocar numa linha pula para ela.
 * O botão no fim salva a letra como arquivo .txt, numa pasta que você escolher.
 */
@Composable
fun LyricsCard(
    vm: PlayerViewModel,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier
) {
    val lyrics = vm.lyrics
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    val context = LocalContext.current
    val savedMessage = stringResource(R.string.lyrics_saved)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val current = vm.lyrics
        if (uri != null && current != null) {
            val artist = vm.artist.removeSuffix(" - Topic")
            val body = buildString {
                append(vm.title)
                if (artist.isNotBlank()) append(" — ").append(artist)
                append("\n\n")
                append(current.plain ?: current.synced.joinToString("\n") { it.text })
            }
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray()) }
                Toast.makeText(context, savedMessage, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                // sem permissão ou espaço: nada a fazer
            }
        }
    }

    val synced = lyrics?.synced.orEmpty()
    val currentLine = synced.indexOfLast { it.timeMs <= vm.positionMs }
    val lines = remember(lyrics) { HashMap<Int, LayoutCoordinates>() }
    val screenHeight = LocalView.current.height

    // Só com a letra aberta: a cada linha nova, leva a linha atual para o meio da tela
    LaunchedEffect(expanded, currentLine, lyrics) {
        if (!expanded || synced.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        val line = lines[currentLine.coerceAtLeast(0)] ?: return@LaunchedEffect
        if (line.isAttached) {
            val center = line.positionInRoot().y + line.size.height / 2f
            scrollState.animateScrollBy(center - screenHeight / 2f)
        }
    }

    Surface(
        modifier = if (!expanded && lyrics != null) {
            modifier.clip(RoundedCornerShape(20.dp)).clickable { onExpandedChange(true) }
        } else modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.player_lyrics),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (lyrics != null) {
                    TextButton(onClick = { onExpandedChange(!expanded) }) {
                        Text(stringResource(if (expanded) R.string.lyrics_collapse else R.string.lyrics_expand))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            when {
                vm.lyricsLoading -> Text(stringResource(R.string.lyrics_loading), color = dim)
                lyrics == null -> Text(stringResource(R.string.lyrics_none), color = dim)
                synced.isNotEmpty() -> {
                    // Fechada: só um trecho em volta da linha atual
                    val first = (currentLine - 1).coerceIn(0, maxOf(synced.size - 4, 0))
                    val range = if (expanded) synced.indices else first until minOf(first + 4, synced.size)
                    for (index in range) {
                        val line = synced[index]
                        Text(
                            text = line.text.ifBlank { "♪" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (index == currentLine) MaterialTheme.colorScheme.primary else dim,
                            maxLines = if (expanded) Int.MAX_VALUE else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { lines[index] = it }
                                .then(if (expanded) Modifier.clickable { vm.seekTo(line.timeMs) } else Modifier)
                                .padding(vertical = 6.dp)
                        )
                    }
                }
                else -> Text(
                    lyrics.plain.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = if (expanded) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (lyrics != null && expanded) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = {
                    val artist = vm.artist.removeSuffix(" - Topic")
                    val name = (if (artist.isNotBlank()) "$artist - " else "") + vm.title
                    exportLauncher.launch(name.replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".txt")
                }) { Text(stringResource(R.string.lyrics_export)) }
            }
        }
    }
}
