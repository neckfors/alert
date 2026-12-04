package com.neckfors.alert

import android.Manifest
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

private const val PROJECT_URL = "https://github.com/neckfors/alert"
private const val SUPPORT_URL = "https://paypal.me/neckfors"

fun disclaimer() = t(
    "No guarantee: this app may fail or contain errors. Texts can be delayed or lost, and the phone can stop the app. Do not rely on it for your safety. In an emergency, call 112 or your local number.",
    "Ingen garanti: appen kan sluta fungera eller innehålla fel. Sms kan bli försenade eller försvinna, och telefonen kan stoppa appen. Lita inte på den för din säkerhet. I nödläge, ring 112.",
)

@Composable
private fun SubPage(a: MainActivity, title: String, content: @Composable () -> Unit) = Page {
    Title(title)
    Body { content() }
    BigButton(t("Done", "Klar")) { GuardService.refresh(a); a.back() }
}

@Composable
fun SettingsScreen(a: MainActivity) = Page {
    Title(t("Settings", "Inställningar"))
    Body {
        Line(t("My alert", "Mitt larm"), Store.prefs.message, "›") { a.go(Route.MyAlert) }
        Line(t("Quick triggers", "Snabbstart"), value = "›") { a.go(Route.Triggers) }
        Line(t("Cancel code", "Avbrytningskod"), value = "›") { a.go(Route.CodeSetup) }
        Line(t("Location sharing", "Platsdelning"), value = "›") { a.go(Route.Sharing) }
        Line(t("Incoming alarm", "Inkommande larm"), value = "›") { a.go(Route.Incoming) }
        Line(t("Permissions", "Behörigheter"), value = "›") { a.go(Route.Permissions) }
        Choice("Language / Språk", Store.prefs.swedish, listOf(false to "English", true to "Svenska")) {
            Store.prefs.swedish = it
            Notifications.channels(a)
            GuardService.refresh(a)
        }
        Line(t("Backup", "Säkerhetskopia"), t("Export or import settings", "Exportera eller importera"), "›") { a.go(Route.Backup) }
        Section(t("About", "Om"))
        Line(t("Version ", "Version ") + BuildConfig.VERSION_NAME, t("Check for a new version", "Sök efter ny version"), "›") { openUrl(a, DOWNLOAD_URL) }
        Line(t("Source code", "Källkod"), value = "›") { openUrl(a, PROJECT_URL) }
        Line("♥ " + t("Support the author", "Stöd utvecklaren"), value = "›") { openUrl(a, SUPPORT_URL) }
        Note(disclaimer())
    }
    Tabs(a)
}

@Composable
fun MyAlertScreen(a: MainActivity) = SubPage(a, t("My alert", "Mitt larm")) {
    val p = Store.prefs
    var editing by remember { mutableStateOf(false) }
    val askCall = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (!it) p.autoCall = 0 }
    Line(t("Message", "Meddelande"), value = "${p.message} ›") { editing = true }
    if (editing) Ask(t("Message", "Meddelande"), p.message) { editing = false; if (it != null) p.message = it.take(60) }
    Choice(
        t("Send to", "Skicka till"), p.sendTo,
        listOf("" to t("Everyone who gets my alerts", "Alla som får mina larm")) + Store.groups.map { it.name to it.name },
    ) { p.sendTo = it }
    Choice(t("Countdown", "Nedräkning"), p.countdown, listOf(0 to t("None", "Ingen"), 3 to "3 s", 5 to "5 s", 10 to "10 s")) { p.countdown = it }
    Toggle(t("Share location", "Dela plats"), p.shareLocation) { p.shareLocation = it }
    Choice(
        t("No answer: call first person", "Inget svar: ring första personen"), p.autoCall,
        listOf(0 to t("Off", "Av"), 60 to "60 s", 120 to "2 min"),
        t("While the alert page is open", "Medan larmsidan är öppen"),
    ) {
        p.autoCall = it
        if (it > 0 && !a.granted(Manifest.permission.CALL_PHONE)) askCall.launch(Manifest.permission.CALL_PHONE)
    }
    Toggle(t("Discreet sending", "Diskret"), p.discreet, t("Dim screen, no vibration", "Mörk skärm, ingen vibration")) { p.discreet = it }
}

@Composable
fun TriggersScreen(a: MainActivity) = SubPage(a, t("Quick triggers", "Snabbstart")) {
    val p = Store.prefs
    Choice(
        t("Opening the app", "När appen öppnas"), p.onOpen,
        listOf(
            "count" to t("10 s countdown", "10 s nedräkning"),
            "send" to t("Sends at once", "Skickar direkt"),
            "none" to t("Sends nothing", "Skickar inget"),
        ),
        t("Only your code stops the countdown. The \"Alert settings\" icon never sends.", "Bara din kod stoppar nedräkningen. Ikonen \"Alert settings\" skickar aldrig."),
    ) { p.onOpen = it }
    Line(
        t("Samsung side button", "Samsungs sidoknapp"),
        t(
            "Phone settings › Advanced features › Side button › Double press › Open app › Alert. If the phone is locked, Samsung asks you to unlock it first.",
            "Telefonens inställningar › Avancerade funktioner › Sidoknapp › Dubbeltryck › Öppna app › Alert. Är telefonen låst vill Samsung att du låser upp först.",
        ),
    )
    Toggle(t("Lock screen button", "Knapp på låsskärmen"), p.lockButton, t("A notification that sends without unlocking", "En avisering som larmar utan upplåsning")) {
        p.lockButton = it
        GuardService.refresh(a)
    }
    Line(t("Home screen widget", "Widget på hemskärmen"), value = t("Add ›", "Lägg till ›")) {
        a.getSystemService(AppWidgetManager::class.java).requestPinAppWidget(ComponentName(a, AlertWidget::class.java), null, null)
    }
    Line(
        t("Quick settings tile", "Snabbinställning"),
        if (Build.VERSION.SDK_INT < 33) t("Add it by editing your quick settings", "Lägg till genom att redigera snabbinställningarna") else "",
        if (Build.VERSION.SDK_INT >= 33) t("Add ›", "Lägg till ›") else "",
    ) {
        if (Build.VERSION.SDK_INT >= 33) {
            a.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(a, AlertTile::class.java), p.message, Icon.createWithResource(a, R.drawable.ic_bell), a.mainExecutor,
            ) {}
        }
    }
    Toggle(t("Shake to send", "Skaka för att larma"), p.shake, t("Five hard shakes. Uses some battery.", "Fem hårda skakningar. Drar lite batteri.")) {
        p.shake = it
        GuardService.refresh(a)
    }
    Line(
        t("Bluetooth button", "Bluetooth-knapp"),
        t("Set the button's own app to open Alert.", "Ställ in knappens app på att öppna Alert."),
    )
}

@Composable
fun SharingScreen(a: MainActivity) = SubPage(a, t("Location sharing", "Platsdelning")) {
    val p = Store.prefs
    Line(t("Stops", "Slutar"), value = t("Only with my code", "Bara med min kod"))
    Choice(
        t("Text an update every", "Sms:a uppdatering var"), p.interval,
        listOf(2, 4, 5, 10).map { it to "$it min" }, t("Also when standing still", "Även när du står still"),
    ) { p.interval = it }
    Choice(t("Remind me", "Påminn mig"), p.remind, listOf(0 to t("Never", "Aldrig"), 15 to "15 min", 30 to "30 min", 60 to "60 min")) { p.remind = it }
    Toggle(t("Save battery below 15 %", "Spara batteri under 15 %"), p.saveBattery, t("Half as many updates", "Hälften så många uppdateringar")) { p.saveBattery = it }
    Toggle(t("Send last position before battery dies", "Skicka sista positionen innan batteriet dör"), p.lastGasp) { p.lastGasp = it }
    Note(
        t(
            "Android allows about 30 texts per 30 minutes, so updates get slower with more people. Texts may cost money with your operator.",
            "Android tillåter cirka 30 sms per 30 minuter, så uppdateringarna går långsammare med fler personer. Sms kan kosta pengar hos din operatör.",
        ),
    )
}

@Composable
fun IncomingScreen(a: MainActivity) = SubPage(a, t("Incoming alarm", "Inkommande larm")) {
    val p = Store.prefs
    SoundRow(t("Alarm sound", "Larmljud"), p.sound) { p.sound = it }
    Choice(t("Volume", "Volym"), p.volume, listOf(100, 75, 50, 25).map { it to "$it %" }) { p.volume = it }
    Toggle(t("Gradually louder", "Stigande volym"), p.gradual) { p.gradual = it }
    Toggle(t("Vibrate", "Vibrera"), p.vibrate) { p.vibrate = it }
    Toggle(t("Blink the torch", "Blinka med lampan"), p.torch) { p.torch = it }
    Toggle(t("Read aloud", "Läs upp"), p.speak) { p.speak = it }
    Choice(t("Stop after", "Sluta efter"), p.ringMinutes, listOf(1, 3, 5, 10).map { it to "$it min" }, t("Rings again after 2 minutes", "Ringer igen efter 2 minuter")) {
        p.ringMinutes = it
    }
    BigButton(t("Test alarm", "Testa larmet"), Red) { AlarmService.test(a) }
}

@Composable
fun BackupScreen(a: MainActivity) = SubPage(a, t("Backup", "Säkerhetskopia")) {
    var result by remember { mutableStateOf("") }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) result = try {
            a.contentResolver.openOutputStream(uri)!!.use { it.write(Store.backup().toString(2).toByteArray()) }
            t("Saved", "Sparat")
        } catch (e: Exception) {
            t("Could not save", "Kunde inte spara")
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) result = try {
            val text = a.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            if (Store.restore(text)) t("Imported", "Importerat") else t("Not a backup file", "Inte en säkerhetskopia")
        } catch (e: Exception) {
            t("Could not read", "Kunde inte läsa")
        }
    }
    Line(t("Export", "Exportera"), t("People and settings, not your code", "Personer och inställningar, inte koden"), "›") { export.launch("alert-backup.json") }
    Line(t("Import", "Importera"), t("Replaces people and settings", "Ersätter personer och inställningar"), "›") { import.launch(arrayOf("*/*")) }
    Note(result)
}
