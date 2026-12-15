package com.ordeliduarte.walksound.chat

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.tasks.await
import java.util.UUID

/** Canal de texto; com [parent], é um tópico dentro de outro canal. */
data class Channel(val id: String, val name: String, val parent: String)

data class Group(
    val id: String,
    val name: String,
    val owner: String,
    val members: List<String>,
    val channels: List<Channel>,
    val keys: Map<String, String>
)

data class GroupMessage(val id: String, val from: String, val content: Content?)

/** Grupos no Firestore. As mensagens são cifradas com uma chave que só os membros recebem. */
object GroupRepository {
    private fun groups() = FirebaseFirestore.getInstance().collection("groups")
    private fun messages(groupId: String, channelId: String) =
        groups().document(groupId).collection("channels").document(channelId).collection("messages")

    private fun keyAad(groupId: String) = "group|$groupId".toByteArray()
    private fun messageAad(groupId: String, channelId: String, from: String) = "$groupId|$channelId|$from".toByteArray()

    private fun me() = ChatRepository.myId() ?: throw ChatException(ChatError.Generic)

    private suspend fun uidOf(id: String): String =
        FirebaseFirestore.getInstance().collection("users").document(id).get().await().getString("uid")
            ?: throw ChatException(ChatError.NotFound)

    /** Abre a chave do grupo com a minha chave privada. */
    fun groupKey(group: Group): ByteArray? {
        val box = group.keys[ChatRepository.myId()] ?: return null
        val private = SecureStore.get("priv") ?: return null
        return Crypto.decrypt(box, private, keyAad(group.id))
    }

    private fun toGroup(doc: DocumentSnapshot): Group? {
        val members = (doc.get("members") as? List<*>)?.filterIsInstance<String>() ?: return null
        val channels = (doc.get("channels") as? Map<*, *>).orEmpty().mapNotNull { (id, value) ->
            val map = value as? Map<*, *> ?: return@mapNotNull null
            Channel(id.toString(), map["name"].toString(), map["parent"]?.toString().orEmpty())
        }.sortedBy { it.name.lowercase() }
        val keys = (doc.get("keys") as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to it.value.toString() }
        return Group(doc.id, doc.getString("name").orEmpty(), doc.getString("owner").orEmpty(), members, channels, keys)
    }

    fun listen(uid: String, onError: () -> Unit, onChange: (List<Group>) -> Unit): ListenerRegistration =
        groups().whereArrayContains("memberUids", uid).addSnapshotListener { snap, error ->
            if (error != null) onError()
            if (snap != null) onChange(snap.documents.mapNotNull { toGroup(it) }.sortedBy { it.name.lowercase() })
        }

    suspend fun create(name: String, others: List<String>) {
        val uid = ChatRepository.ensureSession()
        val me = me()
        val ref = groups().document()
        val key = Crypto.newGroupKey()
        val members = listOf(me) + others
        val keys = members.associateWith { Crypto.encryptFor(key, ChatRepository.publicKeyOf(it), keyAad(ref.id)) }
        ref.set(
            mapOf(
                "name" to name,
                "owner" to me,
                "ownerUid" to uid,
                "members" to members,
                "memberUids" to listOf(uid) + others.map { uidOf(it) },
                "keys" to keys,
                "channels" to mapOf("geral" to mapOf("name" to "geral", "parent" to "")),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun addMember(group: Group, id: String) {
        val key = groupKey(group) ?: throw ChatException(ChatError.Generic)
        val box = Crypto.encryptFor(key, ChatRepository.publicKeyOf(id), keyAad(group.id))
        groups().document(group.id).update(
            "members", FieldValue.arrayUnion(id),
            "memberUids", FieldValue.arrayUnion(uidOf(id)),
            "keys.$id", box
        ).await()
    }

    /** O dono remove alguém, ou a própria pessoa sai. */
    suspend fun removeMember(groupId: String, id: String) {
        groups().document(groupId).update(
            "members", FieldValue.arrayRemove(id),
            "memberUids", FieldValue.arrayRemove(uidOf(id)),
            "keys.$id", FieldValue.delete()
        ).await()
    }

    suspend fun delete(group: Group) {
        group.channels.forEach { channel ->
            messages(group.id, channel.id).get().await().documents.chunked(400).forEach { part ->
                val batch = FirebaseFirestore.getInstance().batch()
                part.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
        groups().document(group.id).delete().await()
    }

    /** Antes de excluir a conta: apaga os grupos que criei e sai dos outros. */
    suspend fun leaveAll(uid: String) {
        val me = me()
        groups().whereArrayContains("memberUids", uid).get().await().documents.mapNotNull { toGroup(it) }.forEach {
            if (it.owner == me) delete(it) else removeMember(it.id, me)
        }
    }

    suspend fun addChannel(groupId: String, name: String, parent: String) {
        val id = UUID.randomUUID().toString().take(8)
        groups().document(groupId)
            .update(FieldPath.of("channels", id), mapOf("name" to name, "parent" to parent)).await()
    }

    fun listenMessages(group: Group, channelId: String, onChange: (List<GroupMessage>) -> Unit): ListenerRegistration {
        val key = groupKey(group)
        return messages(group.id, channelId).orderBy("ts").addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            onChange(snap.documents.mapNotNull { doc ->
                val from = doc.getString("from") ?: return@mapNotNull null
                val box = doc.getString("box") ?: return@mapNotNull null
                val plain = key?.let { Crypto.unseal(it, box, messageAad(group.id, channelId, from)) }
                GroupMessage(doc.id, from, plain?.let { ChatCodec.decode(it.decodeToString()) })
            })
        }
    }

    suspend fun send(group: Group, channelId: String, content: Content) {
        ChatRepository.ensureSession()
        val me = me()
        val key = groupKey(group) ?: throw ChatException(ChatError.Generic)
        val box = Crypto.seal(key, ChatCodec.encode(content).toByteArray(), messageAad(group.id, channelId, me))
        messages(group.id, channelId).add(
            mapOf("from" to me, "ts" to FieldValue.serverTimestamp(), "box" to box)
        ).await()
    }

    suspend fun deleteMessage(groupId: String, channelId: String, id: String) {
        messages(groupId, channelId).document(id).delete().await()
    }
}
