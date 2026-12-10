package com.ordeliduarte.walksound.data

import android.content.Context
import android.content.SharedPreferences

/** Registro local do aceite dos Termos de Uso e da Política de Privacidade. */
object PrivacyPrefs {

    /** Sobe quando os textos mudam de forma relevante (pede novo aceite). */
    const val TERMS_VERSION = 1

    private lateinit var prefs: SharedPreferences

    @Synchronized
    fun init(context: Context) {
        if (!::prefs.isInitialized) {
            prefs = context.applicationContext.getSharedPreferences("privacy", Context.MODE_PRIVATE)
        }
    }

    fun hasAccepted(): Boolean = prefs.getInt("terms", 0) >= TERMS_VERSION

    /** Para qual versão de atualização o usuário já confirmou ter ciência dos riscos de não atualizar. */
    fun updateAcknowledged(version: String): Boolean = prefs.getString("update_ack", "") == version

    fun accept(updateVersion: String? = null) {
        val editor = prefs.edit()
            .putInt("terms", TERMS_VERSION)
            .putLong("terms_at", System.currentTimeMillis())
        if (updateVersion != null) editor.putString("update_ack", updateVersion)
        editor.apply()
    }
}
