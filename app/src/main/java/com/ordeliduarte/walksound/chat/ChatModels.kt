package com.ordeliduarte.walksound.chat

import com.ordeliduarte.walksound.data.Track
import org.json.JSONArray
import org.json.JSONObject

enum class ChatError { NotFound, Self, Unavailable, Generic }

class ChatException(val error: ChatError) : Exception(error.name)

data class NewAccount(val id: String, val accessKey: String)

/** Uma conversa na lista. */
data class ChatSummary(
    val chatId: String,
    val otherId: String,
    val status: String,
    val requester: String,
    val createdAt: Long
) {
    val isPending: Boolean get() = status != "accepted"
}

/** Mensagem como está no servidor (ainda cifrada). */
class RawMessage(
    val id: String,
    val from: String,
    val tsMs: Long,
    val box: Map<String, String>,
    val expireMs: Long,
    /** Só no histórico local: descrição de um arquivo já montado no aparelho. */
    val meta: String = "",
    /** Minha mensagem que ainda não chegou ao servidor (sem internet, por exemplo). */
    val pending: Boolean = false
)

/** O que uma mensagem pode conter (depois de aberta). */
sealed interface Content {
    data class Text(val text: String, val quote: String = "") : Content
    data class Song(val track: Track) : Content
    data class PlaylistShare(val name: String, val tracks: List<Track>) : Content
    data class CollabCreate(val pid: String, val name: String) : Content
    data class CollabAdd(val pid: String, val track: Track) : Content
    data class Background(val style: String) : Content
    /** Liga/desliga as mensagens temporárias da conversa (0 = desligadas). */
    data class Timer(val seconds: Long) : Content
    /** Visto: li tudo até este horário. */
    data class Read(val upTo: Long) : Content
    /** Recebido: as mensagens até este horário já chegaram neste aparelho. */
    data class Delivered(val upTo: Long) : Content
    /** Apagar para todos: some também do histórico do outro aparelho. */
    data class Delete(val ids: List<String>, val fileId: String) : Content
    /** Reação com emoji a uma mensagem; emoji vazio remove a reação. */
    data class Reaction(val targetId: String, val emoji: String) : Content
    /** Pedaço de um arquivo (mensagens têm tamanho limitado). */
    data class FilePart(
        val fileId: String,
        val name: String,
        val mime: String,
        val index: Int,
        val total: Int,
        val data: String
    ) : Content
    /** Nome e foto do perfil (foto em Base64; vazia = sem foto). */
    data class Profile(val name: String, val photo: String) : Content
    /** Foto de fundo que a pessoa escolheu mostrar também para o amigo. */
    data class Wallpaper(val photo: String) : Content
}

/** Mensagem pronta para a tela. */
data class UiMessage(
    val id: String,
    val fromMe: Boolean,
    val tsMs: Long,
    val content: Content?,
    val temporary: Boolean = false,
    /** Arquivo completo, já guardado no aparelho. */
    val file: java.io.File? = null,
    /** Reações: quem reagiu (ID) -> emoji. */
    val reactions: Map<String, String> = emptyMap(),
    /** Só nas minhas mensagens: esperando, enviada, recebida ou vista. */
    val status: MessageStatus? = null
)

enum class MessageStatus { Pending, Sent, Delivered, Seen }

object ChatCodec {

    private const val MAX_PLAYLIST_TRACKS = 60

    private fun trackJson(t: Track) = JSONObject()
        .put("u", t.url).put("n", t.title).put("a", t.artist).put("d", t.durationSec).put("i", t.thumbnail ?: "")

    private fun trackFrom(o: JSONObject) = Track(
        url = o.getString("u"),
        title = o.optString("n", ""),
        artist = o.optString("a", ""),
        durationSec = o.optLong("d", 0L),
        thumbnail = o.optString("i", "").ifEmpty { null }
    )

    fun encode(content: Content): String {
        val o = JSONObject()
        when (content) {
            is Content.Text -> o.put("q", content.quote).put("t", "text").put("x", content.text)
            is Content.Song -> o.put("t", "song").put("k", trackJson(content.track))
            is Content.PlaylistShare -> o.put("t", "plist").put("n", content.name).put(
                "k", JSONArray(content.tracks.take(MAX_PLAYLIST_TRACKS).map { trackJson(it) })
            )
            is Content.CollabCreate -> o.put("t", "ccreate").put("p", content.pid).put("n", content.name)
            is Content.CollabAdd -> o.put("t", "cadd").put("p", content.pid).put("k", trackJson(content.track))
            is Content.Background -> o.put("t", "bg").put("s", content.style)
            is Content.Reaction -> o.put("t", "react").put("m", content.targetId).put("e", content.emoji)
            is Content.Delete -> o.put("t", "del").put("ids", org.json.JSONArray(content.ids)).put("f", content.fileId)
            is Content.Read -> o.put("t", "read").put("u", content.upTo)
            is Content.Delivered -> o.put("t", "delivered").put("u", content.upTo)
            is Content.FilePart -> o.put("t", "file").put("id", content.fileId).put("n", content.name)
                .put("m", content.mime).put("i", content.index).put("c", content.total).put("d", content.data)
            is Content.Timer -> o.put("t", "timer").put("s", content.seconds)
            is Content.Profile -> o.put("t", "profile").put("n", content.name).put("p", content.photo)
            is Content.Wallpaper -> o.put("t", "wall").put("p", content.photo)
        }
        return o.toString()
    }

    fun decode(json: String): Content? = try {
        val o = JSONObject(json)
        when (o.getString("t")) {
            "text" -> Content.Text(o.getString("x"), o.optString("q", ""))
            "song" -> Content.Song(trackFrom(o.getJSONObject("k")))
            "plist" -> {
                val arr = o.getJSONArray("k")
                Content.PlaylistShare(o.optString("n", ""), (0 until arr.length()).map { trackFrom(arr.getJSONObject(it)) })
            }
            "ccreate" -> Content.CollabCreate(o.getString("p"), o.optString("n", ""))
            "cadd" -> Content.CollabAdd(o.getString("p"), trackFrom(o.getJSONObject("k")))
            "bg" -> Content.Background(o.getString("s"))
            "react" -> Content.Reaction(o.getString("m"), o.getString("e").take(16))
            "del" -> o.getJSONArray("ids").let { a ->
                Content.Delete(List(a.length()) { a.getString(it) }, o.optString("f", ""))
            }
            "read" -> Content.Read(o.getLong("u"))
            "delivered" -> Content.Delivered(o.getLong("u"))
            "file" -> Content.FilePart(
                o.getString("id"), o.getString("n").take(80), o.getString("m"),
                o.getInt("i"), o.getInt("c"), o.getString("d")
            )
            "timer" -> Content.Timer(o.getLong("s"))
            "profile" -> Content.Profile(o.getString("n").take(40), o.getString("p"))
            "wall" -> Content.Wallpaper(o.getString("p"))
            else -> null
        }
    } catch (e: Exception) {
        null
    }
}
