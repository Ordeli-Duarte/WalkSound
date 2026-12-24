package com.ordeliduarte.walksound.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.AudioFetcher
import com.ordeliduarte.walksound.data.ImageUrls
import com.ordeliduarte.walksound.player.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Pede um local ao usuário e grava ali o arquivo que [produce] criar. */
class PlayerSaver(private val start: (name: String, produce: suspend () -> File?) -> Unit) {
    fun save(name: String, produce: suspend () -> File?) = start(name, produce)
}

@Composable
fun rememberPlayerSaver(): PlayerSaver {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<(suspend () -> File?)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val produce = pending
        pending = null
        if (uri != null && produce != null) {
            scope.launch {
                try {
                    val file = produce()
                    if (file == null) {
                        Toast.makeText(context, R.string.save_failed, Toast.LENGTH_SHORT).show()
                    } else {
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                        }
                        Toast.makeText(context, R.string.save_done, Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    Toast.makeText(context, R.string.save_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    return remember {
        PlayerSaver { name, produce ->
            pending = produce
            launcher.launch(name)
        }
    }
}

private fun safeName(text: String) = text.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(60).ifEmpty { "WalkSound" }

private suspend fun loadCover(context: Context, vm: PlayerViewModel): Bitmap? {
    val request = ImageRequest.Builder(context).data(ImageUrls.large(vm.artwork)).allowHardware(false).build()
    val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
    return (result.drawable as? BitmapDrawable)?.bitmap
}

private fun toTemp(context: Context, name: String, write: (java.io.OutputStream) -> Unit): File {
    val file = File(File(context.cacheDir, "saves").apply { mkdirs() }, name)
    file.outputStream().use(write)
    return file
}

fun PlayerSaver.saveCover(context: Context, vm: PlayerViewModel) =
    save(safeName(vm.title) + ".jpg") {
        val bitmap = loadCover(context, vm) ?: return@save null
        withContext(Dispatchers.IO) { toTemp(context, "cover.jpg") { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) } }
    }

fun PlayerSaver.saveAscii(context: Context, vm: PlayerViewModel, cols: Int) =
    save(safeName(vm.title) + "-ascii-$cols.png") {
        val bitmap = loadCover(context, vm) ?: return@save null
        withContext(Dispatchers.Default) {
            val art = asciiBitmap(bitmap, cols)
            toTemp(context, "ascii.png") { art.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

/** A letra como texto puro (uma linha por verso), ou null se ainda não há letra. */
fun lyricsText(vm: PlayerViewModel): String? {
    val lyrics = vm.lyrics ?: return null
    val body = if (lyrics.synced.isNotEmpty()) lyrics.synced.joinToString("\n") { it.text } else lyrics.plain.orEmpty()
    return body.trim().ifBlank { null }
}

/** Salva a letra num arquivo TXT. */
fun PlayerSaver.saveLyricsText(context: Context, vm: PlayerViewModel): Boolean {
    val text = lyricsText(vm) ?: return false
    val header = vm.title + " — " + vm.artist.removeSuffix(" - Topic").trim() + "\n\n"
    save(safeName(vm.title) + "-letra.txt") {
        withContext(Dispatchers.IO) { toTemp(context, "lyrics.txt") { it.write((header + text).toByteArray()) } }
    }
    return true
}

/** A letra desenhada numa imagem escura, pronta para compartilhar. */
fun PlayerSaver.saveLyricsImage(context: Context, vm: PlayerViewModel): Boolean {
    val lyrics = vm.lyrics ?: return false
    val body = if (lyrics.synced.isNotEmpty()) lyrics.synced.joinToString("\n") { it.text.ifBlank { " " } } else lyrics.plain.orEmpty()
    if (body.isBlank()) return false
    val title = vm.title
    val artist = vm.artist.removeSuffix(" - Topic").trim()
    save(safeName(vm.title) + "-letra.png") {
        withContext(Dispatchers.Default) {
            val width = 1080
            val pad = 72
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 56f; isFakeBoldText = true }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.LTGRAY; textSize = 40f }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 46f; isFakeBoldText = true }
            fun layout(text: String, paint: TextPaint) =
                StaticLayout.Builder.obtain(text, 0, text.length, paint, width - 2 * pad)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(10f, 1f).build()
            val head = layout(title, titlePaint)
            val sub = layout(artist, artistPaint)
            val text = layout(body, bodyPaint)
            val height = (pad + head.height + sub.height + 48 + text.height + pad).coerceAtMost(14_000)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLACK)
            canvas.translate(pad.toFloat(), pad.toFloat())
            head.draw(canvas)
            canvas.translate(0f, head.height.toFloat())
            sub.draw(canvas)
            canvas.translate(0f, (sub.height + 48).toFloat())
            text.draw(canvas)
            toTemp(context, "lyrics.png") { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    return true
}

/** O arquivo de áudio da música (baixa se ainda não estiver no aparelho). */
fun PlayerSaver.saveSong(context: Context, vm: PlayerViewModel) {
    val url = vm.currentId
    save(safeName(vm.title) + ".m4a") {
        withContext(Dispatchers.IO) { AudioFetcher.get(context, url) }
    }
}
