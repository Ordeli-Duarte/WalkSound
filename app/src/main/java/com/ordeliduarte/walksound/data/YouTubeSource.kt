package com.ordeliduarte.walksound.data

import com.ordeliduarte.walksound.R
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Um artista encontrado na busca. */
data class ArtistItem(val name: String, val url: String, val thumbnail: String?)

/** Um álbum encontrado na busca. */
data class AlbumItem(val name: String, val url: String, val artist: String, val thumbnail: String?)

/**
 * ÚNICO ponto do app que fala com o YouTube Music.
 * Se o YouTube mudar algo e a busca ou a reprodução quebrarem,
 * o conserto costuma ser só atualizar a versão do NewPipeExtractor
 * (app/build.gradle.kts) ou ajustar este arquivo.
 */
object YouTubeSource {

    private var ready = false
    private val urlCache = ConcurrentHashMap<String, Pair<Long, String>>()
    private const val CACHE_MS = 4 * 60 * 60 * 1000L // links de áudio expiram em algumas horas

    @Synchronized
    private fun ensureInit() {
        if (!ready) {
            NewPipe.init(WalkDownloader(), Localization("pt", "BR"), ContentCountry("BR"))
            ready = true
        }
    }

    /** Escolhe a maior imagem da lista. */
    private fun bestThumb(images: List<Image>?): String? {
        if (images.isNullOrEmpty()) return null
        val sized = images.filter { it.height > 0 }
        return (sized.maxByOrNull { it.height } ?: images.last()).url
    }

    private fun StreamInfoItem.toTrack() = Track(
        url = url,
        title = name,
        artist = uploaderName ?: "",
        durationSec = duration,
        thumbnail = bestThumb(thumbnails)
    )

    private fun handler(query: String, filter: String) =
        ServiceList.YouTube.searchQHFactory.fromQuery(query, listOf(filter), "")

    /** Busca músicas. Chamar fora da thread principal. */
    fun search(query: String): List<Track> {
        ensureInit()
        val info = SearchInfo.getInfo(ServiceList.YouTube, handler(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS))
        return info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toTrack() }
    }

    /**
     * Busca no YouTube comum, mostrando só o que parece música. O YouTube não informa a
     * categoria nos resultados, então a escolha é pelo título, canal e duração.
     */
    fun searchVideos(query: String): List<Track> {
        ensureInit()
        val info = SearchInfo.getInfo(ServiceList.YouTube, handler(query, YoutubeSearchQueryHandlerFactory.VIDEOS))
        return info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toTrack() }.filter { looksLikeMusic(it) }
    }

    private val musicWords = Regex(
        "official|oficial|\\baudio\\b|áudio|music video|videoclipe|\\bclipe\\b|lyric|\\bletra\\b|visualizer|\\bfeat\\b|\\bft\\.|remix|ao vivo|\\blive\\b|acústico|acoustic|cover",
        RegexOption.IGNORE_CASE
    )
    private val notMusicWords = Regex(
        "podcast|entrevista|interview|react|tutorial|gameplay|review|trailer|epis[oó]dio|\\baula\\b|not[ií]cia",
        RegexOption.IGNORE_CASE
    )

    private fun looksLikeMusic(track: Track): Boolean {
        if (track.durationSec !in 60L..720L) return false
        if (notMusicWords.containsMatchIn(track.title)) return false
        return track.artist.endsWith(" - Topic") || track.artist.endsWith("VEVO", ignoreCase = true) ||
            musicWords.containsMatchIn(track.title)
    }

    /** Dados do link e se o YouTube o trata como música. */
    fun linkInfo(url: String): Pair<Track, Boolean> {
        ensureInit()
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val track = Track(info.url, info.name, info.uploaderName ?: "", info.duration, bestThumb(info.thumbnails))
        val music = url.contains("music.youtube.com", ignoreCase = true) ||
            track.artist.endsWith(" - Topic") ||
            info.category.equals("Music", ignoreCase = true) || info.category.equals("Música", ignoreCase = true)
        return track to music
    }

    /** Busca músicas em várias páginas (para a página do artista). */
    fun searchSongsPaged(query: String, pages: Int = 3): List<Track> {
        ensureInit()
        val service = ServiceList.YouTube
        val h = handler(query, YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
        val first = SearchInfo.getInfo(service, h)
        val out = ArrayList<Track>()
        out += first.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toTrack() }
        var next = first.nextPage
        var count = 1
        while (next != null && count < pages) {
            try {
                val page = SearchInfo.getMoreItems(service, h, next)
                out += page.items.filterIsInstance<StreamInfoItem>().map { it.toTrack() }
                next = page.nextPage
            } catch (e: Exception) {
                break
            }
            count++
        }
        return out.distinctBy { it.url }
    }

    /** Busca artistas parecidos com o texto digitado. */
    fun searchArtists(query: String, limit: Int = 5): List<ArtistItem> {
        ensureInit()
        val info = SearchInfo.getInfo(ServiceList.YouTube, handler(query, YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS))
        return info.relatedItems.filterIsInstance<ChannelInfoItem>().take(limit)
            .map { ArtistItem(it.name, it.url, bestThumb(it.thumbnails)) }
    }

    /** Busca álbuns. */
    fun searchAlbums(query: String): List<AlbumItem> {
        ensureInit()
        val info = SearchInfo.getInfo(ServiceList.YouTube, handler(query, YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS))
        return info.relatedItems.filterIsInstance<PlaylistInfoItem>()
            .map { AlbumItem(it.name, it.url, it.uploaderName ?: "", bestThumb(it.thumbnails)) }
    }

    /** Lista as músicas de uma playlist ou álbum (até [max]). Devolve o nome e as músicas. */
    fun playlistTracks(url: String, max: Int = 300): Pair<String, List<Track>> {
        ensureInit()
        val service = ServiceList.YouTube
        val info = PlaylistInfo.getInfo(service, url)
        val tracks = ArrayList<Track>()
        tracks += info.relatedItems.map { it.toTrack() }
        var next = info.nextPage
        while (next != null && tracks.size < max) {
            try {
                val page = PlaylistInfo.getMoreItems(service, url, next)
                tracks += page.items.map { it.toTrack() }
                next = page.nextPage
            } catch (e: Exception) {
                break
            }
        }
        return info.name to tracks.distinctBy { it.url }.take(max)
    }

    /** Devolve o link do melhor áudio disponível. Chamar fora da thread principal. */
    fun audioUrl(videoUrl: String): String {
        val cached = urlCache[videoUrl]
        if (cached != null && System.currentTimeMillis() - cached.first < CACHE_MS) {
            return cached.second
        }
        ensureInit()
        val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
        val streams = info.audioStreams.filter { it.isUrl }
        val progressive = streams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        val best = (progressive.ifEmpty { streams }).maxByOrNull { it.averageBitrate }
            ?: throw IOException(ErrorText.get(R.string.err_no_audio, "No audio available for this song"))
        urlCache[videoUrl] = System.currentTimeMillis() to best.content
        return best.content
    }
}

/** Página de um artista: foto, músicas e álbuns. */
data class ArtistData(
    val name: String,
    val photo: String?,
    val songs: List<Track>,
    val albums: List<AlbumItem>
)

object ArtistRepo {
    private val cache = ConcurrentHashMap<String, ArtistData>()

    /** Monta a página do artista a partir do nome. Chamar fora da thread principal. */
    fun load(name: String): ArtistData {
        val key = name.lowercase()
        cache[key]?.let { return it }

        val artists = try {
            YouTubeSource.searchArtists(name, 3)
        } catch (e: Exception) {
            emptyList()
        }
        val best = artists.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: artists.firstOrNull()
        val displayName = best?.name ?: name

        val songs = YouTubeSource.searchSongsPaged(displayName, 3)
        val ownSongs = songs.filter { it.artist.contains(displayName, ignoreCase = true) }
        val albums = try {
            YouTubeSource.searchAlbums(displayName).filter { it.artist.contains(displayName, ignoreCase = true) }
        } catch (e: Exception) {
            emptyList()
        }

        val data = ArtistData(
            name = displayName,
            photo = ImageUrls.large(best?.thumbnail),
            songs = if (ownSongs.size >= 3) ownSongs else songs,
            albums = albums
        )
        cache[key] = data
        return data
    }
}
