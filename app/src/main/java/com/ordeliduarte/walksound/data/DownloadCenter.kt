package com.ordeliduarte.walksound.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Fila de downloads. Baixa até 2 músicas ao mesmo tempo; para cada música guarda o áudio,
 * a capa e a letra. Continua enquanto o app estiver aberto ou tocando música.
 */
object DownloadCenter {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(2)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val _active = MutableStateFlow<Set<String>>(emptySet())

    /** Links das músicas que estão na fila ou sendo baixadas agora. */
    val active: StateFlow<Set<String>> = _active

    private val _version = MutableStateFlow(0)

    /** Sobe a cada mudança na lista de downloads (a tela se atualiza com isso). */
    val version: StateFlow<Int> = _version

    fun enqueue(context: Context, track: Track) {
        ErrorText.init(context)
        val app = context.applicationContext
        val store = LocalStore.get(app)
        if (_active.value.contains(track.url)) return
        if (store.getDownload(track.url)?.isDone == true) return

        _active.update { it + track.url }
        scope.launch {
            try {
                gate.withPermit { downloadOne(app, store, track) }
            } finally {
                _active.update { it - track.url }
                _version.update { it + 1 }
            }
        }
    }

    private fun downloadOne(app: Context, store: LocalStore, track: Track) {
        val key = AudioFetcher.keyOf(track.url)
        val target = File(AppStorage.musicDir(app), "$key.audio")
        try {
            AudioFetcher.downloadTo(track.url, target)
            val cover = fetchCover(app, key, track.thumbnail)
            store.putDownload(
                DownloadItem(
                    url = track.url,
                    title = track.title,
                    artist = track.artist,
                    thumbnail = track.thumbnail?.takeIf { it.startsWith("http") },
                    coverUri = cover,
                    file = target.absolutePath,
                    size = target.length(),
                    addedAt = System.currentTimeMillis(),
                    status = DownloadItem.STATUS_DONE,
                    error = null
                )
            )
            // A letra é opcional: se falhar, o download continua válido
            try {
                Lyrics.load(app, track.url, track.title, track.artist, track.durationSec)
            } catch (e: Exception) {
                // sem letra
            }
        } catch (e: Exception) {
            target.delete()
            store.putDownload(
                DownloadItem(
                    url = track.url,
                    title = track.title,
                    artist = track.artist,
                    thumbnail = track.thumbnail,
                    coverUri = null,
                    file = "",
                    size = 0L,
                    addedAt = System.currentTimeMillis(),
                    status = DownloadItem.STATUS_FAILED,
                    error = e.message
                )
            )
        }
    }

    /** Guarda a capa no aparelho para ela aparecer também sem internet. */
    private fun fetchCover(app: Context, key: String, url: String?): String? {
        if (url == null || !url.startsWith("http")) return url?.takeIf { it.startsWith("file:") }
        return try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null
                val file = File(AppStorage.coversDir(app), "$key.jpg")
                file.writeBytes(bytes)
                Uri.fromFile(file).toString()
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Guarda uma música criada no aparelho (por exemplo, editada) como se fosse baixada. */
    fun addLocal(context: Context, item: DownloadItem) {
        LocalStore.get(context.applicationContext).putDownload(item)
        _version.update { it + 1 }
    }

    fun remove(context: Context, url: String) {
        val app = context.applicationContext
        val store = LocalStore.get(app)
        val item = store.getDownload(url)
        val key = AudioFetcher.keyOf(url)
        if (item != null && item.file.isNotEmpty()) File(item.file).delete()
        item?.coverUri?.let { Uri.parse(it).path?.let { p -> File(p).delete() } }
        File(AppStorage.lyricsDir(app), "$key.json").delete()
        File(AppStorage.lyricsDir(app), "$key.txt").delete()
        store.removeDownload(url)
        _version.update { it + 1 }
    }

    fun removeAll(context: Context) {
        val app = context.applicationContext
        AppStorage.musicDir(app).listFiles()?.forEach { it.deleteRecursively() }
        AppStorage.coversDir(app).listFiles()?.forEach { it.deleteRecursively() }
        AppStorage.lyricsDir(app).listFiles()?.forEach { it.deleteRecursively() }
        LocalStore.get(app).clearDownloads()
        _version.update { it + 1 }
    }
}
