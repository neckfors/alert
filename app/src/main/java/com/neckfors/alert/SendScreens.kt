package com.neckfors.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Tabs(a: MainActivity) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    listOf(
        Route.Home to t("Alert", "Larm"), Route.People to t("People", "Personer"),
        Route.History to t("History", "Historik"), Route.Settings to t("Settings", "Inställningar"),
    ).forEach { (route, label) ->
        TextButton({ a.tab(route) }) {
            Text(label, color = if (a.route == route) Color.White else Color.Gray, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun HomeScreen(a: MainActivity, now: Long) = Page {
    Store.incoming.filter { it.live && !it.test && it.number.isNotEmpty() }.forEach { s ->
        Line(Notifications.title(s), ago(s.lastAt, now), "›", subColor = Bad) { a.go(Route.Follow(s.number)) }
    }
    Spacer(Modifier.weight(1f))
    BigButton(Store.prefs.message, Red, height = 220, size = 34) { a.startCountdown() }
    Spacer(Modifier.weight(1f))
    BigButton(t("Only share location", "Dela bara plats")) { a.send(alert = false) }
    val to = Store.recipients()
    Line(
        t("Alerts go to", "Larmet går till"),
        to.joinToString { it.name }.ifEmpty { t("Nobody yet", "Ingen än") },
        t("Change", "Ändra"), subColor = if (to.isEmpty()) Bad else Muted,
    ) { a.go(Route.MyAlert) }
    Tabs(a)
}

@Composable
fun CountdownScreen(a: MainActivity, onCancel: () -> Unit) = Page {
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val locked = Countdown.needsCode
    Title(Store.prefs.message)
    Note(
        t("to ", "till ") + Store.recipients().joinToString { it.name } +
            if (Store.prefs.shareLocation) t(" · with location", " · med plats") else "",
    )
    Spacer(Modifier.weight(1f))
    Title("${Countdown.seconds.intValue}", if (locked) 56 else 110)
    Spacer(Modifier.weight(1f))
    if (locked) {
        if (wrong) Note(t("Wrong code", "Fel kod"), Bad) else Note(t("Your code stops it", "Din kod stoppar"))
        Keypad(code) { edit -> code = edit(code); wrong = false }
        BigButton(t("Stop", "Stoppa"), Green) {
            if (code.length >= 4) {
                if (Outgoing.stopCountdown(a, code) == CodeResult.WRONG) {
                    wrong = true
                    code = ""
                } else a.stopped()
            }
        }
    }
    BigButton(t("Send now", "Skicka nu"), Red) { a.send() }
    if (!locked) BigButton(t("Cancel", "Avbryt"), onClick = onCancel)
}

private fun describe(x: Target, mine: Pos?): Pair<String, Color> {
    val away = x.pos?.let { p -> mine?.let { " · ${Locator.metres(p, it)} m" } }.orEmpty()
    return when (x.state) {
        TargetState.SENDING -> t("Sending…", "Skickar…") to Waiting
        TargetState.SENT -> t("Sent, no answer", "Skickat, inget svar") to Waiting
        TargetState.DELIVERED -> t("Delivered, no answer", "Levererat, inget svar") to Waiting
        TargetState.FAILED -> t("NOT SENT", "EJ SKICKAT") to Bad
        TargetState.COMING -> t("Coming", "Kommer") + " · ${clock(x.at)}$away" to Good
        TargetState.CANT -> t("Can't come", "Kan inte komma") + " · ${clock(x.at)}" to Bad
        TargetState.ARRIVED -> t("Has arrived", "Är framme") + " · ${clock(x.at)}" to Good
    }
}

@Composable
fun SentScreen(a: MainActivity, now: Long) = Page {
    val s = Outgoing.visible
    val c = LocalContext.current
    var writing by remember { mutableStateOf(false) }
    if (s == null) {
        Spacer(Modifier.weight(1f))
        BigButton("OK") { a.home() }
        return@Page
    }
    val mine = Locator.current(c)
    if (s.share) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Blue).clickable { a.go(Route.Code) }.padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(t("● Sharing location · ", "● Delar plats · ") + ago(s.startedAt, now), fontSize = 14.sp)
            Text(t("STOP", "STOPPA"), fontWeight = FontWeight.Bold)
        }
    }
    val coming = s.targets.filter { it.state == TargetState.COMING || it.state == TargetState.ARRIVED }
    val waited = now - s.startedAt
    when {
        coming.isNotEmpty() -> Title(coming.joinToString { it.name } + t(" coming", " kommer"), color = Good)
        s.targets.all { it.state == TargetState.FAILED } -> Title(t("NOT SENT. Call!", "EJ SKICKAT. Ring!"), color = Bad)
        !s.alert -> Title(t("Sharing your location", "Delar din plats"))
        waited > 60_000 -> Title(t("No answer yet. Call!", "Inget svar än. Ring!"), color = Waiting)
        else -> Title(t("Sent ", "Skickat ") + clock(s.startedAt))
    }
    Body {
        s.targets.forEach { x ->
            val (text, color) = describe(x, mine)
            val failed = x.state == TargetState.FAILED
            Line(
                x.name, text, if (failed) t("Retry", "Igen") else t("Call", "Ring"), subColor = color,
                leading = { Avatar(x.number, x.name) },
            ) {
                if (failed) Outgoing.retry(a, x) else dial(a, x.number)
            }
        }
        if (s.share) {
            MapView(listOfNotNull(mine), null, Modifier.fillMaxWidth().height(170.dp))
            if (mine == null) Note(t("Waiting for your position. Is location allowed?", "Väntar på din position. Är plats tillåtet?"), Waiting)
        }
        Section(t("Send a quick note", "Skicka en kort notis"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(t("I'm inside", "Jag är inne"), t("Don't call", "Ring inte")).forEach {
                BigButton(it, modifier = Modifier.weight(1f), size = 13) { Outgoing.note(a, it) }
            }
            BigButton(t("Write…", "Skriv…"), modifier = Modifier.weight(1f), size = 13) { writing = true }
        }
    }
    BigButton(t("Alert again", "Larma igen"), Red) { a.send() }
    BigButton(t("I'm OK (needs code)", "Jag är OK (kräver kod)"), Green) { a.go(Route.Code) }
    if (writing) Ask(t("Note", "Notis")) { writing = false; if (it != null) Outgoing.note(a, it.take(80)) }
}

/** Digits only, so that it works fast and under stress. */
@Composable
fun Keypad(code: String, change: ((String) -> String) -> Unit) {
    Title("●".repeat(code.length).ifEmpty { " " }, 30)
    listOf("123", "456", "789", " 0⌫").forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { key ->
                if (key == ' ') Spacer(Modifier.weight(1f))
                else BigButton("$key", modifier = Modifier.weight(1f), size = 24) {
                    // An edit, not a new value: two quick presses must not overwrite each other.
                    change { if (key == '⌫') it.dropLast(1) else (it + key).take(8) }
                }
            }
        }
    }
}

/** The only way to cancel or stop. Both codes lead to the same next page. */
@Composable
fun CodeScreen(a: MainActivity) = Page {
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Spacer(Modifier.weight(1f))
    Title(t("Enter your code", "Ange din kod"))
    if (wrong) Note(t("Wrong code", "Fel kod"), Bad)
    Spacer(Modifier.weight(1f))
    Keypad(code) { edit -> code = edit(code); wrong = false }
    BigButton("OK", Green) {
        if (code.length >= 4) {
            if (Outgoing.code(a, code) == CodeResult.WRONG) {
                wrong = true
                code = ""
            } else a.done()
        }
    }
    BigButton(t("Back", "Tillbaka"), Color.Transparent) { a.back() }
}

@Composable
fun DoneScreen(text: String, close: () -> Unit) = Page {
    Spacer(Modifier.weight(1f))
    Title(text)
    Spacer(Modifier.weight(1f))
    BigButton(t("Done", "Klar"), onClick = close)
}
