package com.ordeliduarte.walksound.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val size: Long,
    val sha256: String?
)

/**
 * Verifica se há versão nova no GitHub (API pública, sem login) e baixa o APK direto.
 * O instalador do Android só aceita o arquivo se ele estiver assinado com a MESMA chave do app
 * instalado, então um arquivo adulterado não é instalado por cima.
 */
object Updater {

    private const val REPO = "Ordeli-Duarte/WalkSound"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Devolve a versão nova, ou null se já estiver na mais recente. Chamar fora da thread principal. */
    fun check(currentVersion: String): UpdateInfo? {
        val request = Request.Builder()
            .url(API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "WalkSound")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val json = JSONObject(response.body?.string() ?: return null)
            val version = json.optString("tag_name").removePrefix("v")
            if (version.isEmpty() || !isNewer(version, currentVersion)) return null

            val assets = json.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val url = asset.optString("browser_download_url")
                if (asset.optString("name").endsWith(".apk") && url.startsWith(DOWNLOAD_PREFIX)) {
                    val digest = asset.optString("digest", "").removePrefix("sha256:").ifEmpty { null }
                    return UpdateInfo(version, json.optString("body", "").trim(), url, asset.optLong("size", 0L), digest)
                }
            }
            return null
        }
    }

    /** "0.10.0" é mais nova que "0.9.2". */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.split('.', '-').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Baixa o APK para o cache do app, mostrando o progresso. Chamar fora da thread principal. */
    fun download(context: Context, info: UpdateInfo, onProgress: (done: Long, total: Long) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "WalkSound-${info.version}.apk")

        val request = Request.Builder().url(info.apkUrl).header("User-Agent", "WalkSound").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("Resposta vazia")
            val total = if (body.contentLength() > 0) body.contentLength() else info.size
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        done += read
                        onProgress(done, total)
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (info.sha256 != null && !actual.equals(info.sha256, ignoreCase = true)) {
                target.delete()
                throw IOException("Arquivo corrompido (verificação falhou)")
            }
        }
        return target
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Abre a tela do Android que autoriza o WalkSound a instalar apps. */
    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Entrega o APK ao instalador do Android (ele pede a sua confirmação). */
    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
