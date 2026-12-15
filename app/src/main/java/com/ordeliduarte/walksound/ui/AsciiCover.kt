package com.ordeliduarte.walksound.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ordeliduarte.walksound.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resolução escolhida (0 = capa normal). */
object AsciiPrefs {
    val options = listOf(0, 48, 64, 80, 90)
    private fun prefs(context: Context) = context.getSharedPreferences("player", Context.MODE_PRIVATE)
    fun load(context: Context) = prefs(context).getInt("ascii", 0)
    fun save(context: Context, cols: Int) = prefs(context).edit().putInt("ascii", cols).apply()
}

private class AsciiArt(val cols: Int, val rows: Int, val chars: CharArray, val colors: IntArray)

private const val RAMP = ".:-=+*#%@"
// Largura de um caractere monoespaçado em relação à altura da linha
private const val CHAR_ASPECT = 0.6f

private fun toAscii(source: Bitmap, cols: Int): AsciiArt {
    // Recorta o centro, como a capa normal
    val side = minOf(source.width, source.height)
    val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
    val rows = (cols * CHAR_ASPECT).toInt()
    val small = Bitmap.createScaledBitmap(square, cols, rows, true)
    val pixels = IntArray(cols * rows)
    small.getPixels(pixels, 0, cols, 0, 0, cols, rows)
    val chars = CharArray(pixels.size)
    val colors = IntArray(pixels.size)
    for (i in pixels.indices) {
        val p = pixels[i]
        val r = (p shr 16) and 255
        val g = (p shr 8) and 255
        val b = p and 255
        val brightness = maxOf(r, g, b)
        chars[i] = RAMP[brightness * (RAMP.length - 1) / 255]
        // Clareia um pouco para os tons escuros aparecerem no fundo preto
        val boost = if (brightness in 1..179) minOf(1.4f, 180f / brightness) else 1f
        colors[i] = android.graphics.Color.rgb(
            (r * boost).toInt().coerceAtMost(255),
            (g * boost).toInt().coerceAtMost(255),
            (b * boost).toInt().coerceAtMost(255)
        )
    }
    return AsciiArt(cols, rows, chars, colors)
}

/** A capa desenhada com letras coloridas. */
@Composable
fun AsciiCover(model: Any?, cols: Int, modifier: Modifier) {
    val context = LocalContext.current
    val art by produceState<AsciiArt?>(null, model, cols) {
        value = null
        val request = ImageRequest.Builder(context).data(model).allowHardware(false).size(360).build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return@produceState
        val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@produceState
        value = withContext(Dispatchers.Default) { toAscii(bitmap, cols) }
    }
    Canvas(modifier) {
        drawRect(androidx.compose.ui.graphics.Color.Black)
        val current = art ?: return@Canvas
        val cellW = size.width / current.cols
        val cellH = size.height / current.rows
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = cellH * 1.1f
            textAlign = Paint.Align.CENTER
        }
        drawIntoCanvas { canvas ->
            val one = CharArray(1)
            for (i in current.chars.indices) {
                paint.color = current.colors[i]
                one[0] = current.chars[i]
                canvas.nativeCanvas.drawText(
                    one, 0, 1,
                    (i % current.cols + 0.5f) * cellW,
                    (i / current.cols + 0.85f) * cellH,
                    paint
                )
            }
        }
    }
}

/** A capa em ASCII como imagem (para salvar). */
fun asciiBitmap(source: Bitmap, cols: Int): Bitmap {
    val art = toAscii(source, cols)
    val cell = 16f
    val cellH = cell / CHAR_ASPECT
    val result = Bitmap.createBitmap((art.cols * cell).toInt(), (art.rows * cellH).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(result)
    canvas.drawColor(android.graphics.Color.BLACK)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = cellH * 1.1f
        textAlign = Paint.Align.CENTER
    }
    for (i in art.chars.indices) {
        paint.color = art.colors[i]
        canvas.drawText(art.chars[i].toString(), (i % art.cols + 0.5f) * cell, (i / art.cols + 0.85f) * cellH, paint)
    }
    return result
}
