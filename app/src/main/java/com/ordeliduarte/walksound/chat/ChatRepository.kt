package com.ordeliduarte.walksound.chat

import android.content.Context
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.concurrent.ConcurrentHashMap

/**
 * Conversa com o servidor (Firebase). O servidor só guarda: o ID, a chave pública, o cofre com a
 * chave privada (cifrado com a sua chave de acesso) e mensagens cifradas. Nada legível.
 */
object ChatRepository {

    private const val DOMAIN = "@walksound.app"
    private const val EXPIRE_DAYS = 180L
    private const val DEFAULT_TTL_MS = EXPIRE_DAYS * 24L * 60 * 60 * 1000

    private val publicKeys = ConcurrentHashMap<String, ByteArray>()

    fun isAvailable(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    private fun auth() = FirebaseAuth.getInstance()
    private fun db() = FirebaseFirestore.getInstance()

    fun myId(): String? = SecureStore.get("id")?.decodeToString()
    fun hasAccount(): Boolean = myId() != null && SecureStore.get("priv") != null
    fun myPublicKey(): ByteArray? = SecureStore.get("pub")

    fun chatIdFor(a: String, b: String): String = listOf(a, b).sorted().joinToString("_")

    private fun aadFor(chatId: String, from: String) = "$chatId|$from".toByteArray()

    // ---------------- Conta ----------------

    /** Garante que há um login ativo (refaz o login em silêncio se preciso). Devolve o uid. */
    suspend fun ensureSession(): String {
        val id = myId() ?: throw ChatException(ChatError.Generic)
        auth().currentUser?.let { return it.uid }
        val password = SecureStore.get("pw")?.decodeToString() ?: throw ChatException(ChatError.Generic)
        return auth().signInWithEmailAndPassword(id + DOMAIN, password).await().user!!.uid
    }

    /** Cria um ID novo. A chave de acesso devolvida só aparece agora: não fica guardada em claro. */
    suspend fun createAccount(consentVersion: Int): NewAccount {
        val accessKey = Crypto.randomAccessKey()
        val normalized = Crypto.normalizeKey(accessKey) ?: throw ChatException(ChatError.Generic)
        val password = Crypto.authPassword(normalized)

        var id = ""
        var uid = ""
        var created = false
        // O e-mail de login é derivado do ID, então o servidor garante que o ID é único
        for (attempt in 0 until 6) {
            id = Crypto.randomId()
            try {
                uid = auth().createUserWithEmailAndPassword(id + DOMAIN, password).await().user!!.uid
                created = true
                break
            } catch (e: FirebaseAuthUserCollisionException) {
                continue
            }
        }
        if (!created) throw ChatException(ChatError.Generic)

        try {
            val keys = Crypto.newKeys()
            val vault = Crypto.wrapPrivate(keys.privateKey, normalized)
            db().collection("users").document(id).set(
                mapOf(
                    "uid" to uid,
                    "publicKey" to Crypto.b64(keys.publicKey),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "consentVersion" to consentVersion,
                    "consentAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db().collection("users").document(id).collection("vault").document("key")
                .set(mapOf("wrapped" to vault, "v" to 1)).await()

            SecureStore.put("id", id.toByteArray())
            SecureStore.put("pub", keys.publicKey)
            SecureStore.put("priv", keys.privateKey)
            SecureStore.put("pw", password.toByteArray())
            return NewAccount(id, accessKey)
        } catch (e: Exception) {
            try {
                auth().currentUser?.delete()?.await()
            } catch (ignored: Exception) {
                // sem o que fazer
            }
            throw e
        }
    }

    /** Recupera um ID existente (depois de reinstalar o app ou trocar de celular). */
    suspend fun restoreAccount(id: String, accessKey: String) {
        val normalized = Crypto.normalizeKey(accessKey) ?: throw ChatException(ChatError.Generic)
        val password = Crypto.authPassword(normalized)
        auth().signInWithEmailAndPassword(id + DOMAIN, password).await()

        val userRef = db().collection("users").document(id)
        val wrapped = userRef.collection("vault").document("key").get().await().getString("wrapped")
            ?: throw ChatException(ChatError.Generic)
        val privateKey = Crypto.unwrapPrivate(wrapped, normalized) ?: throw ChatException(ChatError.Generic)
        val publicKey = userRef.get().await().getString("publicKey") ?: throw ChatException(ChatError.Generic)

        SecureStore.put("id", id.toByteArray())
        SecureStore.put("pub", Crypto.b64d(publicKey))
        SecureStore.put("priv", privateKey)
        SecureStore.put("pw", password.toByteArray())
    }

    /** Confirma a senha de novo antes de operações sensíveis (apagar conta, trocar a chave). */
    private suspend fun reauthenticate() {
        val id = myId() ?: throw ChatException(ChatError.Generic)
        val password = SecureStore.get("pw")?.decodeToString() ?: throw ChatException(ChatError.Generic)
        ensureSession()
        auth().currentUser!!.reauthenticate(EmailAuthProvider.getCredential(id + DOMAIN, password)).await()
    }

    /** Cria uma chave de acesso nova (a antiga deixa de funcionar). Devolve a nova chave. */
    suspend fun rotateAccessKey(): String {
        reauthenticate()
        val id = myId()!!
        val privateKey = SecureStore.get("priv") ?: throw ChatException(ChatError.Generic)
        val oldPassword = SecureStore.get("pw")!!.decodeToString()

        val newKey = Crypto.randomAccessKey()
        val normalized = Crypto.normalizeKey(newKey)!!
        val newPassword = Crypto.authPassword(normalized)
        val wrapped = Crypto.wrapPrivate(privateKey, normalized)

        auth().currentUser!!.updatePassword(newPassword).await()
        try {
            db().collection("users").document(id).collection("vault").document("key")
                .set(mapOf("wrapped" to wrapped, "v" to 1)).await()
        } catch (e: Exception) {
            // Não deixa o login e o cofre em desacordo: volta para a senha antiga
            try {
                auth().currentUser!!.updatePassword(oldPassword).await()
            } catch (ignored: Exception) {
                // sem o que fazer
            }
            throw e
        }
        SecureStore.put("pw", newPassword.toByteArray())
        return newKey
    }

    /** Apaga o ID, o cofre, as chaves e todas as conversas do servidor, e os segredos do aparelho. */
    suspend fun deleteAccount() {
        reauthenticate()
        val id = myId()!!
        val uid = auth().currentUser!!.uid

        val chats = db().collection("chats").whereArrayContains("memberUids", uid).get().await()
        chats.documents.forEach { deleteChat(it.id) }
        // Se as regras de grupos ainda não foram publicadas, não impede excluir a conta
        runCatching { GroupRepository.leaveAll(uid) }

        val userRef = db().collection("users").document(id)
        userRef.collection("blocks").get().await().documents.forEach { it.reference.delete().await() }
        userRef.collection("vault").document("key").delete().await()
        userRef.delete().await()
        auth().currentUser!!.delete().await()

        SecureStore.clear()
        publicKeys.clear()
    }

    fun signOutLocal() {
        auth().signOut()
        SecureStore.clear()
        publicKeys.clear()
    }

    // ---------------- Conversas ----------------

    suspend fun publicKeyOf(id: String): ByteArray {
        publicKeys[id]?.let { return it }
        val snap = db().collection("users").document(id).get().await()
        if (!snap.exists()) throw ChatException(ChatError.NotFound)
        val text = snap.getString("publicKey") ?: throw ChatException(ChatError.Generic)
        val key = Base64.decode(text, Base64.NO_WRAP)
        publicKeys[id] = key
        return key
    }

    /** Abre (ou cria, como pedido pendente) a conversa com um ID. Devolve o id da conversa. */
    suspend fun startChat(otherId: String): String {
        val me = myId() ?: throw ChatException(ChatError.Generic)
        if (otherId == me) throw ChatException(ChatError.Self)
        val uid = ensureSession()

        val otherSnap = db().collection("users").document(otherId).get().await()
        if (!otherSnap.exists()) throw ChatException(ChatError.NotFound)
        val otherUid = otherSnap.getString("uid") ?: throw ChatException(ChatError.Generic)

        val members = listOf(me, otherId).sorted()
        val uids = members.map { if (it == me) uid else otherUid }
        val chatId = members.joinToString("_")
        val ref = db().collection("chats").document(chatId)
        if (!ref.get().await().exists()) {
            ref.set(
                mapOf(
                    "members" to members,
                    "memberUids" to uids,
                    "requester" to me,
                    "requesterUid" to uid,
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        return chatId
    }

    suspend fun acceptChat(chatId: String) {
        db().collection("chats").document(chatId).update("status", "accepted").await()
    }

    /** Recusa um pedido: bloqueia o outro ID e apaga a conversa. */
    suspend fun blockAndDelete(chatId: String, otherId: String) {
        val me = myId() ?: throw ChatException(ChatError.Generic)
        db().collection("users").document(me).collection("blocks").document(otherId)
            .set(mapOf("at" to FieldValue.serverTimestamp())).await()
        deleteChat(chatId)
    }

    suspend fun deleteChat(chatId: String) {
        val messages = db().collection("chats").document(chatId).collection("messages")
        try {
            messages.get().await().documents.chunked(400).forEach { part ->
                val batch = db().batch()
                part.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        } catch (e: Exception) {
            // pedido ainda pendente (sem permissão para listar): as mensagens expiram sozinhas
        }
        db().collection("chats").document(chatId).delete().await()
    }

    fun listenChats(uid: String, myId: String, onChange: (List<ChatSummary>) -> Unit): ListenerRegistration =
        db().collection("chats").whereArrayContains("memberUids", uid).addSnapshotListener { snap, _ ->
            if (snap != null) {
                onChange(snap.documents.mapNotNull { toSummary(it, myId) }.sortedByDescending { it.createdAt })
            }
        }

    suspend fun fetchChats(uid: String, myId: String): List<ChatSummary> =
        db().collection("chats").whereArrayContains("memberUids", uid).get().await()
            .documents.mapNotNull { toSummary(it, myId) }

    suspend fun fetchMessages(chatId: String): List<RawMessage> =
        db().collection("chats").document(chatId).collection("messages")
            .orderBy("ts").limitToLast(30).get().await().documents.mapNotNull { toRaw(it) }

    private fun toSummary(doc: DocumentSnapshot, myId: String): ChatSummary? {
        val members = (doc.get("members") as? List<*>)?.filterIsInstance<String>() ?: return null
        val other = members.firstOrNull { it != myId } ?: return null
        return ChatSummary(
            chatId = doc.id,
            otherId = other,
            status = doc.getString("status") ?: "pending",
            requester = doc.getString("requester") ?: "",
            createdAt = doc.getTimestamp("createdAt", ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L
        )
    }

    fun listenMessages(chatId: String, onChange: (List<RawMessage>) -> Unit): ListenerRegistration =
        db().collection("chats").document(chatId).collection("messages")
            .orderBy("ts")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, _ ->
                if (snap != null) {
                    onChange(snap.documents.mapNotNull { toRaw(it) })
                }
            }

    private fun toRaw(doc: DocumentSnapshot): RawMessage? {
        val from = doc.getString("from") ?: return null
        val box = (doc.get("box") as? Map<*, *>)
            ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
            ?.toMap() ?: return null
        val ts = doc.getTimestamp("ts", ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        val expire = doc.getTimestamp("expireAt")?.toDate()?.time ?: (ts + DEFAULT_TTL_MS)
        return RawMessage(doc.id, from, ts, box, expire, pending = doc.metadata.hasPendingWrites())
    }

    // ---------------- Mensagens ----------------

    /** Cifra no aparelho (para o destinatário e para você) e envia. */
    suspend fun send(chatId: String, otherId: String, content: Content, ttlSeconds: Long = 0L) {
        val me = myId() ?: throw ChatException(ChatError.Generic)
        val myPublic = myPublicKey() ?: throw ChatException(ChatError.Generic)
        ensureSession()
        val otherPublic = publicKeyOf(otherId)

        val aad = aadFor(chatId, me)
        val bytes = ChatCodec.encode(content).toByteArray()
        val box = mapOf(
            me to Crypto.encryptFor(bytes, myPublic, aad),
            otherId to Crypto.encryptFor(bytes, otherPublic, aad)
        )
        db().collection("chats").document(chatId).collection("messages").add(
            mapOf(
                "from" to me,
                "ts" to FieldValue.serverTimestamp(),
                "box" to box,
                "expireAt" to Timestamp(
                    Date(System.currentTimeMillis() + if (ttlSeconds > 0) ttlSeconds * 1000 else DEFAULT_TTL_MS)
                )
            )
        ).await()
    }

    /** Mensagem temporária: expira antes do prazo padrão (folga de 1 dia para relógios diferentes). */
    fun isTemporary(raw: RawMessage): Boolean = raw.expireMs - raw.tsMs < DEFAULT_TTL_MS - 24L * 60 * 60 * 1000

    /** Apaga uma mensagem do servidor, ou seja, para os dois. */
    suspend fun deleteMessage(chatId: String, messageId: String) {
        db().collection("chats").document(chatId).collection("messages").document(messageId).delete().await()
    }

    /** Abre uma mensagem recebida (ou enviada por você). Devolve null se não for possível. */
    fun open(chatId: String, raw: RawMessage): Content? {
        if (raw.meta.isNotEmpty()) return ChatCodec.decode(raw.meta)
        val me = myId() ?: return null
        val privateKey = SecureStore.get("priv") ?: return null
        val box = raw.box[me] ?: return null
        val plain = Crypto.decrypt(box, privateKey, aadFor(chatId, raw.from)) ?: return null
        return ChatCodec.decode(plain.decodeToString())
    }

    // ---------------- Direito de acesso / portabilidade ----------------

    /** Reúne o que existe sobre você no servidor, com as mensagens já abertas, em um JSON. */
    suspend fun exportData(): String {
        val me = myId() ?: throw ChatException(ChatError.Generic)
        val uid = ensureSession()
        val profile = db().collection("users").document(me).get().await()

        val root = JSONObject()
        root.put("id", me)
        root.put("createdAt", profile.getTimestamp("createdAt")?.toDate()?.time ?: 0L)
        root.put("consentVersion", profile.getLong("consentVersion") ?: 0L)
        root.put("consentAt", profile.getTimestamp("consentAt")?.toDate()?.time ?: 0L)

        val chatsArray = JSONArray()
        val chats = db().collection("chats").whereArrayContains("memberUids", uid).get().await()
        for (chat in chats.documents) {
            val item = JSONObject()
            item.put("chat", chat.id)
            item.put("status", chat.getString("status") ?: "")
            val messages = JSONArray()
            try {
                val docs = chat.reference.collection("messages").orderBy("ts").get().await().documents
                for (doc in docs) {
                    val raw = toRaw(doc) ?: continue
                    val plain = SecureStore.get("priv")?.let { key ->
                        raw.box[me]?.let { Crypto.decrypt(it, key, aadFor(chat.id, raw.from)) }
                    }
                    messages.put(
                        JSONObject().put("from", raw.from).put("time", raw.tsMs)
                            .put("content", plain?.decodeToString() ?: JSONObject.NULL)
                    )
                }
            } catch (e: Exception) {
                // conversa pendente: sem mensagens para exportar
            }
            item.put("messages", messages)
            chatsArray.put(item)
        }
        root.put("chats", chatsArray)
        return root.toString(2)
    }
}
