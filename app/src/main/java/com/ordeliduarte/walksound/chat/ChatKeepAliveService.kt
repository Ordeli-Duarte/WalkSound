package com.ordeliduarte.walksound.chat

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.ListenerRegistration
import com.ordeliduarte.walksound.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Mantém o chat ligado em segundo plano: recebe mensagens na hora e termina os envios.
 * O Android exige uma notificação fixa enquanto isso.
 */
class ChatKeepAliveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var chatsListener: ListenerRegistration? = null
    private val watchers = HashMap<String, ListenerRegistration>()
    private val cache = HashMap<String, Content?>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, ongoing(), type)
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (chatsListener == null) listen()
        return START_STICKY
    }

    private fun ongoing(): android.app.Notification {
        ensureChannel(this)
        val open = packageManager.getLaunchIntentForPackage(packageName)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(getString(R.string.keep_text))
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun listen() {
        scope.launch {
            try {
                SecureStore.init(application)
                if (!ChatRepository.isAvailable(applicationContext) || !ChatRepository.hasAccount()) {
                    stopSelf()
                    return@launch
                }
                val uid = ChatRepository.ensureSession()
                val me = ChatRepository.myId() ?: return@launch
                if (chatsListener != null) return@launch
                chatsListener = ChatRepository.listenChats(uid, me) { list ->
                    val accepted = list.filter { !it.isPending }.associateBy { it.chatId }
                    (watchers.keys - accepted.keys).forEach { watchers.remove(it)?.remove() }
                    accepted.values.filter { it.chatId !in watchers }.forEach { chat ->
                        watchers[chat.chatId] = ChatRepository.listenMessages(chat.chatId) { raws ->
                            ChatArchive.merge(applicationContext, chat.chatId, raws)
                            ChatAlerts.check(applicationContext, chat, me, raws, cache)
                            ChatReceipts.delivered(applicationContext, scope, chat, me, raws, cache)
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // sem internet ao iniciar: o verificador periódico cobre
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        chatsListener?.remove()
        watchers.values.forEach { it.remove() }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "keep_alive"
        private const val NOTIFICATION_ID = 4202

        private fun prefs(context: Context) = context.getSharedPreferences("chat_notif", Context.MODE_PRIVATE)

        /** Ligado por padrão. */
        fun isEnabled(context: Context) = prefs(context).getBoolean("background", true)

        fun setEnabled(context: Context, on: Boolean) {
            prefs(context).edit().putBoolean("background", on).apply()
            if (on) start(context) else stop(context)
        }

        fun start(context: Context) {
            if (!isEnabled(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, ChatKeepAliveService::class.java))
            } catch (e: Exception) {
                // o Android pode negar quando o app não está na tela
            }
        }

        private fun ensureChannel(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.keep_title), NotificationManager.IMPORTANCE_MIN)
            )
        }

        /** Abre os ajustes do canal da notificação fixa, onde o usuário pode desligá-la de vez. */
        fun openNotificationSettings(context: Context) {
            ensureChannel(context)
            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (e: Exception) {
                // sem tela de ajustes neste aparelho
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ChatKeepAliveService::class.java))
        }
    }
}

/** Religa o chat depois que o celular reinicia ou o app é atualizado. */
class ChatBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        SecureStore.init(context.applicationContext as android.app.Application)
        if (ChatRepository.hasAccount()) ChatKeepAliveService.start(context)
    }
}
