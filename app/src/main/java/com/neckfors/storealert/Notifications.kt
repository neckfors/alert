package com.neckfors.storealert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Notifications {
    const val ALARM_ID = 1
    private const val INFO_ID = 2
    private const val ALARM = "alarm"
    private const val INFO = "info"

    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun channels(c: Context) {
        // Silent channel: AlarmService plays the sound itself, on the alarm volume.
        val alarm = NotificationChannel(ALARM, "Alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val info = NotificationChannel(INFO, "Answers and errors", NotificationManager.IMPORTANCE_HIGH)
        manager(c).createNotificationChannels(listOf(alarm, info))
    }

    fun alarm(c: Context, msg: Msg): Notification {
        channels(c)
        val screen = PendingIntent.getActivity(
            c, 0,
            Intent(c, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val coming = PendingIntent.getForegroundService(
            c, 1, AlarmService.comingIntent(c),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(c, ALARM)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(if (msg == Msg.NOW) "COME NOW" else "Come by when you can")
            .setContentText("Alert from the store")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(Notification.Action.Builder(null, "I'm coming", coming).build())
            .build()
    }

    private fun info(c: Context, title: String, text: String) {
        channels(c)
        val open = PendingIntent.getActivity(
            c, 2,
            Intent(c, MainActivity::class.java).putExtra(MainActivity.NO_COUNTDOWN, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager(c).notify(
            INFO_ID,
            Notification.Builder(c, INFO).setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(title).setContentText(text)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    fun coming(c: Context) = info(c, "On the way", "Answered ${clock(System.currentTimeMillis())}")
    fun falseAlarm(c: Context) = info(c, "False alarm", "All is fine, no need to come.")
    fun missed(c: Context) = info(c, "Unanswered alert", "The store sent an alert at ${clock(Store(c).lastAlertAt)}.")
    fun sendFailed(c: Context) = info(c, "Message NOT sent", "Call instead.")
}
