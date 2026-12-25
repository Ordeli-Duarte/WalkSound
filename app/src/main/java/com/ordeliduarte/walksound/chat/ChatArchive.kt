package com.ordeliduarte.walksound.chat

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Histórico permanente no aparelho (memória interna, não cache). Fica fora do backup do
 * Android e só é apagado pela pessoa, ou quando a mensagem é temporária.
 * As mensagens continuam cifradas; só os arquivos recebidos ficam abertos, na pasta privada.
 */
object ChatArchive {
    private val loaded = HashMap<String, HashMap<String, RawMessage>>()

    private fun root(context: Context) = File(context.noBackupFilesDir, "chat")
    private fun dir(context: Context, chatId: String) = File(root(context), "arch/$chatId").apply { mkdirs() }
    private fun prefs(context: Context) = context.getSharedPreferences("chat_archive", Context.MODE_PRIVATE)

    fun file(context: Context, chatId: String, from: String, fileId: String): File {
        val key = (from + "_" + fileId).filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(100)
        return File(File(root(context), "files/$chatId").apply { mkdirs() }, key)
    }

    private fun messages(context: Context, chatId: String): HashMap<String, RawMessage> = loaded.getOrPut(chatId) {
        val map = HashMap<String, RawMessage>()
        dir(context, chatId).listFiles()?.forEach { file ->
            try {
                val o = JSONObject(file.readText())
                val box = o.getJSONObject("box")
                map[file.name] = RawMessage(
                    file.name, o.getString("from"), o.getLong("ts"),
                    box.keys().asSequence().associateWith { box.getString(it) },
                    o.getLong("exp"), o.optString("meta", "")
                )
            } catch (e: Exception) {
                file.delete() // gravação incompleta
            }
        }
        map
    }

    private fun write(context: Context, chatId: String, raw: RawMessage) {
        val box = JSONObject()
        raw.box.forEach { box.put(it.key, it.value) }
        val json = JSONObject().put("from", raw.from).put("ts", raw.tsMs).put("exp", raw.expireMs)
            .put("box", box).put("meta", raw.meta)
        try {
            File(dir(context, chatId), raw.id).writeText(json.toString())
        } catch (e: Exception) {
            // sem espaço: continua só na memória
        }
    }

    /** Junta o que veio do servidor com o histórico e devolve tudo em ordem. */
    @Synchronized
    fun merge(context: Context, chatId: String, server: List<RawMessage>): List<RawMessage> {
        val map = messages(context, chatId)
        val cleared = prefs(context).getLong("cleared:$chatId", 0L)
        server.forEach { raw ->
            val old = map[raw.id]
            if (raw.tsMs > cleared && (old == null || (old.meta.isEmpty() && (old.tsMs != raw.tsMs || old.pending != raw.pending)))) {
                map[raw.id] = raw
                write(context, chatId, raw)
            }
        }
        return map.values.sortedBy { it.tsMs }
    }

    @Synchronized
    fun put(context: Context, chatId: String, raw: RawMessage) {
        messages(context, chatId)[raw.id] = raw
        write(context, chatId, raw)
    }

    @Synchronized
    fun remove(context: Context, chatId: String, id: String) {
        messages(context, chatId).remove(id)
        File(dir(context, chatId), id).delete()
    }

    /** Limpa a conversa só neste aparelho. */
    @Synchronized
    fun clear(context: Context, chatId: String) {
        prefs(context).edit().putLong("cleared:$chatId", System.currentTimeMillis()).apply()
        loaded.remove(chatId)
        File(root(context), "arch/$chatId").deleteRecursively()
        File(root(context), "files/$chatId").deleteRecursively()
    }

    @Synchronized
    fun forgetAll() = loaded.clear()
}
