package com.ordeliduarte.walksound.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup num arquivo único (.json): playlists, histórico de músicas ouvidas, pesquisas e
 * configurações. Não inclui as músicas baixadas nem a foto de perfil.
 */
object BackupManager {

    private const val APP = "WalkSound"
    private const val FORMAT = 1
    private val PREF_FILES = listOf("settings", "audio", "playback")
    private val SKIP_KEYS = setOf("photo_version")

    fun export(context: Context): String {
        val root = JSONObject()
        root.put("app", APP)
        root.put("format", FORMAT)
        root.put("data", LocalStore.get(context).exportJson())
        val prefs = JSONObject()
        PREF_FILES.forEach { name -> prefs.put(name, prefsToJson(context, name)) }
        root.put("prefs", prefs)
        return root.toString()
    }

    /** Restaura o backup. Devolve false se o arquivo não for um backup válido do WalkSound. */
    fun restore(context: Context, text: String): Boolean {
        return try {
            val root = JSONObject(text)
            if (root.optString("app") != APP) return false
            val data = root.optJSONObject("data") ?: return false
            LocalStore.get(context).importJson(data)
            val prefs = root.optJSONObject("prefs")
            if (prefs != null) {
                PREF_FILES.forEach { name ->
                    prefs.optJSONArray(name)?.let { jsonToPrefs(context, name, it) }
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun prefsToJson(context: Context, name: String): JSONArray {
        val out = JSONArray()
        context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
            if (key in SKIP_KEYS) return@forEach
            val type = when (value) {
                is Boolean -> "b"
                is Int -> "i"
                is Long -> "l"
                is Float -> "f"
                is String -> "s"
                else -> return@forEach
            }
            out.put(JSONObject().put("k", key).put("t", type).put("v", value))
        }
        return out
    }

    private fun jsonToPrefs(context: Context, name: String, items: JSONArray) {
        val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val key = o.getString("k")
            if (key in SKIP_KEYS) continue
            when (o.getString("t")) {
                "b" -> editor.putBoolean(key, o.getBoolean("v"))
                "i" -> editor.putInt(key, o.getInt("v"))
                "l" -> editor.putLong(key, o.getLong("v"))
                "f" -> editor.putFloat(key, o.getDouble("v").toFloat())
                "s" -> editor.putString(key, o.getString("v"))
            }
        }
        editor.apply()
    }
}
