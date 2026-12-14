package com.ordeliduarte.walksound.chat

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import com.ordeliduarte.walksound.R

/** Silenciar, som e vibração de cada conversa. */
object ChatNotifySettings {
    private fun prefs(context: Context) = context.getSharedPreferences("chat_notif", Context.MODE_PRIVATE)

    fun isMuted(context: Context, chatId: String) = prefs(context).getBoolean("mute:$chatId", false)
    fun setMuted(context: Context, chatId: String, muted: Boolean) =
        prefs(context).edit().putBoolean("mute:$chatId", muted).apply()

    fun vibrates(context: Context, chatId: String) = prefs(context).getBoolean("vib:$chatId", true)
    fun setVibrates(context: Context, chatId: String, on: Boolean) =
        prefs(context).edit().putBoolean("vib:$chatId", on).apply()

    /** null = sem som. */
    fun sound(context: Context, chatId: String): Uri? {
        val saved = prefs(context).getString("sound:$chatId", null)
            ?: return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        return if (saved.isEmpty()) null else Uri.parse(saved)
    }

    fun setSound(context: Context, chatId: String, uri: Uri?) =
        prefs(context).edit().putString("sound:$chatId", uri?.toString().orEmpty()).apply()

    fun pattern(context: Context, chatId: String): LongArray =
        if (vibrates(context, chatId)) longArrayOf(0, 250, 200, 250) else longArrayOf(0)

    /** O Android não deixa mudar um canal pronto, então cada combinação vira um canal. */
    fun channel(context: Context, chatId: String): String {
        val sound = sound(context, chatId)
        val vibrate = vibrates(context, chatId)
        val prefix = "msg_${chatId}_"
        val id = prefix + "${sound?.toString().hashCode()}_$vibrate"
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.notificationChannels.filter { it.id.startsWith(prefix) && it.id != id }
                .forEach { manager.deleteNotificationChannel(it.id) }
            val channel = NotificationChannel(id, context.getString(R.string.notif_messages), NotificationManager.IMPORTANCE_HIGH)
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
            channel.setSound(sound, attributes)
            channel.enableVibration(vibrate)
            if (vibrate) channel.vibrationPattern = pattern(context, chatId)
            manager.createNotificationChannel(channel)
        }
        return id
    }
}
