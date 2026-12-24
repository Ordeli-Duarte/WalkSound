package com.ordeliduarte.walksound.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.AudioFetcher
import com.ordeliduarte.walksound.data.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class SharedAudio(val file: File, val mime: String)

private fun startsWith(head: ByteArray, offset: Int, text: String): Boolean =
    head.size >= offset + text.length && text.indices.all { head[offset + it] == text[it].code.toByte() }

/** Copia o áudio da música (baixada ou em cache) para uma pasta de compartilhamento, com nome e extensão certos. */
private fun prepare(context: Context, track: Track): SharedAudio {
    val source = AudioFetcher.get(context, track.url)
    val head = ByteArray(12)
    val read = source.inputStream().use { it.read(head) }
    if (read < 0) throw java.io.IOException("empty")
    val (ext, mime) = when {
        startsWith(head, 4, "ftyp") -> "m4a" to "audio/mp4"
        head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() && head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() -> "webm" to "audio/webm"
        startsWith(head, 0, "OggS") -> "ogg" to "audio/ogg"
        startsWith(head, 0, "ID3") -> "mp3" to "audio/mpeg"
        else -> "m4a" to "audio/*"
    }
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val name = (track.title.ifBlank { "WalkSound" }).replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(60)
    val target = File(dir, "$name.$ext")
    source.copyTo(target, overwrite = true)
    return SharedAudio(target, mime)
}

/** Abre o compartilhar do Android com o áudio da música. */
fun shareSong(context: Context, scope: CoroutineScope, track: Track) {
    if (track.url.isEmpty()) return
    Toast.makeText(context, R.string.share_preparing, Toast.LENGTH_SHORT).show()
    scope.launch {
        try {
            val audio = withContext(Dispatchers.IO) { prepare(context, track) }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", audio.file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = audio.mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, listOf(track.title, track.artist.removeSuffix(" - Topic")).filter { it.isNotBlank() }.joinToString(" — "))
                clipData = ClipData.newRawUri("", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
        }
    }
}
