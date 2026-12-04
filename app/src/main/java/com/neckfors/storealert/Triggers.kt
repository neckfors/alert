package com.neckfors.storealert

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.RemoteViews

private fun sendIntent(c: Context) = MainActivity.intent(c, MainActivity.SEND)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

private fun sendPending(c: Context) = PendingIntent.getActivity(
    c, 5, sendIntent(c), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/** One big button on the home screen; starts the countdown. */
class AlertWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(c.packageName, R.layout.widget)
        views.setTextViewText(R.id.button, Store.prefs.message)
        views.setOnClickPendingIntent(R.id.button, sendPending(c))
        manager.updateAppWidget(ids, views)
    }
}

class AlertTile : TileService() {
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(sendPending(this))
        else @Suppress("DEPRECATION") startActivityAndCollapse(sendIntent(this))
    }
}

/** After a restart or update: continue sharing, the ready button and the watch for lost contact. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        GuardService.refresh(c)
        Watchdog.schedule(c)
    }
}
