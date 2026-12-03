package com.neckfors.storealert

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun SetupScreen(store: Store, onDone: () -> Unit) = Page {
    var role by remember { mutableStateOf(store.role) }
    var number by remember { mutableStateOf(store.number) }

    Title("Store Alert")
    Note("Who uses this phone?")
    Spacer(Modifier.weight(1f))
    BigButton("I send alerts\n(in the store)", if (role == Role.SENDER) Red else Grey) { role = Role.SENDER }
    BigButton("I receive alerts", if (role == Role.RECEIVER) Red else Grey) { role = Role.RECEIVER }
    Spacer(Modifier.weight(1f))
    OutlinedTextField(
        number, { number = it }, Modifier.fillMaxWidth(),
        label = { Text("Other phone's number") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
    )
    if (role != null && number.count(Char::isDigit) >= 3) {
        BigButton("Save", Green) {
            store.role = role
            store.number = number
            onDone()
        }
    } else Note("Pick a role and enter the number.")
}

private class Check(val label: String, val ok: Boolean, val fix: () -> Unit)

@SuppressLint("BatteryLife")
@Composable
fun StatusScreen(activity: MainActivity, store: Store, onSettings: () -> Unit, onAlert: () -> Unit) = Page {
    activity.resumes // re-check after returning from settings
    Store.version.intValue // "Last alert" changes while this screen is open
    val receiver = store.role == Role.RECEIVER
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        Store.version.intValue++
        // Denied without a dialog (or blocked for sideloaded apps): the app's settings page is the way in.
        if (result.values.any { !it }) activity.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }
    fun granted(p: String) = activity.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    val notifications = activity.getSystemService(NotificationManager::class.java)
    val power = activity.getSystemService(PowerManager::class.java)
    val sms = arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)
    val smsOk = sms.all(::granted)
    val checks = buildList {
        add(Check("Send and receive SMS", smsOk) { ask.launch(sms) })
        add(Check("Notifications", notifications.areNotificationsEnabled()) {
            if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
                ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            } else activity.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        })
        if (receiver && Build.VERSION.SDK_INT >= 34) {
            add(Check("Show over lock screen", notifications.canUseFullScreenIntent()) {
                activity.openSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
            })
        }
        if (receiver) {
            add(Check("Override Do Not Disturb", notifications.isNotificationPolicyAccessGranted) {
                activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            })
        }
        add(Check("Battery: unrestricted", power.isIgnoringBatteryOptimizations(activity.packageName)) {
            activity.openSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        })
    }

    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Title(if (receiver) "Receiving alerts" else "Sending alerts")
        Note((if (receiver) "From " else "To ") + store.number)
        checks.forEach { check ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(check.label, Modifier.weight(1f))
                TextButton(check.fix, enabled = !check.ok) {
                    Text(if (check.ok) "OK" else "Fix", color = if (check.ok) Color(0xFF81C784) else Color(0xFFFF8A80))
                }
            }
        }
        if (!smsOk) {
            Note("If SMS is blocked: open the app's settings page, tap the three dots, \"Allow restricted settings\", then tap Fix again.")
        }
        if (receiver) {
            Note(if (store.lastAlertAt > 0) "Last alert: ${dayAndClock(store.lastAlertAt)}" else "No alerts yet")
        } else {
            Note("Side button: Settings, Advanced features, Side button, Double press, Open app, Store Alert.")
        }
    }
    if (receiver) {
        BigButton("Test alarm", Red) {
            store.lastAlertAt = System.currentTimeMillis()
            AlarmService.start(activity, Msg.NOW)
            activity.startActivity(Intent(activity, AlarmActivity::class.java))
        }
    } else if (smsOk) {
        BigButton("Send alert", Red, onClick = onAlert)
    }
    TextButton(onSettings) { Text("Settings") }
    Note("Version ${BuildConfig.VERSION_NAME}")
}

private fun MainActivity.openSettings(action: String) {
    startActivity(Intent(action, Uri.fromParts("package", packageName, null)))
}
