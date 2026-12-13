package com.ordeliduarte.walksound.chat

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.LocalStore
import com.ordeliduarte.walksound.data.Playlist
import com.ordeliduarte.walksound.data.PrivacyPrefs
import com.ordeliduarte.walksound.data.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Estado do chat privado: conta (ID), conversas e a conversa aberta. */
class ChatViewModel(app: Application) : AndroidViewModel(app) {

    private val store = LocalStore.get(app)
    private val local = app.getSharedPreferences("chat_local", Context.MODE_PRIVATE)

    var available by mutableStateOf(false)
        private set
    var myId by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<Int?>(null)
        private set

    /** Chave de acesso recém-criada: aparece uma única vez. */
    var newAccessKey by mutableStateOf<String?>(null)
        private set

    var chats by mutableStateOf<List<ChatSummary>>(emptyList())
        private set
    var nicknames by mutableStateOf(loadMap("nick"))
        private set
    var backgrounds by mutableStateOf(loadMap("bg"))
        private set
    /** Duração das mensagens temporárias por conversa, em segundos. */
    var timers by mutableStateOf(loadMap("timer"))
        private set

    var current by mutableStateOf<ChatSummary?>(null)
        private set
    var messages by mutableStateOf<List<UiMessage>>(emptyList())
        private set
    var safetyCode by mutableStateOf<String?>(null)
        private set

    private var chatsListener: ListenerRegistration? = null
    private var messagesListener: ListenerRegistration? = null
    private var lastRaws: List<RawMessage> = emptyList()
    private var expiryJob: Job? = null

    init {
        SecureStore.init(app)
        PrivacyPrefs.init(app)
        available = ChatRepository.isAvailable(app)
        if (available && ChatRepository.hasAccount()) {
            myId = ChatRepository.myId()
            startSession()
        }
    }

    // ---------------- Conta ----------------

    private fun startSession() {
        viewModelScope.launch {
            try {
                val uid = ChatRepository.ensureSession()
                val me = ChatRepository.myId() ?: return@launch
                chatsListener?.remove()
                chatsListener = ChatRepository.listenChats(uid, me) { list ->
                    chats = list
                    val open = current
                    if (open != null) {
                        val updated = list.firstOrNull { it.chatId == open.chatId }
                        if (updated != null) {
                            current = updated
                            // O pedido foi aceito: agora dá para ler as mensagens
                            if (updated.status != open.status) restartMessages()
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
        }
    }

    fun clearError() {
        error = null
    }

    fun createAccount() {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                val account = ChatRepository.createAccount(PrivacyPrefs.TERMS_VERSION)
                myId = account.id
                newAccessKey = account.accessKey
                startSession()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            } finally {
                busy = false
            }
        }
    }

    fun keySaved() {
        newAccessKey = null
    }

    fun restore(idText: String, key: String, onDone: () -> Unit) {
        val id = idText.filter { it.isDigit() }
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                ChatRepository.restoreAccount(id, key)
                myId = id
                startSession()
                onDone()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_restore_failed
            } finally {
                busy = false
            }
        }
    }

    fun rotateKey() {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                newAccessKey = ChatRepository.rotateAccessKey()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            } finally {
                busy = false
            }
        }
    }

    fun deleteAccount(onDone: () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                closeConversation()
                chatsListener?.remove()
                ChatRepository.deleteAccount()
                myId = null
                chats = emptyList()
                local.edit().clear().apply()
                nicknames = emptyMap()
                backgrounds = emptyMap()
                timers = emptyMap()
                onDone()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            } finally {
                busy = false
            }
        }
    }

    suspend fun exportData(): String = ChatRepository.exportData()

    // ---------------- Conversas ----------------

    /** Abre (ou cria) a conversa com um ID digitado pelo usuário. */
    fun startChat(input: String, onOpen: (ChatSummary) -> Unit) {
        val other = input.filter { it.isDigit() }
        if (!Regex("^[0-9]{12}$").matches(other)) {
            error = R.string.chat_invalid_id
            return
        }
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                val chatId = ChatRepository.startChat(other)
                val me = myId.orEmpty()
                val summary = chats.firstOrNull { it.chatId == chatId }
                    ?: ChatSummary(chatId, other, "pending", me, System.currentTimeMillis())
                onOpen(summary)
            } catch (e: ChatException) {
                error = when (e.error) {
                    ChatError.NotFound -> R.string.chat_not_found
                    ChatError.Self -> R.string.chat_self
                    else -> R.string.chat_error
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            } finally {
                busy = false
            }
        }
    }

    fun openConversation(summary: ChatSummary) {
        closeConversation()
        current = summary
        messages = emptyList()
        safetyCode = null
        restartMessages()
    }

    fun closeConversation() {
        messagesListener?.remove()
        messagesListener = null
        expiryJob?.cancel()
        lastRaws = emptyList()
        current = null
        messages = emptyList()
    }

    private fun restartMessages() {
        val chat = current ?: return
        messagesListener?.remove()
        messagesListener = ChatRepository.listenMessages(chat.chatId) { raws -> process(chat, raws) }
    }

    /** Abre as mensagens, aplica as que mudam playlists/fundo e atualiza a tela. */
    private fun process(chat: ChatSummary, raws: List<RawMessage>) {
        val me = myId ?: return
        val seen = loadSeen()
        var changed = false
        lastRaws = raws
        val now = System.currentTimeMillis()
        val hidden = loadIds("hidden")
        val (expired, alive) = raws.partition { it.expireMs <= now }
        var timer: Long? = null
        val list = alive.mapNotNull { raw ->
            val content = ChatRepository.open(chat.chatId, raw)
            val fromMe = raw.from == me
            if (!fromMe && raw.id !in seen && content != null) {
                applyControl(chat, content)
                seen.add(raw.id)
                changed = true
            }
            // A escolha mais recente vale para os dois
            if (content is Content.Timer) timer = content.seconds
            if (raw.id in hidden) null
            else UiMessage(raw.id, fromMe, raw.tsMs, content, ChatRepository.isTemporary(raw))
        }
        if (changed) saveSeen(seen)
        timer?.let { setTimerLocal(chat.chatId, it) }
        messages = list
        purge(chat.chatId, expired)
        scheduleExpiry(chat, alive, now)
    }

    /** Remove do servidor as mensagens temporárias vencidas. */
    private fun purge(chatId: String, expired: List<RawMessage>) {
        expired.forEach { raw ->
            viewModelScope.launch {
                try {
                    ChatRepository.deleteMessage(chatId, raw.id)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    // o prazo (TTL) do servidor apaga depois
                }
            }
        }
    }

    /** Atualiza a tela quando a próxima mensagem vencer. */
    private fun scheduleExpiry(chat: ChatSummary, alive: List<RawMessage>, now: Long) {
        expiryJob?.cancel()
        val next = alive.minOfOrNull { it.expireMs } ?: return
        expiryJob = viewModelScope.launch {
            delay(next - now + 500)
            if (current?.chatId == chat.chatId) process(chat, lastRaws)
        }
    }

    // ---------------- Apagar mensagens ----------------

    /** Some só neste celular. */
    fun deleteForMe(messageId: String) {
        val hidden = loadIds("hidden")
        hidden.add(messageId)
        saveIds("hidden", hidden, 5000)
        messages = messages.filterNot { it.id == messageId }
    }

    /** Apaga do servidor; só vale para mensagens suas. */
    fun deleteForEveryone(message: UiMessage) {
        val chat = current ?: return
        if (!message.fromMe) return
        viewModelScope.launch {
            try {
                ChatRepository.deleteMessage(chat.chatId, message.id)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
        }
    }

    private fun applyControl(chat: ChatSummary, content: Content) {
        when (content) {
            is Content.CollabCreate -> store.ensureSharedPlaylist(content.pid, content.name, chat.otherId)
            is Content.CollabAdd -> store.addToSharedPlaylist(content.pid, content.track, chat.otherId)
            is Content.Background -> setBackgroundLocal(chat.chatId, content.style)
            else -> Unit
        }
    }

    fun accept() {
        val chat = current ?: return
        viewModelScope.launch {
            try {
                ChatRepository.acceptChat(chat.chatId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
        }
    }

    fun declineAndBlock() {
        val chat = current ?: return
        viewModelScope.launch {
            try {
                closeConversation()
                ChatRepository.blockAndDelete(chat.chatId, chat.otherId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
        }
    }

    fun deleteConversation() {
        val chat = current ?: return
        viewModelScope.launch {
            try {
                closeConversation()
                ChatRepository.deleteChat(chat.chatId)
                setTimerLocal(chat.chatId, 0L)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
        }
    }

    // ---------------- Enviar ----------------

    private fun send(content: Content) {
        val chat = current ?: return
        // Só o que é conversa expira; playlists em conjunto e fundo precisam chegar ao amigo
        val expires = content is Content.Text || content is Content.Song || content is Content.PlaylistShare
        val ttl = if (expires) timerOf(chat.chatId) else 0L
        viewModelScope.launch {
            try {
                ChatRepository.send(chat.chatId, chat.otherId, content, ttl)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
        }
    }

    fun sendText(text: String) {
        val clean = text.trim()
        if (clean.isNotEmpty()) send(Content.Text(clean.take(2000)))
    }

    fun shareSong(track: Track) = send(Content.Song(track))

    fun sharePlaylist(playlist: Playlist) = send(Content.PlaylistShare(playlist.name, playlist.tracks))

    /** Cria uma playlist em conjunto: existe nos dois celulares e as músicas novas são trocadas pelo chat. */
    fun createCollab(name: String) {
        val chat = current ?: return
        val pid = UUID.randomUUID().toString().replace("-", "").take(12)
        val clean = name.trim().ifEmpty { "Playlist" }
        store.ensureSharedPlaylist(pid, clean, chat.otherId)
        send(Content.CollabCreate(pid, clean))
    }

    fun setBackground(style: String) {
        val chat = current ?: return
        setBackgroundLocal(chat.chatId, style)
        send(Content.Background(style))
    }

    fun timerOf(chatId: String): Long = timers[chatId]?.toLongOrNull() ?: 0L

    fun setTimer(seconds: Long) {
        val chat = current ?: return
        if (seconds == timerOf(chat.chatId)) return
        setTimerLocal(chat.chatId, seconds)
        send(Content.Timer(seconds))
    }

    private fun setTimerLocal(chatId: String, seconds: Long) {
        if (seconds == timerOf(chatId)) return
        val map = timers.toMutableMap()
        map[chatId] = seconds.toString()
        timers = map
        saveMap("timer", map)
    }

    // ---------------- Apelido, fundo e código de segurança ----------------

    fun setNickname(otherId: String, nickname: String) {
        val map = nicknames.toMutableMap()
        if (nickname.isBlank()) map.remove(otherId) else map[otherId] = nickname.trim().take(30)
        nicknames = map
        saveMap("nick", map)
    }

    private fun setBackgroundLocal(chatId: String, style: String) {
        val map = backgrounds.toMutableMap()
        map[chatId] = style
        backgrounds = map
        saveMap("bg", map)
    }

    fun loadSafetyCode() {
        val chat = current ?: return
        viewModelScope.launch {
            try {
                val mine = ChatRepository.myPublicKey() ?: return@launch
                val other = ChatRepository.publicKeyOf(chat.otherId)
                safetyCode = Crypto.safetyCode(mine, other)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
        }
    }

    fun clearSafetyCode() {
        safetyCode = null
    }

    // ---------------- Dados locais (não saem do aparelho) ----------------

    private fun loadMap(key: String): Map<String, String> = try {
        val o = JSONObject(local.getString(key, "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.getString(it) }
    } catch (e: Exception) {
        emptyMap()
    }

    private fun saveMap(key: String, map: Map<String, String>) {
        local.edit().putString(key, JSONObject(map).toString()).apply()
    }

    private fun loadSeen(): MutableSet<String> = loadIds("seen")

    private fun saveSeen(seen: MutableSet<String>) = saveIds("seen", seen, 1500)

    private fun loadIds(key: String): MutableSet<String> = try {
        val arr = JSONArray(local.getString(key, "[]") ?: "[]")
        (0 until arr.length()).map { arr.getString(it) }.toCollection(LinkedHashSet())
    } catch (e: Exception) {
        LinkedHashSet()
    }

    private fun saveIds(key: String, ids: Set<String>, limit: Int) {
        val trimmed = ids.toList().takeLast(limit)
        local.edit().putString(key, JSONArray(trimmed).toString()).apply()
    }

    override fun onCleared() {
        chatsListener?.remove()
        messagesListener?.remove()
        super.onCleared()
    }
}
