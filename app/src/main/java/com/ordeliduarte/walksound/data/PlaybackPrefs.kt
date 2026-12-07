package com.ordeliduarte.walksound.data

import android.content.Context
import android.content.SharedPreferences

/** Opções de reprodução (valem para o serviço de áudio e para as telas). */
object PlaybackPrefs {

    private lateinit var prefs: SharedPreferences

    @Synchronized
    fun init(context: Context) {
        if (!::prefs.isInitialized) {
            prefs = context.applicationContext.getSharedPreferences("playback", Context.MODE_PRIVATE)
        }
    }

    /** Deixa o volume parecido entre as músicas. */
    var normalize: Boolean
        get() = prefs.getBoolean("normalize", true)
        set(value) = prefs.edit().putBoolean("normalize", value).apply()

    /** Quando a fila acaba, continua com músicas parecidas. */
    var smartQueue: Boolean
        get() = prefs.getBoolean("smart_queue", true)
        set(value) = prefs.edit().putBoolean("smart_queue", value).apply()

    /** Segundos de transição suave (0 = desligada). */
    var fadeSeconds: Int
        get() = prefs.getInt("fade_s", 0)
        set(value) = prefs.edit().putInt("fade_s", value).apply()
}
