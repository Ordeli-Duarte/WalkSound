package com.ordeliduarte.walksound.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.core.app.NotificationCompat
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.settings.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Mensagens não lidas e notificações. */
object ChatAlerts {
    /** O app está na tela? */
    var visible = false
    /** Conversa aberta na tela. */
    var openChatId: String? = null

    private const val JOB_ID = 4201

    private fun local(context: Context) = context.getSharedPreferences("chat_local", Context.MODE_PRIVATE)

    /** Só o que aparece como balão conta como mensagem nova. */
    fun isMessage(content: Content?): Boolean = when (content) {
        is Content.Text, is Content.Song, is Content.PlaylistShare -> true
        is Content.FilePart -> content.index == 0
        else -> false
    }

    fun markRead(context: Context, chatId: String, upTo: Long) {
        val prefs = local(context)
        if (upTo > prefs.getLong("read:$chatId", 0L)) prefs.edit().putLong("read:$chatId", upTo).apply()
        context.getSystemService(NotificationManager::class.java).cancel(chatId.hashCode())
    }

    /** Conta as não lidas e avisa da mais recente, uma única vez. */
    fun check(context: Context, chat: ChatSummary, me: String, raws: List<RawMessage>, cache: HashMap<String, Content?>): Int {
        val prefs = local(context)
        var since = prefs.getLong("readSince", 0L)
        if (since == 0L) {
            since = System.currentTimeMillis()
            prefs.edit().putLong("readSince", since).apply()
        }
        val readUpTo = prefs.getLong("read:${chat.chatId}", since)
        val now = System.currentTimeMillis()
        val unread = raws.filter { it.from != me && it.tsMs > readUpTo && it.expireMs > now }.mapNotNull { raw ->
            val content = cache[raw.id] ?: ChatRepository.open(chat.chatId, raw)?.also { cache[raw.id] = it }
            if (isMessage(content)) raw to content else null
        }
        val latest = unread.lastOrNull()
        if (latest != null && !(visible && openChatId == chat.chatId) && !ChatNotifySettings.isMuted(context, chat.chatId) && latest.first.tsMs > prefs.getLong("notified:${chat.chatId}", 0L)) {
            prefs.edit().putLong("notified:${chat.chatId}", latest.first.tsMs).apply()
            notify(context, chat, latest.second, unread.size)
        }
        return unread.size
    }

    private fun circular(file: java.io.File): Bitmap? {
        val source = BitmapFactory.decodeFile(file.path) ?: return null
        val side = minOf(source.width, source.height)
        val result = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(side / 2f, side / 2f, side / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(source, (side - source.width) / 2f, (side - source.height) / 2f, paint)
        return result
    }

    private fun savedName(context: Context, key: String, otherId: String): String? = try {
        JSONObject(local(context).getString(key, "{}") ?: "{}").optString(otherId, "").ifEmpty { null }
    } catch (e: Exception) {
        null
    }

    private fun notify(context: Context, chat: ChatSummary, content: Content?, count: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = ChatNotifySettings.channel(context, chat.chatId)
        val name = savedName(context, "nick", chat.otherId) ?: savedName(context, "pname", chat.otherId)
            ?: Crypto.formatId(chat.otherId)
        // Com o bloqueio do app ligado, o texto não aparece na notificação
        val locked = context.getSharedPreferences(SettingsViewModel.PREFS, Context.MODE_PRIVATE).getBoolean("app_lock", false)
        val generic = context.getString(R.string.notif_new_message)
        val text = if (locked) generic else when (content) {
            is Content.Text -> content.text
            is Content.Song -> "♪ " + content.track.title
            is Content.PlaylistShare -> content.name
            is Content.FilePart -> content.name
            else -> generic
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val intent = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
        val photo = circular(ChatMedia.peerPhoto(context, chat.otherId))
        val sender = Person.Builder().setName(name)
            .apply { if (photo != null) setIcon(IconCompat.createWithBitmap(photo)) }
            .build()
        val notification = NotificationCompat.Builder(context, channel)
            .setStyle(
                NotificationCompat.MessagingStyle(Person.Builder().setName(context.getString(R.string.group_you)).build())
                    .addMessage(text, System.currentTimeMillis(), sender)
            )
            .setLargeIcon(photo)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(name)
            .setContentText(text)
            .setNumber(count)
            .setAutoCancel(true)
            .setContentIntent(intent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // Android antigo não tem canais: som e vibração vão na própria notificação
            .setSound(ChatNotifySettings.sound(context, chat.chatId))
            .setVibrate(ChatNotifySettings.pattern(context, chat.chatId))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        try {
            manager.notify(chat.chatId.hashCode(), notification)
        } catch (e: SecurityException) {
            // permissão de notificação negada
        }
    }

    /** Verifica mensagens de tempos em tempos com o app fechado (mínimo do Android: 15 min). */
    fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB_ID) != null) return
        scheduler.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, ChatSyncJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60 * 1000L)
                .build()
        )
    }

    fun cancel(context: Context) = context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
}

class ChatSyncJob : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        job = CoroutineScope(Dispatchers.IO).launch {
            try {
                SecureStore.init(application)
                if (!ChatAlerts.visible && ChatRepository.isAvailable(applicationContext) && ChatRepository.hasAccount()) {
                    val uid = ChatRepository.ensureSession()
                    val me = ChatRepository.myId()!!
                    ChatRepository.fetchChats(uid, me).filter { !it.isPending }.forEach { chat ->
                        val raws = ChatRepository.fetchMessages(chat.chatId)
                        ChatArchive.merge(applicationContext, chat.chatId, raws)
                        ChatAlerts.check(applicationContext, chat, me, raws, HashMap())
                    }
                }
            } catch (e: Exception) {
                // tenta de novo no próximo ciclo
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        return false
    }
}
