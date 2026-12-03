package com.neckfors.storealert

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log

fun sendSms(context: Context, msg: Msg) {
    val store = Store(context)
    val alert = msg == Msg.SOON || msg == Msg.NOW
    if (alert) {
        store.answeredAt = 0
        store.sentAt = System.currentTimeMillis()
        store.sendState = SendState.SENDING
    }
    val result = PendingIntent.getBroadcast(
        context, msg.ordinal,
        Intent(context, SentReceiver::class.java).putExtra("alert", alert),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    try {
        val manager = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()
        manager.sendTextMessage(store.number, null, msg.sms, result, null)
    } catch (e: Exception) {
        Log.e("StoreAlert", "SMS not sent", e)
        if (alert) store.sendState = SendState.FAILED
        Notifications.sendFailed(context)
    }
}

/** Result of handing the SMS to the mobile network. */
class SentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ok = resultCode == Activity.RESULT_OK
        if (intent.getBooleanExtra("alert", false)) {
            Store(context).sendState = if (ok) SendState.SENT else SendState.FAILED
        }
        if (!ok) Notifications.sendFailed(context)
        buzz(context, if (ok) longArrayOf(0, 120) else longArrayOf(0, 600, 200, 600))
    }
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val from = parts.firstOrNull()?.originatingAddress ?: return
        val msg = Msg.parse(parts.joinToString("") { it.messageBody.orEmpty() }) ?: return
        val store = Store(context)
        if (!store.configured || !samePhone(from, store.number)) return

        when {
            store.role == Role.RECEIVER && (msg == Msg.SOON || msg == Msg.NOW) -> {
                store.lastAlertAt = System.currentTimeMillis()
                AlarmService.start(context, msg)
            }
            store.role == Role.RECEIVER && msg == Msg.FALSE_ALARM -> {
                AlarmService.stop(context)
                Notifications.falseAlarm(context)
            }
            store.role == Role.SENDER && msg == Msg.COMING -> {
                store.answeredAt = System.currentTimeMillis()
                Notifications.coming(context)
                buzz(context, longArrayOf(0, 300, 150, 300))
            }
        }
    }
}

fun buzz(context: Context, pattern: LongArray) {
    @Suppress("DEPRECATION")
    context.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(pattern, -1))
}
