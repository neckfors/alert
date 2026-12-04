package com.neckfors.alert

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
private fun TwoButtons(a: String, onA: () -> Unit, b: String, onB: () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    BigButton(a, Color.Transparent, modifier = Modifier.weight(1f), size = 15, onClick = onA)
    BigButton(b, Color.Transparent, modifier = Modifier.weight(1f), size = 15, onClick = onB)
}

private fun position(s: Incoming, mine: Pos?, now: Long): String {
    val p = s.points.lastOrNull() ?: return t("No position", "Ingen position")
    val away = mine?.let { "${Locator.metres(p.pos, it)} m · " }.orEmpty()
    return away + t("position ${ago(p.at, now)} old", "position ${ago(p.at, now)} gammal") +
        (s.battery?.let { t(" · battery $it %", " · batteri $it %") }.orEmpty())
}

/** The full-screen page while ringing: alert, forced cancel or lost contact. */
@Composable
fun AlarmScreen(s: Incoming, now: Long, close: () -> Unit, openMap: () -> Unit) {
    val c = LocalContext.current
    val mine = Locator.current(c)
    val last = s.points.lastOrNull()?.pos
    val forced = s.state == InState.FORCED
    val lost = s.state == InState.LOST
    Page(if (forced) Color.Black else DeepRed) {
        when {
            forced -> {
                Note(t("FORCED CANCEL", "TVINGAD AVBRYTNING"), Bad)
                Avatar(s.number, s.name, 72)
                Title(t("${s.name} is in danger", "${s.name} är i fara"), 34, Bad)
                Title(t("Do NOT call or text", "Ring och sms:a INTE"), 22)
                Note(t("Someone made ${s.name} cancel. Go there or call 112.", "Någon tvingade ${s.name} att avbryta. Åk dit eller ring 112."))
                if (s.warning.isNotEmpty()) Note(s.warning, Waiting)
            }
            lost -> {
                Title(t("Lost contact with ${s.name}", "Tappat kontakten med ${s.name}"), 30)
                Note(t("No update since ${clock(s.lastAt)}.", "Ingen uppdatering sedan ${clock(s.lastAt)}."), Color.White)
            }
            else -> {
                Note((if (s.test) "TEST · " else t("ALERT · ", "LARM · ")) + clock(s.startedAt), Color.White)
                Avatar(s.number, s.name, 96)
                Title(s.name, 36)
                Title(s.warning.ifEmpty { s.text }, 28)
            }
        }
        Body {
            MapView(s.points.map { it.pos }, mine, Modifier.fillMaxWidth().height(220.dp), stale = lost)
            Note(position(s, mine, now), Color.White)
            s.extra.takeLast(3).forEach { Note(it, Color.White) }
        }
        val ringing = AlarmService.ringing.value == s.number
        when {
            forced -> {
                BigButton(t("Call 112", "Ring 112"), Red, height = 80, size = 24) { dial(c, "112") }
                if (last != null) BigButton(t("Directions", "Vägbeskrivning")) { directions(c, last) }
                if (ringing) BigButton(t("Silence sound", "Tysta ljudet"), Color.Transparent) { AlarmService.silence(c, s.number) }
                else BigButton(t("Close", "Stäng"), Color.Transparent, onClick = close)
            }
            lost -> {
                if (last != null) BigButton(t("Directions to last position", "Väg till senaste position"), Color.White, DeepRed) { directions(c, last) }
                TwoButtons(t("Call ${s.name}", "Ring ${s.name}"), { dial(c, s.number) }, t("Call 112", "Ring 112"), { dial(c, "112") })
                BigButton(t("Close", "Stäng"), Color.Transparent) { AlarmService.stop(c, s.number); close() }
            }
            else -> {
                BigButton(t("I'm coming", "Jag kommer"), Color.White, DeepRed, height = 80, size = 24) {
                    reply(c, s.number, Kind.COMING)
                    if (s.test) close() else openMap()
                }
                TwoButtons(
                    t("Call ${s.name}", "Ring ${s.name}"), { AlarmService.silence(c, s.number); dial(c, s.number) },
                    t("Can't come", "Kan inte"), { reply(c, s.number, Kind.CANT); close() },
                )
                if (ringing) BigButton(t("Silence sound", "Tysta ljudet"), Color.Transparent) { AlarmService.silence(c, s.number) }
                else BigButton(t("Close", "Stäng"), Color.Transparent, onClick = close)
            }
        }
    }
}

/** Following someone: live map after answering, or their sharing, or the cancel. */
@Composable
fun FollowScreen(a: MainActivity, number: String, now: Long) {
    val s = Store.following(number)
    if (s == null) {
        Page {
            Spacer(Modifier.weight(1f))
            Note(t("Nothing to show yet. Waiting for their answer.", "Inget att visa än. Väntar på svar."))
            Spacer(Modifier.weight(1f))
            BigButton("OK") { a.back() }
        }
        return
    }
    if (s.state == InState.FORCED || s.state == InState.LOST) return AlarmScreen(s, now, a::back) {}
    val mine = Locator.current(a)
    val last = s.points.lastOrNull()?.pos
    Page {
        Avatar(s.number, s.name, 56)
        Title(s.name)
        when {
            s.state == InState.CANCELLED -> {
                Title(t("${s.name} is OK", "${s.name} är OK"), color = Good)
                Note(t("Cancelled with code ${clock(s.endedAt)}.", "Avbrutet med kod ${clock(s.endedAt)}."))
            }
            s.answer == Kind.COMING -> Note(t("${s.name} was told you're coming", "${s.name} vet att du kommer"), Good)
            else -> Note("${s.text} · ${clock(s.startedAt)}")
        }
        MapView(s.points.map { it.pos }, mine, Modifier.fillMaxWidth().weight(1f))
        Line(
            position(s, mine, now),
            last?.let { t("Accuracy ${it.acc} m", "Noggrannhet ${it.acc} m") }.orEmpty(),
            if (s.live) t("Ask for update", "Be om uppdatering") else "",
        ) { if (s.live) askWhere(a, number) }
        s.extra.takeLast(3).forEach { Note(it, Color.White) }
        if (s.state == InState.ALARM) BigButton(t("I'm coming", "Jag kommer"), Red) { reply(a, number, Kind.COMING) }
        if (last != null) BigButton(t("Directions", "Vägbeskrivning"), Green) { directions(a, last) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(t("Call ${s.name}", "Ring ${s.name}"), modifier = Modifier.weight(1f), size = 15) { dial(a, number) }
            if (s.live && s.answer == Kind.COMING) {
                BigButton(t("I've arrived", "Jag är framme"), modifier = Modifier.weight(1f), size = 15) { reply(a, number, Kind.ARRIVED) }
            } else if (s.live && s.state != InState.SHARE) {
                BigButton(t("In 15 min", "Om 15 min"), modifier = Modifier.weight(1f), size = 15) { reply(a, number, Kind.COMING, 15) }
            }
        }
        BigButton(t("Stop following", "Sluta följa"), Color.Transparent, size = 15) {
            Store.incoming.remove(s)
            Store.save()
            Watchdog.schedule(a)
            a.home()
        }
    }
}

@Composable
fun UnknownScreen(a: MainActivity) = Page {
    val (number, body) = Store.unknown ?: return@Page
    Spacer(Modifier.weight(1f))
    Title(number)
    Wire.parse(body)?.let { Note(it.text, Color.White) }
    Note(
        t(
            "sent you an alert, but isn't in your list. Nothing rings until you allow it.",
            "skickade ett larm men finns inte i din lista. Inget ringer förrän du tillåter det.",
        ),
    )
    Spacer(Modifier.weight(1f))
    BigButton(t("Allow and add", "Tillåt och lägg till"), Green) { allowUnknown(a) }
    BigButton(t("Ignore", "Ignorera")) { Store.unknown = null; Store.save() }
    BigButton(t("Block", "Blockera"), Color.Transparent) {
        Store.blocked.add(number)
        Store.unknown = null
        Store.save()
    }
}

@Composable
fun WhereScreen(a: MainActivity, number: String, id: String) = Page {
    val p = Store.person(number)
    Spacer(Modifier.weight(1f))
    Avatar(number, p?.name ?: number, 96)
    Title(t("${p?.name ?: number} asks where you are", "${p?.name ?: number} undrar var du är"))
    Spacer(Modifier.weight(1f))
    if (p != null) BigButton(t("Send my position", "Skicka min position"), Green) { sharePosition(a, p, id); a.home() }
    BigButton(t("Not now", "Inte nu")) { a.home() }
}
