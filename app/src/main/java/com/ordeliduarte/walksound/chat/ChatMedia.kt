package com.ordeliduarte.walksound.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/**
 * Fotos do chat (perfil do amigo e fundos). Ficam numa pasta que não entra no backup do Android.
 * Antes de enviar, são reduzidas para caber numa mensagem cifrada.
 */
object ChatMedia {

    private fun dir(context: Context) = File(context.noBackupFilesDir, "chat").apply { mkdirs() }

    fun peerPhoto(context: Context, otherId: String) = File(dir(context), "peer_$otherId.jpg")
    fun myWallpaper(context: Context, chatId: String) = File(dir(context), "wall_${chatId}_mine.jpg")
    fun theirWallpaper(context: Context, chatId: String) = File(dir(context), "wall_${chatId}_theirs.jpg")

    fun deleteAll(context: Context) {
        dir(context).deleteRecursively()
    }

    /** JPEG menor que [maxBytes], já na posição certa. Chamar fora da thread principal. */
    fun compress(context: Context, uri: Uri, maxSide: Int, maxBytes: Int): ByteArray? =
        compress(maxSide, maxBytes) { context.contentResolver.openInputStream(uri) }

    fun compress(file: File, maxSide: Int, maxBytes: Int): ByteArray? =
        compress(maxSide, maxBytes) { ByteArrayInputStream(file.readBytes()) }

    private fun compress(maxSide: Int, maxBytes: Int, open: () -> InputStream?): ByteArray? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = open()?.use { BitmapFactory.decodeStream(it, null, options) }!!
        val rotation = open()?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation)
        }
        bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)

        var result: ByteArray? = null
        var quality = 80
        while (result == null) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= maxBytes) {
                result = out.toByteArray()
            } else if (quality > 45) {
                quality -= 15
            } else {
                bitmap = Bitmap.createScaledBitmap(bitmap, bitmap.width * 3 / 4, bitmap.height * 3 / 4, true)
            }
        }
        result
    } catch (e: Exception) {
        null
    }
}
