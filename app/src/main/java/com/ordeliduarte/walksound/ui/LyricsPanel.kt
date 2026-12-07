package com.ordeliduarte.walksound.ui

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
 * Letra da música, num cartão embaixo do player (como no Spotify): você rola a tela para lê-la.
 * Quando é sincronizada, a linha atual fica destacada e tocar numa linha pula para ela.
 * O botão no fim salva a letra como arquivo .txt, numa pasta que você escolher.
 */
@Composable
fun LyricsCard(vm: PlayerViewModel, modifier: Modifier = Modifier) {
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

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                stringResource(R.string.player_lyrics),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))

            when {
                vm.lyricsLoading -> Text(stringResource(R.string.lyrics_loading), color = dim)
                lyrics == null -> Text(stringResource(R.string.lyrics_none), color = dim)
                lyrics.synced.isNotEmpty() -> {
                    val position = vm.positionMs
                    val current = lyrics.synced.indexOfLast { it.timeMs <= position }
                    lyrics.synced.forEachIndexed { index, line ->
                        Text(
                            text = line.text.ifBlank { "♪" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (index == current) MaterialTheme.colorScheme.primary else dim,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vm.seekTo(line.timeMs) }
                                .padding(vertical = 6.dp)
                        )
                    }
                }
                else -> Text(lyrics.plain.orEmpty(), style = MaterialTheme.typography.bodyLarge)
            }

            if (lyrics != null) {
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
