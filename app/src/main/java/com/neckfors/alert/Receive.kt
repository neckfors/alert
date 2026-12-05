package com.neckfors.alert

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Handles every message from another phone. */
fun receive(c: Context, from: String, w: Wire) {
    if (Store.blocked.any { samePhone(it, from) }) return
    val person = Store.person(from)
    if (person == null) {
        if (w.kind == Kind.ALERT || w.kind == Kind.SHARE) {
            Store.unknown = from to w.encode()
            Store.save()
            Notifications.unknown(c, from)
        }
        return
    }
    when (w.kind) {
        Kind.ALERT, Kind.SHARE, Kind.TEST -> started(c, person, w)
        Kind.LOCATION -> followed(person, w)?.let { s ->
            if (s.state == InState.LOST) s.state = InState.ANSWERED
            apply(s, w)
            Watchdog.schedule(c)
        }
        Kind.CANCEL -> cancelled(c, person, w)
        Kind.WRONG_CODE -> followed(person, w)?.let { s ->
            s.warning = w.text
            Store.save()
            ring(c, person, s)
        }
        Kind.COMING, Kind.CANT, Kind.ARRIVED -> answered(c, person, w)
        Kind.OTHER_COMING, Kind.NOTE -> followed(person, w)?.let { s ->
            s.extra.add("${clock(System.currentTimeMillis())} ${w.text}")
            apply(s, w)
            Notifications.info(c, s.name, w.text, s.number)
        }
        Kind.WHERE -> asked(c, person, w)
        Kind.HIDDEN_PING -> transmit(c, from, Wire(Kind.HIDDEN_OK, w.id, t("Hidden texts work.", "Dolda sms fungerar.")))
        Kind.HIDDEN_OK -> Notifications.info(c, person.name, t("Hidden texts work both ways.", "Dolda sms fungerar åt båda håll."), null)
    }
}

private fun followed(p: Person, w: Wire) = Store.following(p.number)?.takeIf { it.id == w.id && it.live }

private fun apply(s: Incoming, w: Wire) {
    s.lastAt = System.currentTimeMillis()
    w.battery?.let { s.battery = it }
    if (w.kind != Kind.OTHER_COMING) {
        w.pos?.let { s.points.add(Point(it, s.lastAt)) }
        while (s.points.size > 100) s.points.removeAt(0)
    }
    if (w.kind == Kind.LOCATION || w.kind == Kind.ALERT || w.kind == Kind.SHARE) w.extra?.let { s.interval = it }
    Store.save()
}

private fun fresh(p: Person, id: String): Incoming {
    Store.incoming.removeAll { samePhone(it.number, p.number) }
    return Incoming(p.number, id, p.name).also { Store.incoming.add(0, it) }
}

private fun started(c: Context, p: Person, w: Wire) {
    val old = followed(p, w)
    val s = old ?: fresh(p, w.id)
    s.text = w.text
    s.test = w.kind == Kind.TEST
    if (w.kind == Kind.SHARE && s.state != InState.FORCED) s.state = InState.SHARE
    apply(s, w)
    Watchdog.schedule(c)
    // Only the sender's own code ends a forced cancel, not anything sent after it.
    if (old?.state == InState.FORCED) {
        if (w.kind == Kind.ALERT) ring(c, p, s)
        return
    }
    if (old == null) Store.log("${p.name}: ${w.text}", "", w.pos)
    if (w.kind == Kind.SHARE || !p.canAlarm) {
        Notifications.info(c, p.name, w.text, s.number)
    } else {
        s.state = InState.ALARM
        s.answer = null
        Store.save()
        ring(c, p, s)
    }
}

private fun ring(c: Context, p: Person, s: Incoming) {
    if (p.canAlarm) AlarmService.start(c, s.number) else Notifications.info(c, p.name, s.warning.ifEmpty { s.text }, s.number)
}

private fun cancelled(c: Context, p: Person, w: Wire) {
    val forced = CancelMarker.isForced(w.id, w.extra ?: 0)
    val known = Store.following(p.number)?.takeIf { it.id == w.id }
    if (forced) {
        // Even if the alert itself never arrived, this must get through.
        val s = known ?: fresh(p, w.id)
        s.state = InState.FORCED
        s.test = false
        if (s.interval == 0) s.interval = Store.prefs.interval
        s.lastAt = System.currentTimeMillis()
        Store.log(t("${p.name}: FORCED CANCEL", "${p.name}: TVINGAD AVBRYTNING"), "", s.points.lastOrNull()?.pos)
        Watchdog.schedule(c)
        ring(c, p, s)
        return
    }
    val s = known ?: return
    s.state = InState.CANCELLED
    s.endedAt = System.currentTimeMillis()
    Store.log(t("${p.name} is OK", "${p.name} är OK"), t("Cancelled with code", "Avbrutet med kod"))
    AlarmService.stop(c, s.number)
    Notifications.cancelled(c, s)
    Watchdog.schedule(c)
}

private fun answered(c: Context, p: Person, w: Wire) {
    val s = Store.session
    if (s?.forced == true) return
    // An answer to a test, or one arriving after the alert ended, is only shown.
    if (s == null || s.id != w.id) return Notifications.answer(c, p.name, w.text)
    val target = s.targets.firstOrNull { samePhone(it.number, p.number) } ?: return
    target.state = when (w.kind) {
        Kind.COMING -> TargetState.COMING
        Kind.CANT -> TargetState.CANT
        else -> TargetState.ARRIVED
    }
    target.at = System.currentTimeMillis()
    w.pos?.let { target.pos = it }
    Store.log("${p.name}: ${w.text}", "", w.pos)
    Notifications.answer(c, p.name, w.text)
    buzz(c, longArrayOf(0, 300, 150, 300))
    if (w.kind == Kind.COMING) {
        val tell = Wire(Kind.OTHER_COMING, s.id, t("${p.name} is coming.", "${p.name} kommer."))
        s.targets.filter { it !== target && it.hasApp }.forEach { transmit(c, it.number, tell) }
    }
}

/** "Where are you?" Answered at once during my alert or for people allowed to ask. */
private fun asked(c: Context, p: Person, w: Wire) {
    val s = Store.session
    if (s != null && s.share && s.targets.any { samePhone(it.number, p.number) }) {
        Outgoing.update(c, s.targets.first { samePhone(it.number, p.number) }.number)
    } else if (p.mayLocate) {
        sharePosition(c, p, w.id)
    } else {
        Notifications.where(c, p, w.id)
    }
}

fun sharePosition(c: Context, p: Person, id: String) {
    val pos = Locator.current(c) ?: return
    transmit(c, p.number, Wire(Kind.SHARE, id, t("Here I am.", "Här är jag."), pos, battery(c)))
}

fun askWhere(c: Context, number: String, id: String = Store.following(number)?.id ?: newId()) =
    transmit(c, number, Wire(Kind.WHERE, id, t("Where are you?", "Var är du?")))

/** My answer to someone else's alert. Never sent after a forced cancel: it would show on their phone. */
fun reply(c: Context, number: String, kind: Kind, minutes: Int = 0) {
    val s = Store.following(number) ?: return
    AlarmService.stop(c, s.number)
    if (s.state == InState.FORCED) return
    val text = when (kind) {
        Kind.COMING -> if (minutes > 0) t("I'm coming in $minutes min.", "Jag kommer om $minutes min.") else t("I'm coming.", "Jag kommer.")
        Kind.CANT -> t("I can't come.", "Jag kan inte komma.")
        else -> t("I've arrived.", "Jag är framme.")
    }
    s.answer = kind
    if (s.state != InState.CANCELLED) s.state = InState.ANSWERED
    Store.save()
    if (s.number.isNotEmpty()) transmit(c, s.number, Wire(kind, s.id, text, Locator.current(c)))
}

/** The unknown sender was allowed: add them and handle what they sent. */
fun allowUnknown(c: Context) {
    val (number, body) = Store.unknown ?: return
    Store.unknown = null
    val w = Wire.parse(body) ?: return
    Store.people.add(Person(number, number).apply { gets = false })
    Store.save()
    receive(c, number, w)
}

/** Warns when someone who was sending updates goes quiet: phone off, app removed or no signal. */
class Watchdog : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        Store.incoming.filter { watched(it) && now >= due(it) }.forEach { s ->
            val wasShare = s.state == InState.SHARE
            if (s.state != InState.FORCED) s.state = InState.LOST
            s.interval = 0
            s.warning = t("Lost contact", "Tappat kontakten")
            Store.log(t("Lost contact with ${s.name}", "Tappat kontakten med ${s.name}"), "", s.points.lastOrNull()?.pos)
            val p = Store.person(s.number) ?: return@forEach
            if (wasShare) Notifications.info(c, s.name, s.warning, s.number) else ring(c, p, s)
        }
        schedule(c)
    }

    companion object {
        private fun watched(s: Incoming) = s.live && s.interval > 0 && !s.test
        private fun due(s: Incoming) = s.lastAt + lostAfterMillis(s.interval)

        fun schedule(c: Context) {
            val alarms = c.getSystemService(AlarmManager::class.java)
            val intent = PendingIntent.getBroadcast(
                c, 0, Intent(c, Watchdog::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            alarms.cancel(intent)
            val next = Store.incoming.filter(::watched).minOfOrNull(::due) ?: return
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
            } catch (e: SecurityException) {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
            }
        }
    }
}
