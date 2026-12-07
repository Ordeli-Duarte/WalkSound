package com.ordeliduarte.walksound.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.ordeliduarte.walksound.MainActivity
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.player.PlaybackService

/** O que o widget mostra agora (atualizado pelo serviço de reprodução). */
object WidgetState {
    @Volatile var title: String = ""
    @Volatile var artist: String = ""
    @Volatile var playing: Boolean = false
    @Volatile var cover: Bitmap? = null

    fun reset() {
        title = ""
        artist = ""
        playing = false
        cover = null
    }
}

object WalkWidget {
    const val ACTION_TOGGLE = "com.ordeliduarte.walksound.action.TOGGLE"
    const val ACTION_NEXT = "com.ordeliduarte.walksound.action.NEXT"
    const val ACTION_PREVIOUS = "com.ordeliduarte.walksound.action.PREVIOUS"

    /** Redesenha todos os widgets na tela inicial. */
    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, WalkWidgetProvider::class.java))
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, build(context))
    }

    fun build(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_player)

        views.setTextViewText(R.id.widget_title, WidgetState.title.ifEmpty { "WalkSound" })
        views.setTextViewText(R.id.widget_artist, WidgetState.artist.removeSuffix(" - Topic"))
        val cover = WidgetState.cover
        if (cover != null) {
            views.setImageViewBitmap(R.id.widget_cover, cover)
        } else {
            views.setImageViewResource(R.id.widget_cover, R.drawable.widget_cover_placeholder)
        }
        views.setImageViewResource(
            R.id.widget_play,
            if (WidgetState.playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )

        views.setOnClickPendingIntent(R.id.widget_prev, serviceIntent(context, ACTION_PREVIOUS, 1))
        views.setOnClickPendingIntent(R.id.widget_play, serviceIntent(context, ACTION_TOGGLE, 2))
        views.setOnClickPendingIntent(R.id.widget_next, serviceIntent(context, ACTION_NEXT, 3))

        val open = PendingIntent.getActivity(
            context,
            4,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        views.setOnClickPendingIntent(R.id.widget_cover, open)
        views.setOnClickPendingIntent(R.id.widget_info, open)
        return views
    }

    private fun serviceIntent(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getService(
            context,
            code,
            Intent(context, PlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}

class WalkWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetManager.updateAppWidget(appWidgetIds, WalkWidget.build(context))
    }
}
