package com.ordeliduarte.walksound.data

/** Troca o tamanho das imagens do YouTube Music por uma versão grande (capa em boa qualidade). */
object ImageUrls {
    private val sizeSuffix = Regex("=w\\d+-h\\d+")
    private val squareSuffix = Regex("=s\\d+")

    fun large(url: String?): String? {
        if (url == null) return null
        if (!url.contains("googleusercontent.com") && !url.contains("ggpht.com")) return url
        return when {
            sizeSuffix.containsMatchIn(url) -> sizeSuffix.replace(url, "=w1000-h1000")
            squareSuffix.containsMatchIn(url) -> squareSuffix.replace(url, "=s1000")
            else -> url
        }
    }
}
