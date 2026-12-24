package com.ordeliduarte.walksound.data

import android.content.Context
import androidx.annotation.StringRes

/**
 * Textos de erro no idioma do app, para as camadas que não têm acesso a um Context
 * (baixar o áudio, falar com o YouTube). Sem Context ainda, cai no texto em inglês.
 */
object ErrorText {
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun get(@StringRes id: Int, fallback: String, vararg args: Any): String =
        appContext?.getString(id, *args) ?: String.format(fallback, *args)
}
