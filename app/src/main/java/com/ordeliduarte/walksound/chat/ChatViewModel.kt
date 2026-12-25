package com.ordeliduarte.walksound.chat

import android.provider.OpenableColumns
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.mutableIntStateOf
import com.ordeliduarte.walksound.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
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

    /** Nomes que os amigos definiram no perfil deles. */
    var peerNames by mutableStateOf(loadMap("pname"))
        private set
    private var showTheirs by mutableStateOf(loadMap("theirs"))
    /** Sobe quando uma foto (perfil ou fundo) muda, para a tela recarregar. */
    var mediaVersion by mutableIntStateOf(0)
        private set

    var current by mutableStateOf<ChatSummary?>(null)
        private set
    var messages by mutableStateOf<List<UiMessage>>(emptyList())
        private set
    var safetyCode by mutableStateOf<String?>(null)
        private set

    /** Mensagens não lidas por conversa. */
    var unread by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    /** Visto do amigo: (li até, quando leu). */
    var friendRead by mutableStateOf<Pair<Long, Long>?>(null)
        private set
    /** Última vez que cada amigo deu sinal (mensagem, recebido ou visto), por conversa. */
    private var lastActive by mutableStateOf<Map<String, Long>>(emptyMap())

    fun lastActiveOf(chatId: String): Long = lastActive[chatId] ?: local.getLong("act:$chatId", 0L)

    private fun noteActivity(chatId: String, me: String, raws: List<RawMessage>) {
        val latest = raws.filter { it.from != me }.maxOfOrNull { it.tsMs } ?: return
        if (latest > lastActiveOf(chatId)) {
            lastActive = lastActive + (chatId to latest)
            local.edit().putLong("act:$chatId", latest).apply()
        }
    }
    var sendingFile by mutableStateOf(false)
        private set
    private var fileParts by mutableStateOf<Map<String, List<Pair<String, Content.FilePart>>>>(emptyMap())
    private val assembling = HashSet<String>()
    private val watchers = HashMap<String, ListenerRegistration>()
    private val watchCache = HashMap<String, Content?>()

    private var chatsListener: ListenerRegistration? = null
    private var messagesListener: ListenerRegistration? = null
    private var lastRaws: List<RawMessage> = emptyList()
    private var expiryJob: Job? = null
    private val opened = HashMap<String, Content?>()

    init {
        SecureStore.init(app)
        PrivacyPrefs.init(app)
        available = ChatRepository.isAvailable(app)
        if (available && ChatRepository.hasAccount()) {
            myId = ChatRepository.myId()
            startSession()
            ChatAlerts.schedule(app)
        }
    }

    // ---------------- Não lidas ----------------

    /** Acompanha as conversas aceitas para contar e notificar. */
    private fun watch(list: List<ChatSummary>, me: String) {
        val app = getApplication<Application>()
        ChatAlerts.schedule(app)
        ChatKeepAliveService.start(app)
        val accepted = list.filter { !it.isPending }.associateBy { it.chatId }
        (watchers.keys - accepted.keys).forEach { watchers.remove(it)?.remove() }
        accepted.values.filter { it.chatId !in watchers }.forEach { chat ->
            watchers[chat.chatId] = ChatRepository.listenMessages(chat.chatId) { raws ->
                val viewing = ChatAlerts.visible && current?.chatId == chat.chatId
                if (viewing) raws.lastOrNull()?.let { ChatAlerts.markRead(app, chat.chatId, it.tsMs) }
                ChatArchive.merge(app, chat.chatId, raws)
                unread = unread + (chat.chatId to ChatAlerts.check(app, chat, me, raws, watchCache))
                noteActivity(chat.chatId, me, raws)
                ChatReceipts.delivered(app, viewModelScope, chat, me, raws, watchCache)
            }
        }
    }

    private fun stopWatching() {
        watchers.values.forEach { it.remove() }
        watchers.clear()
        watchCache.clear()
        unread = emptyMap()
    }

    /** O app voltou para a tela: a conversa aberta passa a contar como lida. */
    fun onVisible() {
        current?.let { if (lastRaws.isNotEmpty()) process(it, lastRaws) }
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
                    watch(list, me)
                    val open = current
                    if (open != null) {
                        val updated = list.firstOrNull { it.chatId == open.chatId }
                        if (updated != null) {
                            current = updated
                            // O pedido foi aceito: agora dá para ler as mensagens
                            if (updated.status != open.status) {
                                restartMessages()
                                shareProfile(updated)
                            }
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
                peerNames = emptyMap()
                stopWatching()
                ChatAlerts.cancel(getApplication<Application>())
                ChatKeepAliveService.stop(getApplication<Application>())
                showTheirs = emptyMap()
                ChatMedia.deleteAll(getApplication<Application>())
                ChatArchive.forgetAll()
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
        shareProfile(summary)
    }

    fun closeConversation() {
        messagesListener?.remove()
        messagesListener = null
        expiryJob?.cancel()
        lastRaws = emptyList()
        opened.clear()
        ChatAlerts.openChatId = null
        friendRead = null
        fileParts = emptyMap()
        current = null
        messages = emptyList()
    }

    private fun restartMessages() {
        val chat = current ?: return
        messagesListener?.remove()
        val app = getApplication<Application>()
        // O histórico guardado aparece na hora, mesmo sem internet
        ChatAlerts.openChatId = chat.chatId
        process(chat, ChatArchive.merge(app, chat.chatId, emptyList()))
        messagesListener = ChatRepository.listenMessages(chat.chatId) { raws ->
            process(chat, ChatArchive.merge(app, chat.chatId, raws))
        }
    }

    /** Abre as mensagens, aplica as que mudam playlists/fundo e atualiza a tela. */
    private fun process(chat: ChatSummary, raws: List<RawMessage>) {
        val me = myId ?: return
        val seen = loadSeen()
        var changed = false
        lastRaws = raws
        val now = System.currentTimeMillis()
        val hidden = loadIds("hidden")
        val app = getApplication<Application>()
        // Só as temporárias vencem; o resto fica guardado para sempre
        val (expired, alive) = raws.partition { it.expireMs <= now && ChatRepository.isTemporary(it) }
        var timer: Long? = null
        var profile: Pair<String, Content.Profile>? = null
        var read: Pair<Long, Long>? = null
        var deliveredMax = 0L
        var latestIncoming = 0L
        val parts = HashMap<String, MutableList<Pair<String, Content.FilePart>>>()
        val contents = alive.associate { raw ->
            raw.id to (opened[raw.id] ?: ChatRepository.open(chat.chatId, raw)
                // o conteúdo dos pedaços não fica na memória
                ?.let { if (it is Content.FilePart) it.copy(data = "") else it }
                ?.also { opened[raw.id] = it })
        }
        // Reações: vale a última de cada pessoa em cada mensagem
        val reacts = HashMap<String, HashMap<String, String>>()
        alive.forEach { raw ->
            (contents[raw.id] as? Content.Reaction)?.let { r ->
                val byPerson = reacts.getOrPut(r.targetId) { HashMap() }
                if (r.emoji.isEmpty()) byPerson.remove(raw.from) else byPerson[raw.from] = r.emoji
            }
        }
        val deletions = alive.mapNotNull { raw -> (contents[raw.id] as? Content.Delete)?.let { raw.from to it } }
        val deleted = alive.filter { raw ->
            val part = contents[raw.id] as? Content.FilePart
            deletions.any { (from, d) -> raw.from == from && (raw.id in d.ids || (part != null && part.fileId == d.fileId)) }
        }
        deleted.forEach { raw ->
            (contents[raw.id] as? Content.FilePart)?.let { ChatArchive.file(app, chat.chatId, raw.from, it.fileId).delete() }
            ChatArchive.remove(app, chat.chatId, raw.id)
        }
        val gone = deleted.map { it.id }.toSet()
        val list = alive.filter { it.id !in gone }.mapNotNull { raw ->
            val content = contents[raw.id]
            val fromMe = raw.from == me
            val isControl = content is Content.CollabCreate || content is Content.CollabAdd ||
                content is Content.Background || content is Content.Wallpaper
            if (!fromMe && raw.id !in seen && isControl && content != null) {
                applyControl(chat, content)
                seen.add(raw.id)
                changed = true
            }
            if (content is Content.Read && !fromMe && content.upTo >= (read?.first ?: 0L)) read = content.upTo to raw.tsMs
            if (content is Content.Delivered && !fromMe && content.upTo > deliveredMax) deliveredMax = content.upTo
            if (content is Content.FilePart) parts.getOrPut(raw.from + content.fileId) { ArrayList() }.add(raw.id to content)
            if (!fromMe && ChatAlerts.isMessage(content)) latestIncoming = raw.tsMs
            // A escolha mais recente vale para os dois
            if (content is Content.Timer) timer = content.seconds
            if (content is Content.Profile && !fromMe) profile = raw.id to content
            // Perfil e foto de fundo não aparecem como mensagens
            if (raw.id in hidden || content is Content.Profile || content is Content.Wallpaper || content is Content.Read || content is Content.Delivered ||
                content is Content.Delete || content is Content.Reaction ||
                (content is Content.FilePart && content.index != 0)
            ) null
            else UiMessage(raw.id, fromMe, raw.tsMs, content, ChatRepository.isTemporary(raw))
                .copy(reactions = reacts[raw.id].orEmpty())
        }
        if (changed) saveSeen(seen)
        timer?.let { setTimerLocal(chat.chatId, it) }
        profile?.let { applyProfile(chat.otherId, it.first, it.second) }
        friendRead = read
        parts.values.forEach { assemble(chat, it, me) }
        fileParts = parts.values.mapNotNull { group ->
            val first = group.firstOrNull { it.second.index == 0 } ?: return@mapNotNull null
            first.first to group.sortedBy { it.second.index }
        }.toMap()
        // Sinais das minhas mensagens: esperando, enviada, recebida ou vista
        val readUpTo = read?.first ?: 0L
        val deliveredUpTo = maxOf(deliveredMax, readUpTo)
        val pendingIds = alive.filter { it.pending }.map { it.id }.toSet()
        noteActivity(chat.chatId, me, raws)
        messages = list.map { item ->
            if (!item.fromMe) item else item.copy(
                status = when {
                    item.id in pendingIds -> MessageStatus.Pending
                    item.tsMs <= readUpTo -> MessageStatus.Seen
                    item.tsMs <= deliveredUpTo -> MessageStatus.Delivered
                    else -> MessageStatus.Sent
                }
            )
        }.map { message ->
            val part = message.content as? Content.FilePart ?: return@map message
            val from = if (message.fromMe) me else chat.otherId
            message.copy(file = ChatArchive.file(app, chat.chatId, from, part.fileId).takeIf { it.exists() })
        }
        if (ChatAlerts.visible) acknowledge(chat, latestIncoming)
        purge(chat.chatId, expired)
        scheduleExpiry(chat, alive, now)
    }

    /** Marca como lido aqui e envia o "visto" (uma vez por leitura). */
    private fun acknowledge(chat: ChatSummary, latestIncoming: Long) {
        if (chat.isPending || latestIncoming == 0L) return
        ChatAlerts.markRead(getApplication<Application>(), chat.chatId, latestIncoming)
        unread = unread + (chat.chatId to 0)
        val key = "readsent:${chat.chatId}"
        val previous = local.getLong(key, 0L)
        if (latestIncoming <= previous) return
        local.edit().putLong(key, latestIncoming).apply()
        viewModelScope.launch {
            try {
                ChatRepository.send(chat.chatId, chat.otherId, Content.Read(latestIncoming))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                local.edit().putLong(key, previous).apply()
            }
        }
    }

    // ---------------- Arquivos ----------------

    /** (pedaços recebidos, total) do arquivo de uma mensagem. */
    fun fileProgress(messageId: String): Pair<Int, Int> {
        val group = fileParts[messageId] ?: return 0 to 1
        return group.size to group.first().second.total
    }

    /** Junta os pedaços num arquivo e troca as mensagens pesadas por um registro pequeno. */
    private fun assemble(chat: ChatSummary, group: List<Pair<String, Content.FilePart>>, me: String) {
        val app = getApplication<Application>()
        val raws = group.mapNotNull { (id, _) -> lastRaws.firstOrNull { it.id == id } }
        val head = group.firstOrNull { it.second.index == 0 }
        val from = raws.firstOrNull()?.from ?: return
        val first = group.first().second
        val target = ChatArchive.file(app, chat.chatId, from, first.fileId)
        val key = target.path
        if (!target.exists()) {
            if (group.map { it.second.index }.distinct().size < first.total || !assembling.add(key)) return
            viewModelScope.launch {
                val done = withContext(Dispatchers.IO) {
                    try {
                        val temp = java.io.File(key + ".tmp")
                        temp.outputStream().use { out ->
                            raws.sortedBy { r -> group.first { it.first == r.id }.second.index }.forEach { raw ->
                                val piece = ChatRepository.open(chat.chatId, raw) as Content.FilePart
                                out.write(Base64.decode(piece.data, Base64.NO_WRAP))
                            }
                        }
                        temp.renameTo(target)
                    } catch (e: Exception) {
                        false
                    }
                }
                assembling.remove(key)
                if (done && current?.chatId == chat.chatId) process(chat, lastRaws)
            }
            return
        }
        // Arquivo pronto: guarda só a descrição e libera espaço (no servidor, só quem recebeu)
        raws.forEach { raw ->
            if (raw.id == head?.first) {
                if (raw.meta.isEmpty()) {
                    ChatArchive.put(app, chat.chatId, RawMessage(raw.id, raw.from, raw.tsMs, emptyMap(), raw.expireMs, ChatCodec.encode(head.second)))
                }
            } else {
                ChatArchive.remove(app, chat.chatId, raw.id)
            }
            if (from != me && raw.meta.isEmpty()) purgeServer(chat.chatId, raw.id)
        }
    }

    private fun purgeServer(chatId: String, id: String) {
        viewModelScope.launch {
            try {
                ChatRepository.deleteMessage(chatId, id)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }
        }
    }

    /** Envia um arquivo do celular exatamente como está (fotos na qualidade original), até 10 MB. */
    fun sendFile(uri: Uri) {
        val chat = current ?: return
        val app = getApplication<Application>()
        transfer(chat) { _, _, target ->
            val mime = app.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: "file"
            // Vai do jeito que está, sem compactar nem alterar a foto
            Triple(name, mime, copyLimited(app, uri, target))
        }
    }

    /** Envia a outro contato um arquivo que já está no aparelho. */
    fun forwardFile(to: ChatSummary, file: java.io.File, name: String, mime: String) {
        transfer(to) { _, _, target ->
            file.copyTo(target, overwrite = true)
            Triple(name, mime, target.length())
        }
    }

    private fun transfer(
        chat: ChatSummary,
        prepare: (me: String, id: String, target: java.io.File) -> Triple<String, String, Long>
    ) {
        val me = myId ?: return
        if (sendingFile) return
        val app = getApplication<Application>()
        sendingFile = true
        error = null
        viewModelScope.launch {
            try {
                val id = java.util.UUID.randomUUID().toString()
                val target = ChatArchive.file(app, chat.chatId, me, id)
                val (name, mime, size) = withContext(Dispatchers.IO) { prepare(me, id, target) }
                if (size <= 0 || size > MAX_FILE) {
                    target.delete()
                    error = R.string.chat_file_too_big
                } else {
                    val total = ((size + FILE_CHUNK - 1) / FILE_CHUNK).toInt()
                    val ttl = timerOf(chat.chatId)
                    java.io.DataInputStream(target.inputStream()).use { input ->
                        for (i in 0 until total) {
                            val data = withContext(Dispatchers.IO) {
                                val piece = ByteArray(minOf(FILE_CHUNK.toLong(), size - i.toLong() * FILE_CHUNK).toInt())
                                input.readFully(piece)
                                Base64.encodeToString(piece, Base64.NO_WRAP)
                            }
                            ChatRepository.send(chat.chatId, chat.otherId, Content.FilePart(id, name.take(80), mime, i, total, data), ttl)
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
            sendingFile = false
        }
    }

    /** Copia para a pasta do chat; devolve o tamanho, ou 0 se vazio ou grande demais. */
    private fun copyLimited(app: Application, uri: Uri, target: java.io.File): Long {
        var total = 0L
        app.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { out ->
                val buffer = ByteArray(16_384)
                while (total <= MAX_FILE) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    total += n
                }
            }
        }
        if (total == 0L || total > MAX_FILE) {
            target.delete()
            return 0L
        }
        return total
    }

    // ---------------- Limpar histórico ----------------

    /** Apaga o histórico e os arquivos desta conversa só neste aparelho. */
    fun clearHistory() {
        val chat = current ?: return
        ChatArchive.clear(getApplication<Application>(), chat.chatId)
        opened.clear()
        lastRaws = emptyList()
        fileParts = emptyMap()
        messages = emptyList()
    }

    /** Remove do servidor as mensagens temporárias vencidas. */
    private fun purge(chatId: String, expired: List<RawMessage>) {
        val app = getApplication<Application>()
        expired.forEach { raw ->
            (ChatRepository.open(chatId, raw) as? Content.FilePart)?.let {
                ChatArchive.file(app, chatId, raw.from, it.fileId).delete()
            }
            ChatArchive.remove(app, chatId, raw.id)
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
        val next = alive.filter { ChatRepository.isTemporary(it) }.minOfOrNull { it.expireMs } ?: return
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
        messages.firstOrNull { it.id == messageId }?.file?.delete()
        messages = messages.filterNot { it.id == messageId }
    }

    /** Apaga do servidor; só vale para mensagens suas. */
    fun deleteForEveryone(message: UiMessage) {
        val chat = current ?: return
        if (!message.fromMe) return
        viewModelScope.launch {
            try {
                val part = message.content as? Content.FilePart
                val ids = fileParts[message.id]?.map { it.first } ?: listOf(message.id)
                // O aviso apaga também o que o outro aparelho já guardou
                ChatRepository.send(chat.chatId, chat.otherId, Content.Delete(listOf(message.id), part?.fileId.orEmpty()))
                ids.forEach { ChatRepository.deleteMessage(chat.chatId, it) }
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
            is Content.Background -> {
                setBackgroundLocal(chat.chatId, content.style)
                ChatMedia.theirWallpaper(getApplication<Application>(), chat.chatId).delete()
                mediaVersion++
            }
            is Content.Wallpaper -> saveImage(ChatMedia.theirWallpaper(getApplication<Application>(), chat.chatId), content.photo)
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
                forgetMedia(chat)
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
                forgetMedia(chat)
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

    fun sendText(text: String, quote: String = "") {
        val clean = text.trim()
        if (clean.isNotEmpty()) send(Content.Text(clean.take(2000), quote.take(120)))
    }

    /** Envia uma playlist a um contato, direto da tela da playlist. */
    fun sharePlaylistTo(chat: ChatSummary, playlist: Playlist, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                ChatRepository.send(chat.chatId, chat.otherId, Content.PlaylistShare(playlist.name, playlist.tracks), timerOf(chat.chatId))
                onResult(true)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                onResult(false)
            }
        }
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
        // Um tema novo substitui as fotos de fundo
        val app = getApplication<Application>()
        ChatMedia.myWallpaper(app, chat.chatId).delete()
        ChatMedia.theirWallpaper(app, chat.chatId).delete()
        mediaVersion++
        setBackgroundLocal(chat.chatId, style)
        send(Content.Background(style))
    }

    // ---------------- Fotos: perfil e fundo ----------------

    fun peerPhotoFile(otherId: String): File? {
        mediaVersion // observa mudanças
        return ChatMedia.peerPhoto(getApplication<Application>(), otherId).takeIf { it.exists() }
    }

    /** Apelido vale mais que o nome do perfil; sem nenhum, mostra o ID. */
    fun displayName(otherId: String): String =
        nicknames[otherId] ?: peerNames[otherId] ?: Crypto.formatId(otherId)

    fun showsTheirWallpaper(chatId: String): Boolean = showTheirs[chatId] != "0"

    fun setShowTheirWallpaper(chatId: String, show: Boolean) {
        val map = showTheirs.toMutableMap()
        map[chatId] = if (show) "1" else "0"
        showTheirs = map
        saveMap("theirs", map)
    }

    /** Foto a desenhar atrás da conversa (null = usa o tema). */
    fun wallpaperFile(chatId: String): File? {
        mediaVersion
        val app = getApplication<Application>()
        val theirs = ChatMedia.theirWallpaper(app, chatId)
        if (showsTheirWallpaper(chatId) && theirs.exists()) return theirs
        return ChatMedia.myWallpaper(app, chatId).takeIf { it.exists() }
    }

    /** Usa uma foto como meu fundo; com [share], a outra pessoa também passa a ver. */
    fun setWallpaperPhoto(uri: Uri, share: Boolean) {
        val chat = current ?: return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                ChatMedia.compress(app, uri, 1280, 120_000)?.also {
                    ChatMedia.myWallpaper(app, chat.chatId).writeBytes(it)
                }
            }
            if (bytes == null) {
                error = R.string.chat_error
                return@launch
            }
            // Quem escolhe a própria foto passa a vê-la; dá para voltar a ver a do amigo
            setShowTheirWallpaper(chat.chatId, false)
            mediaVersion++
            if (share && current?.chatId == chat.chatId) send(Content.Wallpaper(Base64.encodeToString(bytes, Base64.NO_WRAP)))
        }
    }

    private fun saveImage(file: File, base64: String) {
        try {
            val bytes = Base64.decode(base64, Base64.NO_WRAP)
            if (bytes.size <= 200_000) {
                file.writeBytes(bytes)
                mediaVersion++
            }
        } catch (e: Exception) {
            // foto inválida ou sem espaço: ignora
        }
    }

    private fun applyProfile(otherId: String, messageId: String, profile: Content.Profile) {
        if (local.getString("pmsg:$otherId", null) == messageId) return
        val map = peerNames.toMutableMap()
        if (profile.name.isBlank()) map.remove(otherId) else map[otherId] = profile.name
        peerNames = map
        saveMap("pname", map)
        val file = ChatMedia.peerPhoto(getApplication<Application>(), otherId)
        if (profile.photo.isEmpty()) {
            file.delete()
            mediaVersion++
        } else {
            saveImage(file, profile.photo)
        }
        local.edit().putString("pmsg:$otherId", messageId).apply()
    }

    /** Envia meu nome e foto (cifrados) quando mudam, e renova a cada 30 dias. */
    private fun shareProfile(chat: ChatSummary) {
        if (chat.isPending) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                val prefs = app.getSharedPreferences(SettingsViewModel.PREFS, Context.MODE_PRIVATE)
                val name = prefs.getString("name", "").orEmpty().take(40)
                val photo = withContext(Dispatchers.IO) {
                    val file = File(app.filesDir, "profile.jpg")
                    if (file.exists()) ChatMedia.compress(file, 256, 30_000) else null
                }
                val key = "psent:${chat.chatId}"
                val previous = local.getString(key, null)?.split(";")
                if (previous == null && name.isEmpty() && photo == null) return@launch
                val hash = "${name.hashCode()}:${photo?.contentHashCode() ?: 0}"
                val now = System.currentTimeMillis()
                val sentAt = previous?.getOrNull(1)?.toLongOrNull() ?: 0L
                if (previous?.getOrNull(0) == hash && now - sentAt < PROFILE_RENEW_MS) return@launch
                val encoded = photo?.let { Base64.encodeToString(it, Base64.NO_WRAP) }.orEmpty()
                ChatRepository.send(chat.chatId, chat.otherId, Content.Profile(name, encoded))
                local.edit().putString(key, "$hash;$now").apply()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // sem internet agora: tenta na próxima vez que abrir a conversa
            }
        }
    }

    /** Ao apagar uma conversa, apaga também as fotos dela. */
    private fun forgetMedia(chat: ChatSummary) {
        val app = getApplication<Application>()
        ChatArchive.clear(app, chat.chatId)
        ChatMedia.peerPhoto(app, chat.otherId).delete()
        ChatMedia.myWallpaper(app, chat.chatId).delete()
        ChatMedia.theirWallpaper(app, chat.chatId).delete()
        val names = peerNames.toMutableMap().apply { remove(chat.otherId) }
        peerNames = names
        saveMap("pname", names)
        local.edit().remove("pmsg:${chat.otherId}").remove("psent:${chat.chatId}").apply()
        mediaVersion++
    }

    /** Reage com um emoji; tocar no mesmo emoji de novo tira a reação. */
    fun react(message: UiMessage, emoji: String) {
        val chat = current ?: return
        val me = myId ?: return
        val value = if (message.reactions[me] == emoji) "" else emoji
        viewModelScope.launch {
            try {
                ChatRepository.send(chat.chatId, chat.otherId, Content.Reaction(message.id, value))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                error = R.string.chat_error
            }
        }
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
        stopWatching()
        super.onCleared()
    }

    private companion object {
        const val FILE_CHUNK = 150_000
        const val MAX_FILE = 10L * 1024 * 1024
        const val PROFILE_RENEW_MS = 30L * 24 * 60 * 60 * 1000
    }
}
