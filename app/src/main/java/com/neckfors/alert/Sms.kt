package com.neckfors.alert

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.media.AudioAttributes
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Telephony
import android.telephony.SmsManager
import android.util.Log

/** Data texts go to this port. They are not shown in the phone's messaging app. */
const val DATA_PORT: Short = 18765

private const val DELIVERED = "delivered"

/**
 * Sends one message. With [track] set, the result updates that person's row in the running alert.
 * [hidden] sends it as a data text.
 */
fun transmit(c: Context, number: String, wire: Wire, hidden: Boolean = false, track: Boolean = false) {
    fun result(delivery: Boolean) = PendingIntent.getBroadcast(
        c, 0,
        Intent(c, SentReceiver::class.java)
            .setData(Uri.parse("sent:${wire.id}/${Uri.encode(number)}/$delivery"))
            .putExtra("number", number).putExtra("id", wire.id).putExtra(DELIVERED, delivery).putExtra("track", track),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    try {
        val manager = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()
        val body = wire.encode()
        if (hidden) {
            manager.sendDataMessage(number, null, DATA_PORT, body.toByteArray(), null, null)
        } else {
            val parts = manager.divideMessage(body)
            val sent = ArrayList(parts.map { result(false) })
            val delivered = if (track) ArrayList(parts.map { result(true) }) else null
            manager.sendMultipartTextMessage(number, null, parts, sent, delivered)
        }
    } catch (e: Exception) {
        Log.e("Alert", "SMS not sent", e)
        if (track) mark(c, number, wire.id, TargetState.FAILED)
    }
}

private fun mark(c: Context, number: String, id: String, state: TargetState) {
    val session = Store.session?.takeIf { it.id == id } ?: return
    val target = session.targets.firstOrNull { it.number == number } ?: return
    // An answer already received is worth more than a late network report.
    if (target.state >= TargetState.COMING) return
    if (target.state == TargetState.DELIVERED && state == TargetState.SENT) return
    val firstOut = (state == TargetState.SENT || state == TargetState.DELIVERED) &&
        session.targets.all { it.state == TargetState.SENDING || it.state == TargetState.FAILED }
    target.state = state
    Store.save()
    // Three buzzes: the alert has left the phone, so there is no need to look.
    if (firstOut && !session.forced && !Store.prefs.discreet) buzz(c, longArrayOf(0, 250, 200, 250, 200, 250))
    if (state == TargetState.FAILED && !session.forced) Notifications.sendFailed(c, target)
}

/** Result of handing a text to the mobile network, and the delivery report if the carrier sends one. */
class SentReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (!intent.getBooleanExtra("track", false)) return
        val ok = resultCode == Activity.RESULT_OK
        val state = when {
            intent.getBooleanExtra(DELIVERED, false) -> if (ok) TargetState.DELIVERED else return
            ok -> TargetState.SENT
            else -> TargetState.FAILED
        }
        mark(c, intent.getStringExtra("number")!!, intent.getStringExtra("id")!!, state)
        if (!ok && Store.session?.forced == false) buzz(c, longArrayOf(0, 600, 200, 600))
    }
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.action) {
            Telephony.Sms.Intents.SMS_RECEIVED_ACTION -> {
                val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
                val from = parts.firstOrNull()?.originatingAddress ?: return
                Wire.parse(parts.joinToString("") { it.messageBody.orEmpty() })?.let { receive(c, from, it) }
            }
            Telephony.Sms.Intents.DATA_SMS_RECEIVED_ACTION -> {
                val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
                val from = parts.firstOrNull()?.originatingAddress ?: return
                val body = parts.flatMap { it.userData?.toList() ?: emptyList() }.toByteArray().decodeToString()
                Wire.parse(body)?.let { receive(c, from, it) }
            }
        }
    }
}

fun buzz(c: Context, pattern: LongArray) {
    val vibrator = c.getSystemService(Vibrator::class.java)
    val effect = VibrationEffect.createWaveform(pattern, -1)
    // Marked as alarm vibration, or Android drops it while the app is in the pocket with the screen off.
    if (Build.VERSION.SDK_INT >= 33) {
        vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }
}
