package com.neckfors.alert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

object Notifications {
    const val ALARM_ID = 1
    const val GUARD_ID = 3
    private const val ANSWER_ID = 4
    private const val ALARM = "alarm"
    private const val INFO = "info"
    private const val GUARD = "guard"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun channels(c: Context) {
        // Silent channel: AlarmService plays the sound itself, on the alarm volume.
        val alarm = NotificationChannel(ALARM, t("Alarm", "Larm"), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val info = NotificationChannel(INFO, t("Answers and messages", "Svar och meddelanden"), NotificationManager.IMPORTANCE_HIGH)
        val guard = NotificationChannel(GUARD, t("Ready and sharing", "Redo och delning"), NotificationManager.IMPORTANCE_LOW).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager(c).createNotificationChannels(listOf(alarm, info, guard))
    }

    private fun builder(c: Context, channel: String) = Notification.Builder(c, channel)
        .setSmallIcon(R.drawable.ic_bell).setVisibility(Notification.VISIBILITY_PUBLIC)

    private fun open(c: Context, intent: Intent, key: String): PendingIntent = PendingIntent.getActivity(
        c, 0, intent.setData(Uri.parse("open:${Uri.encode(key)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS,
    )

    private fun home(c: Context) = open(c, MainActivity.intent(c, MainActivity.QUIET), "home")

    private fun action(label: String, intent: PendingIntent) = Notification.Action.Builder(null, label, intent).build()

    private fun call(c: Context, number: String) = action(
        t("Call", "Ring"),
        PendingIntent.getActivity(c, 0, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), FLAGS),
    )

    private fun coming(c: Context, number: String) = action(
        t("I'm coming", "Jag kommer"),
        PendingIntent.getForegroundService(
            c, 1, AlarmService.comingIntent(c, number).setData(Uri.parse("coming:${Uri.encode(number)}")), FLAGS,
        ),
    )

    fun title(s: Incoming) = when (s.state) {
        InState.FORCED -> t("${s.name} IS IN DANGER", "${s.name} ÄR I FARA")
        InState.LOST -> t("Lost contact with ${s.name}", "Tappat kontakten med ${s.name}")
        else -> "${s.name}: ${s.warning.ifEmpty { s.text }}"
    }

    fun alarm(c: Context, s: Incoming?): Notification {
        val number = s?.number.orEmpty()
        val screen = open(c, AlarmActivity.intent(c, number), "alarm$number")
        val b = builder(c, ALARM)
            .setContentTitle(s?.let(::title) ?: t("Alert", "Larm"))
            .setContentText(if (s?.state == InState.FORCED) t("The cancel was forced", "Avbrytningen var tvingad") else t("Tap to open", "Tryck för att öppna"))
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
        contactPhoto(c, number)?.let(b::setLargeIcon)
        if (s != null && s.state == InState.ALARM) b.addAction(coming(c, number))
        return b.build()
    }

    /** Looks the same when idle and after either code. */
    fun guard(c: Context, countdown: Int): Notification {
        fun service(action: String) = PendingIntent.getForegroundService(c, 2, GuardService.intent(c, action), FLAGS)
        val s = Outgoing.visible
        val b = builder(c, GUARD).setOngoing(true).setContentIntent(home(c))
        if (android.os.Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        when {
            countdown >= 0 -> b.setContentTitle(t("Sending in $countdown", "Skickar om $countdown"))
                .setContentText(Store.prefs.message)
                .addAction(action(t("CANCEL", "AVBRYT"), service(GuardService.CANCEL)))
            s != null -> b.setContentTitle(
                if (s.share) t("Sharing your location", "Delar din plats") else t("Alert is active", "Larmet är aktivt"),
            ).setContentText(s.targets.joinToString { it.name })
                .addAction(action(t("Stop (code)", "Stoppa (kod)"), open(c, MainActivity.intent(c, MainActivity.CODE), "code")))
            else -> {
                b.setContentTitle(t("Ready to alert", "Redo att larma"))
                if (Store.ready) b.addAction(action(Store.prefs.message, service(GuardService.SEND)))
            }
        }
        return b.build()
    }

    private fun post(c: Context, tag: String?, id: Int, n: Notification) = manager(c).notify(tag, id, n)

    fun info(c: Context, title: String, text: String, number: String?) {
        val intent = if (number == null) home(c) else open(c, MainActivity.intent(c, MainActivity.FOLLOW, number), "follow$number")
        val b = builder(c, INFO).setContentTitle(title).setContentText(text).setContentIntent(intent).setAutoCancel(true)
        number?.let { contactPhoto(c, it) }?.let(b::setLargeIcon)
        post(c, number ?: title, 10, b.build())
    }

    fun cancelled(c: Context, s: Incoming) = info(c, t("${s.name} is OK", "${s.name} är OK"), t("Cancelled with code.", "Avbrutet med kod."), s.number)

    fun missed(c: Context, s: Incoming) {
        if (s.test) return
        val b = builder(c, INFO).setContentTitle(t("Missed: ${title(s)}", "Missat: ${title(s)}"))
            .setContentText(clock(s.startedAt)).setAutoCancel(true)
            .setContentIntent(open(c, AlarmActivity.intent(c, s.number), "missed${s.number}"))
        contactPhoto(c, s.number)?.let(b::setLargeIcon)
        if (s.state != InState.FORCED) b.addAction(call(c, s.number)).addAction(coming(c, s.number))
        post(c, s.number, 11, b.build())
    }

    fun answer(c: Context, name: String, text: String) =
        post(c, name, ANSWER_ID, builder(c, INFO).setContentTitle(name).setContentText(text).setContentIntent(home(c)).setAutoCancel(true).build())

    fun clearAnswers(c: Context) = manager(c).activeNotifications.filter { it.id != GUARD_ID && it.id != ALARM_ID }
        .filter { it.id == ANSWER_ID || it.id == 12 }.forEach { manager(c).cancel(it.tag, it.id) }

    fun sendFailed(c: Context, target: Target) = post(
        c, target.number, 12,
        builder(c, INFO).setContentTitle(t("Alert to ${target.name} not sent", "Larmet till ${target.name} skickades inte"))
            .setContentText(t("Retry or call.", "Försök igen eller ring.")).setContentIntent(home(c))
            .addAction(call(c, target.number)).build(),
    )

    fun unknown(c: Context, number: String) = post(
        c, number, 13,
        builder(c, INFO).setContentTitle(t("Alert from unknown number", "Larm från okänt nummer"))
            .setContentText(number).setContentIntent(home(c)).setAutoCancel(true).build(),
    )

    fun where(c: Context, p: Person, id: String) = post(
        c, p.number, 14,
        builder(c, INFO).setContentTitle(t("${p.name} asks where you are", "${p.name} undrar var du är"))
            .setContentText(t("Tap to answer.", "Tryck för att svara.")).setAutoCancel(true)
            .setContentIntent(open(c, MainActivity.intent(c, MainActivity.WHERE, p.number).putExtra("id", id), "where${p.number}"))
            .build(),
    )
}
