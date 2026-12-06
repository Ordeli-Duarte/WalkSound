package com.ordeliduarte.walksound.data

import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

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

    /** Busca músicas. Chamar fora da thread principal. */
    fun search(query: String): List<Track> {
        ensureInit()
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            ""
        )
        val info = SearchInfo.getInfo(service, handler)
        return info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { item ->
                Track(
                    url = item.url,
                    title = item.name,
                    artist = item.uploaderName ?: "",
                    durationSec = item.duration,
                    thumbnail = item.thumbnails.lastOrNull()?.url
                )
            }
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
            ?: throw IOException("Nenhum áudio disponível para esta música")
        urlCache[videoUrl] = System.currentTimeMillis() to best.content
        return best.content
    }
}
