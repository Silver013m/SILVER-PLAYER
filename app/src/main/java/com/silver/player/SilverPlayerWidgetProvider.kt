package com.silver.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

@androidx.media3.common.util.UnstableApi
class SilverPlayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> updateWidget(context, manager, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_TOGGLE_PLAYBACK) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        try {
            val token = SessionToken(
                appContext,
                ComponentName(appContext, PlaybackService::class.java)
            )
            val future = MediaController.Builder(appContext, token).buildAsync()
            future.addListener({
                try {
                    val controller = future.get()
                    if (controller.isPlaying) controller.pause() else controller.play()
                } catch (_: Exception) {
                    // The service may not be available yet; the app can still be opened from the widget.
                } finally {
                    MediaController.releaseFuture(future)
                    pendingResult.finish()
                }
            }, Runnable::run)
        } catch (_: Exception) {
            pendingResult.finish()
        }
    }

    private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_silver_player)

        val launch = Intent(context, MainActivity::class.java)
        val launchPending = PendingIntent.getActivity(
            context, id, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.silver_widget_root, launchPending)

        val toggle = Intent(context, SilverPlayerWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE_PLAYBACK
        }
        val togglePending = PendingIntent.getBroadcast(
            context, id + PLAYBACK_REQUEST_CODE_OFFSET, toggle,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.silver_widget_play_pause, togglePending)
        manager.updateAppWidget(id, views)
    }

    companion object {
        private const val ACTION_TOGGLE_PLAYBACK = "com.silver.player.action.TOGGLE_PLAYBACK"
        private const val PLAYBACK_REQUEST_CODE_OFFSET = 10000
    }
}
