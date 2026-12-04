package com.neckfors.storealert

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

const val DOWNLOAD_URL = "https://github.com/neckfors/store-alert/releases"

private fun toast(a: MainActivity, text: String) = Toast.makeText(a, text, Toast.LENGTH_SHORT).show()

private fun addPerson(a: MainActivity, number: String, name: String) {
    val clean = number.filter { it.isDigit() || it == '+' }
    if (clean.count(Char::isDigit) < 3) return toast(a, t("Not a phone number", "Inte ett telefonnummer"))
    if (Store.person(clean) != null) return toast(a, t("Already in the list", "Finns redan"))
    Store.blocked.removeAll { samePhone(it, clean) }
    Store.people.add(Person(clean, name.ifEmpty { clean }))
    Store.save()
}

private fun invite(a: MainActivity, number: String) = a.startActivity(
    Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra(
        "sms_body",
        t("Get the Alert app so we can alert each other: ", "Hämta appen så att vi kan larma varandra: ") + DOWNLOAD_URL,
    ),
)

@Composable
private fun AddDialog(a: MainActivity, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    // The picker grants access to the one chosen entry, so no contacts permission is needed.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data ?: return@rememberLauncherForActivityResult
        a.contentResolver.query(uri, arrayOf(Phone.NUMBER, Phone.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) {
                number = it.getString(0).orEmpty()
                name = it.getString(1).orEmpty()
            }
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(t("Add person", "Lägg till person")) },
        text = {
            Column {
                TextButton({ pick.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }) { Text(t("From contacts", "Från kontakter")) }
                Field(t("Name", "Namn"), name) { name = it }
                Field(t("Phone number", "Telefonnummer"), number, KeyboardType.Phone) { number = it }
            }
        },
        confirmButton = { TextButton({ addPerson(a, number, name.trim()); close() }) { Text("OK") } },
        dismissButton = { TextButton(close) { Text(t("Cancel", "Avbryt")) } },
    )
}

@Composable
fun PeopleScreen(a: MainActivity) = Page {
    var adding by remember { mutableStateOf(false) }
    var grouping by remember { mutableStateOf(false) }
    Title(t("People", "Personer"))
    Body {
        Store.people.forEach { p ->
            val sub = listOfNotNull(
                t("gets my alerts", "får mina larm").takeIf { p.gets },
                t("can alarm me", "kan larma mig").takeIf { p.canAlarm },
                t("no app (text only)", "ingen app (bara sms)").takeIf { !p.hasApp },
            ).joinToString(" · ")
            Line(p.name, sub, "›") { a.go(Route.PersonPage(p.number)) }
        }
        if (Store.people.isEmpty()) Note(t("Nobody yet.", "Ingen än."))
        if (Store.groups.isNotEmpty()) Section(t("Groups", "Grupper"))
        Store.groups.forEach { g ->
            Line(g.name, g.numbers.mapNotNull { Store.person(it)?.name }.joinToString(), "›") { a.go(Route.GroupPage(g.name)) }
        }
    }
    BigButton(t("+ Person", "+ Person"), Green) { adding = true }
    BigButton(t("+ Group", "+ Grupp")) { grouping = true }
    if (Store.ready) Tabs(a) else BigButton(t("Done", "Klar")) { a.back() }
    if (adding) AddDialog(a) { adding = false }
    if (grouping) Ask(t("Group name", "Gruppens namn")) { name ->
        grouping = false
        if (name != null && Store.groups.none { it.name == name }) {
            Store.groups.add(Group(name, mutableListOf()))
            Store.save()
            a.go(Route.GroupPage(name))
        }
    }
}

@Composable
fun GroupScreen(a: MainActivity, name: String) = Page {
    val g = Store.groups.firstOrNull { it.name == name } ?: return@Page
    Title(g.name)
    Body {
        Store.people.forEach { p ->
            val inside = g.numbers.any { samePhone(it, p.number) }
            Toggle(p.name, inside) { on ->
                if (on) g.numbers.add(p.number) else g.numbers.removeAll { samePhone(it, p.number) }
                Store.save()
            }
        }
    }
    BigButton(t("Remove group", "Ta bort gruppen"), DeepRed) {
        Store.groups.remove(g)
        if (Store.prefs.sendTo == g.name) Store.prefs.sendTo = ""
        Store.save()
        a.back()
    }
    BigButton(t("Done", "Klar")) { a.back() }
}

/** Lets the user choose a sound; the result is its address, empty for the default. */
@Composable
fun SoundRow(label: String, current: String, change: (String) -> Unit) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            change(uri?.toString().orEmpty())
        }
    }
    Line(label, value = (if (current.isEmpty()) t("Default", "Standard") else t("Chosen", "Vald")) + " ›") {
        pick.launch(
            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false),
        )
    }
}

@Composable
fun PersonScreen(a: MainActivity, number: String) = Page {
    val p = Store.person(number) ?: return@Page
    var renaming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    fun set(change: Person.() -> Unit) {
        p.change()
        Store.save()
    }
    Title(p.name)
    Note(p.number)
    Body {
        Line(t("Name", "Namn"), value = "${p.name} ›") { renaming = true }
        Toggle(t("Gets my alerts", "Får mina larm"), p.gets) { set { gets = it } }
        Toggle(t("Can alarm me", "Kan larma mig"), p.canAlarm) { set { canAlarm = it } }
        Toggle(t("Loud even on silent", "Högt även på ljudlöst"), p.loud) { set { loud = it } }
        Toggle(
            t("May ask for my location", "Får fråga efter min plats"), p.mayLocate,
            t("Answered without tapping", "Besvaras utan att du trycker"),
        ) { set { mayLocate = it } }
        Toggle(t("Has the app", "Har appen"), p.hasApp, t("Off: gets plain texts only", "Av: får bara vanliga sms")) { set { hasApp = it } }
        SoundRow(t("Alarm sound", "Larmljud"), p.sound) { set { sound = it } }
        Line(t("Send test alert", "Skicka testlarm"), t("Rings 20 seconds on their phone", "Ringer 20 sekunder hos dem")) {
            transmit(a, p.number, Wire(Kind.TEST, newId(), Store.prefs.name, t("Test alarm", "Testlarm")))
            toast(a, t("Test sent", "Test skickat"))
        }
        Line(
            t("Test hidden texts", "Testa dolda sms"),
            t("Needed for the help code. A notice appears when the answer arrives.", "Behövs för hjälpkoden. En notis visas när svaret kommer."),
        ) {
            transmit(a, p.number, Wire(Kind.HIDDEN_PING, newId(), Store.prefs.name, "ping"), hidden = true)
            toast(a, t("Sent", "Skickat"))
        }
        Line(t("Where are you?", "Var är du?"), t("Asks for their position", "Frågar efter deras position")) {
            askWhere(a, p.number)
            a.go(Route.Follow(p.number))
        }
        Line(t("Invite", "Bjud in"), t("Text them the download link", "Sms:a nedladdningslänken")) { invite(a, p.number) }
    }
    BigButton(t("Remove", "Ta bort"), DeepRed) { removing = true }
    BigButton(t("Done", "Klar")) { a.back() }
    if (renaming) Ask(t("Name", "Namn"), p.name) { renaming = false; if (it != null) set { name = it } }
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text(t("Remove ${p.name}?", "Ta bort ${p.name}?")) },
        confirmButton = {
            TextButton({
                removing = false
                Store.groups.forEach { g -> g.numbers.removeAll { samePhone(it, p.number) } }
                Store.incoming.removeAll { samePhone(it.number, p.number) }
                Store.people.remove(p)
                a.back()
                Store.save()
            }) { Text(t("Remove", "Ta bort")) }
        },
        dismissButton = { TextButton({ removing = false }) { Text(t("Cancel", "Avbryt")) } },
    )
}

@Composable
fun HistoryScreen(a: MainActivity) = Page {
    Title(t("History", "Historik"))
    Body {
        Store.history.forEachIndexed { i, e ->
            Line(e.title, listOf(dayAndClock(e.at), e.detail).filter { it.isNotEmpty() }.joinToString(" · "), if (e.pos != null) t("Map ›", "Karta ›") else "") {
                if (e.pos != null) a.go(Route.HistoryMap(i))
            }
        }
        if (Store.history.isEmpty()) Note(t("Nothing yet.", "Inget än."))
    }
    if (Store.history.isNotEmpty()) BigButton(t("Clear history", "Rensa historik")) {
        Store.history.clear()
        Store.save()
    }
    Tabs(a)
}

@Composable
fun HistoryMapScreen(a: MainActivity, index: Int) = Page {
    val e = Store.history.getOrNull(index) ?: return@Page
    val pos = e.pos ?: return@Page
    Title(e.title, 20)
    Note(dayAndClock(e.at))
    MapView(listOf(pos), Locator.current(a), Modifier.fillMaxWidth().weight(1f))
    BigButton(t("Directions", "Vägbeskrivning"), Green) { directions(a, pos) }
    BigButton(t("Back", "Tillbaka")) { a.back() }
}
