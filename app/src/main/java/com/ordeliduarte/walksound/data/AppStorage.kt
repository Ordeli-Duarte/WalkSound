package com.ordeliduarte.walksound.data

import android.content.Context
import android.os.StatFs
import coil.imageLoader
import java.io.File

/** Quanto espaço o app ocupa, dividido por tipo. */
data class StorageStats(
    val music: Long,
    val covers: Long,
    val lyrics: Long,
    val cache: Long,
    val free: Long
) {
    val appTotal: Long get() = music + covers + lyrics + cache
}

object AppStorage {

    fun musicDir(context: Context) = File(context.filesDir, "music").apply { mkdirs() }
    fun coversDir(context: Context) = File(context.filesDir, "covers").apply { mkdirs() }
    fun lyricsDir(context: Context) = File(context.filesDir, "lyrics").apply { mkdirs() }

    fun size(file: File): Long = when {
        !file.exists() -> 0L
        file.isFile -> file.length()
        else -> file.listFiles()?.sumOf { size(it) } ?: 0L
    }

    fun stats(context: Context): StorageStats = StorageStats(
        music = size(musicDir(context)),
        covers = size(coversDir(context)),
        lyrics = size(lyricsDir(context)),
        cache = size(context.cacheDir),
        free = try {
            StatFs(context.filesDir.path).availableBytes
        } catch (e: Exception) {
            0L
        }
    )

    /** Apaga os dados temporários (áudio em cache e imagens). Os downloads ficam. */
    fun clearCache(context: Context) {
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.name != "image_cache") f.deleteRecursively()
        }
        context.imageLoader.diskCache?.clear()
        context.imageLoader.memoryCache?.clear()
    }
}
