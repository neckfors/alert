package com.neckfors.alert

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

private class Check(val label: String, val sub: String, val ok: Boolean, val fix: () -> Unit)

fun MainActivity.openSettings(action: String) {
    startActivity(Intent(action, Uri.fromParts("package", packageName, null)))
}

@SuppressLint("BatteryLife", "InlinedApi")
@Composable
private fun checks(a: MainActivity): List<Check> {
    a.resumes // re-check after returning from settings
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        Store.version.intValue++
        // Denied without a dialog (or blocked for sideloaded apps): the app's settings page is the way in.
        if (result.values.any { !it }) a.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        GuardService.refresh(a)
    }
    val notifications = a.getSystemService(NotificationManager::class.java)
    val power = a.getSystemService(PowerManager::class.java)
    val sms = arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)
    val fine = a.granted(Manifest.permission.ACCESS_FINE_LOCATION)
    val always = fine && (Build.VERSION.SDK_INT < 29 || a.granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    return buildList {
        add(Check(t("Text messages", "Sms"), t("Send and receive alerts", "Skicka och ta emot larm"), sms.all { a.granted(it) }) { ask.launch(sms) })
        add(Check(t("Location, \"all the time\"", "Plats, \"alltid\""), t("Only sent while you share", "Skickas bara när du delar"), always) {
            if (!fine) ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            else if (Build.VERSION.SDK_INT >= 29) ask.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
        })
        add(Check(t("Notifications", "Aviseringar"), "", notifications.areNotificationsEnabled()) {
            if (Build.VERSION.SDK_INT >= 33 && !a.granted(Manifest.permission.POST_NOTIFICATIONS)) {
                ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            } else a.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        })
        if (Build.VERSION.SDK_INT >= 34) {
            add(Check(t("Show over lock screen", "Visa över låsskärmen"), "", notifications.canUseFullScreenIntent()) {
                a.openSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
            })
        }
        add(Check(t("Override Do Not Disturb", "Gå förbi Stör ej"), "", notifications.isNotificationPolicyAccessGranted) {
            a.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        })
        add(Check(t("Battery: unrestricted", "Batteri: obegränsat"), "", power.isIgnoringBatteryOptimizations(a.packageName)) {
            a.openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        })
    }
}

fun permissionsMissing(a: MainActivity): Boolean =
    !a.granted(Manifest.permission.SEND_SMS) || !a.granted(Manifest.permission.RECEIVE_SMS)

@Composable
private fun CheckList(a: MainActivity) {
    checks(a).forEach {
        Line(it.label, it.sub, if (it.ok) "OK" else t("Fix", "Fixa"), valueColor = if (it.ok) Good else Bad) { if (!it.ok) it.fix() }
    }
    if (permissionsMissing(a)) {
        Note(
            t(
                "If SMS is blocked: open the app's settings page, tap the three dots, \"Allow restricted settings\", then tap Fix again.",
                "Om sms är spärrat: öppna appens inställningssida, tryck på de tre prickarna, \"Tillåt begränsade inställningar\", och tryck Fixa igen.",
            ),
        )
    }
}

@Composable
fun PermissionsScreen(a: MainActivity) = Page {
    Title(t("Permissions", "Behörigheter"))
    Body { CheckList(a) }
    BigButton(t("Done", "Klar")) { a.back() }
}

@Composable
fun WelcomeScreen(a: MainActivity) = Page {
    Title(t("Alert", "Larm"))
    Note(t("Send and receive alerts by text message. No account, no server.", "Skicka och ta emot larm via sms. Inget konto, ingen server."))
    Body {
        Choice("Language / Språk", Store.prefs.swedish, listOf(false to "English", true to "Svenska")) { Store.prefs.swedish = it }
        CheckList(a)
        Note(
            t(
                "Once set up, tapping the Alert icon sends your alert after 10 seconds unless you enter your code. Quick triggers can make it send at once. Use the \"Alert settings\" icon to open without sending.",
                "När allt är klart skickar ett tryck på Alert-ikonen ditt larm efter 10 sekunder om du inte anger din kod. Under Snabbstart kan du välja att skicka direkt. Öppna med ikonen \"Alert settings\" utan att skicka.",
            ),
            Color.White,
        )
        Note(disclaimer(), Waiting)
        Line(
            t("Cancel codes", "Avbrytningskoder"), t("Needed before you can send", "Krävs innan du kan larma"),
            if (Store.hasCodes) "OK" else t("Set", "Välj"), valueColor = if (Store.hasCodes) Good else Bad,
        ) { a.go(Route.CodeSetup) }
        Line(
            t("People", "Personer"), Store.people.joinToString { it.name }.ifEmpty { t("Add at least one", "Lägg till minst en") },
            if (Store.people.isEmpty()) t("Add", "Lägg till") else "OK", valueColor = if (Store.people.isEmpty()) Bad else Good,
        ) { a.go(Route.People) }
    }
    Spacer(Modifier)
    if (Store.ready) BigButton(t("Start", "Börja"), Green) { GuardService.refresh(a); a.home() }
    else Note(t("Set codes and add one person.", "Välj koder och lägg till en person."))
}

@Composable
fun CodeSetupScreen(a: MainActivity) = Page {
    var step by remember { mutableStateOf(if (Store.hasCodes) -1 else 1) }
    var code by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var practice by remember { mutableStateOf(false) }
    var pretend by remember { mutableStateOf(false) }

    Title(t("Cancel codes", "Avbrytningskoder"))
    if (step == -1) {
        // Both set.
        Body {
            Toggle(t("3 wrong codes", "3 fel koder"), Store.prefs.warnWrong, t("Others are told someone is trying", "De andra får veta att någon försöker")) {
                Store.prefs.warnWrong = it
            }
            val locked = Outgoing.visible != null
            Line(
                t("Change codes", "Byt koder"),
                if (locked) t("Locked while an alert is active", "Låst medan ett larm är aktivt") else t("Needs your current code", "Kräver din nuvarande kod"), "›",
            ) { if (!locked) step = 0 }
            Line(t("Practise", "Öva"), t("Try both codes, sends nothing", "Prova båda, inget skickas"), "›") { practice = true; step = 3 }
            Note(
                t(
                    "Use the help code if someone forces you. Everything looks like a normal cancel, but the others are told you're in danger and your location keeps being sent. Once safe, enter your own code under Change codes to tell them.",
                    "Använd hjälpkoden om någon tvingar dig. Allt ser ut som en vanlig avbrytning, men de andra får veta att du är i fara och din plats fortsätter skickas. När du är i säkerhet, ange din egen kod under Byt koder för att meddela dem.",
                ),
            )
        }
        BigButton(t("Done", "Klar"), Green) { a.back() }
        return@Page
    }
    Note(
        when (step) {
            0 -> t("Enter your current code", "Ange din nuvarande kod")
            1 -> t("Your code: really cancels (4–8 digits)", "Din kod: avbryter på riktigt (4–8 siffror)")
            2 -> t("Help code: pretends to cancel (must differ)", "Hjälpkod: låtsas avbryta (måste skilja sig)")
            else -> t("Practise: type either code", "Öva: skriv någon av koderna")
        },
    )
    if (error.isNotEmpty()) Note(error, Waiting)
    Spacer(Modifier.weight(1f))
    Keypad(code) { edit -> code = edit(code); error = "" }
    BigButton("OK", Green) {
        if (code.length < 4) {
            error = t("At least 4 digits", "Minst 4 siffror")
        } else when (step) {
            // The help code is accepted too, so it cannot be told apart, but then nothing is changed.
            0 -> when (Codes.check(code, Store.salt, Store.realCode, Store.helpCode)) {
                CodeResult.REAL -> {
                    // This is also how a forced cancel is ended once safe.
                    if (Store.session?.forced == true) Outgoing.code(a, code)
                    pretend = false
                    step = 1
                }
                CodeResult.HELP -> { pretend = true; step = 1 }
                CodeResult.WRONG -> error = t("Wrong code", "Fel kod")
            }
            1 -> { first = code; step = 2 }
            2 -> if (code == first) error = t("The codes must differ", "Koderna måste vara olika") else {
                if (!pretend) {
                    Store.realCode = Codes.hash(first, Store.salt)
                    Store.helpCode = Codes.hash(code, Store.salt)
                    Store.save()
                }
                step = -1
            }
            else -> error = when (Codes.check(code, Store.salt, Store.realCode, Store.helpCode)) {
                CodeResult.REAL -> t("That is your code: it cancels", "Det är din kod: den avbryter")
                CodeResult.HELP -> t("That is the help code: others would be warned", "Det är hjälpkoden: de andra skulle varnas")
                CodeResult.WRONG -> t("Wrong code", "Fel kod")
            }
        }
        code = ""
    }
    BigButton(t("Back", "Tillbaka")) {
        if (practice) { practice = false; step = -1; error = "" } else a.back()
    }
}
