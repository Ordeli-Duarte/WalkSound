package com.ordeliduarte.walksound.chat

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Avisa o amigo que as mensagens dele chegaram neste aparelho (os dois tracinhos cinza). */
object ChatReceipts {
    private val lock = Any()

    private fun prefs(context: Context) = context.getSharedPreferences("chat_local", Context.MODE_PRIVATE)

    /**
     * Manda um único aviso de "recebido" por lote de mensagens novas. Se a conversa já foi lida
     * aqui, o "visto" cobre e nada é enviado.
     */
    fun delivered(
        context: Context,
        scope: CoroutineScope,
        chat: ChatSummary,
        me: String,
        raws: List<RawMessage>,
        cache: HashMap<String, Content?>
    ) {
        if (chat.isPending) return
        val prefs = prefs(context)
        val key = "delivsent:${chat.chatId}"
        val threshold = maxOf(prefs.getLong(key, 0L), prefs.getLong("read:${chat.chatId}", 0L))
        val now = System.currentTimeMillis()
        val latest = raws
            .filter { it.from != me && it.tsMs > threshold && it.expireMs > now }
            .filter { raw ->
                val content = cache[raw.id] ?: ChatRepository.open(chat.chatId, raw)?.also { cache[raw.id] = it }
                ChatAlerts.isMessage(content)
            }
            .maxOfOrNull { it.tsMs } ?: return
        var previous = 0L
        synchronized(lock) {
            previous = prefs.getLong(key, 0L)
            if (latest <= previous) return
            prefs.edit().putLong(key, latest).apply()
        }
        scope.launch {
            try {
                ChatRepository.send(chat.chatId, chat.otherId, Content.Delivered(latest))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                synchronized(lock) {
                    if (prefs.getLong(key, 0L) == latest) prefs.edit().putLong(key, previous).apply()
                }
            }
        }
    }
}
