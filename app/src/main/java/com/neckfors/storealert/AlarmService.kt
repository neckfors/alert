package com.neckfors.storealert

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.compose.runtime.mutableStateOf

/** Rings on the alarm volume (which silent mode does not mute) until answered or timed out. */
class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private var oldVolume: Int? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == COMING) {
            // Started through a foreground-service PendingIntent, so go foreground before stopping.
            foreground(ringing.value ?: Msg.SOON)
            answer(this)
            return START_NOT_STICKY
        }
        val asked = intent?.getStringExtra("msg")?.let(Msg::valueOf) ?: Msg.NOW
        // A milder alert never downgrades an urgent one that is already ringing.
        val msg = if (ringing.value == Msg.NOW) Msg.NOW else asked
        foreground(msg)
        ringing.value = msg
        ring(msg == Msg.NOW)
        return START_NOT_STICKY
    }

    private fun foreground(msg: Msg) {
        val n = Notifications.alarm(this, msg)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(Notifications.ALARM_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else startForeground(Notifications.ALARM_ID, n)
    }

    private fun ring(urgent: Boolean) {
        silence()
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "storealert:alarm")
            .apply { acquire(RING_MS + 10_000) }

        val audio = getSystemService(AudioManager::class.java)
        try {
            if (oldVolume == null) oldVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val volume = if (urgent) max else (max * 0.6f).toInt().coerceAtLeast(1)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, volume, 0)
        } catch (e: SecurityException) {
            Log.w("StoreAlert", "Could not set alarm volume", e)
        }

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val type = if (urgent) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION
        val sounds = listOfNotNull(
            RingtoneManager.getActualDefaultRingtoneUri(this, type),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in sounds) {
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(attributes)
                p.setDataSource(this, uri)
                p.prepare()
                if (urgent) p.isLooping = true
                else p.setOnCompletionListener { done -> handler.postDelayed({ if (player === done) done.start() }, 2500) }
                p.start()
                player = p
                break
            } catch (e: Exception) {
                Log.w("StoreAlert", "Cannot play $uri", e)
                p.release()
            }
        }

        val pattern = if (urgent) longArrayOf(0, 800, 300) else longArrayOf(0, 300, 2700)
        val vibrator = getSystemService(Vibrator::class.java)
        val effect = VibrationEffect.createWaveform(pattern, 0)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attributes)
        }

        handler.postDelayed({
            Notifications.missed(this)
            stopSelf()
        }, RING_MS)
    }

    private fun silence() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        getSystemService(Vibrator::class.java).cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        silence()
        oldVolume?.let {
            try {
                getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, it, 0)
            } catch (e: SecurityException) {
                Log.w("StoreAlert", "Could not restore alarm volume", e)
            }
        }
        ringing.value = null
        super.onDestroy()
    }

    companion object {
        private const val COMING = "coming"
        private const val RING_MS = 5 * 60_000L

        /** The alert that is ringing right now, or null. */
        val ringing = mutableStateOf<Msg?>(null)

        fun start(c: Context, msg: Msg) {
            c.startForegroundService(Intent(c, AlarmService::class.java).putExtra("msg", msg.name))
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, AlarmService::class.java))
        }

        fun comingIntent(c: Context): Intent = Intent(c, AlarmService::class.java).setAction(COMING)

        fun answer(c: Context) {
            sendSms(c, Msg.COMING)
            stop(c)
        }
    }
}
