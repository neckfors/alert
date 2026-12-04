package com.neckfors.storealert

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.compose.runtime.mutableStateOf

/** Rings on the alarm volume (which silent mode does not mute) until answered or timed out. */
class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private var voice: TextToSpeech? = null
    private var oldVolume: Int? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var torch: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private var rounds = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val number = intent?.getStringExtra(NUMBER) ?: ringing.value.orEmpty()
        val s = Store.following(number)
        foreground(s)
        when {
            s == null -> stopSelf()
            intent?.action == COMING -> reply(this, s.number, Kind.COMING)
            intent?.action == SILENCE -> {
                silence()
                ringing.value = null
                stopSelf()
            }
            else -> {
                ringing.value = s.number
                renotify(s)
                rounds = 0
                ring(s)
            }
        }
        return START_NOT_STICKY
    }

    private fun foreground(s: Incoming?) {
        val n = Notifications.alarm(this, s)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(Notifications.ALARM_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else startForeground(Notifications.ALARM_ID, n)
    }

    /** Only a newly posted notification takes over the screen, an updated one does not. */
    private fun renotify(s: Incoming) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        foreground(s)
    }

    private fun ring(s: Incoming) {
        silence()
        val prefs = Store.prefs
        val person = Store.person(s.number)
        val length = if (s.test) 20_000L else prefs.ringMinutes * 60_000L
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alert:alarm")
            .apply { acquire(length + 10_000) }
        // A forced cancel or lost contact is always loud.
        val loud = person?.loud != false || s.state == InState.FORCED
        sound(person?.sound.orEmpty().ifEmpty { prefs.sound }, loud)
        if (prefs.vibrate) vibrate()
        if (prefs.torch && loud) blink(true)
        if (prefs.speak) speak("${s.name}: ${if (s.state == InState.ALARM) s.text else s.warning}")
        handler.postDelayed({
            silence()
            Notifications.missed(this, s)
            // Rings again twice before giving up.
            if (!s.test && ++rounds < 3) {
                renotify(s)
                wakeLock = getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alert:wait").apply { acquire(130_000) }
                handler.postDelayed({ ring(s) }, 120_000)
            } else stopSelf()
        }, length)
    }

    private fun sound(chosen: String, loud: Boolean) {
        val audio = getSystemService(AudioManager::class.java)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val wanted = (max * Store.prefs.volume / 100).coerceAtLeast(1)
        if (loud) {
            if (oldVolume == null) oldVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            setVolume(if (Store.prefs.gradual) (wanted / 4).coerceAtLeast(1) else wanted)
            if (Store.prefs.gradual) for (i in 1..3) {
                handler.postDelayed({ setVolume((wanted * (i + 1) / 4).coerceAtLeast(1)) }, i * 5000L)
            }
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(if (loud) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sounds = listOfNotNull(
            chosen.takeIf { it.isNotEmpty() }?.let(Uri::parse),
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in sounds) {
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(attributes)
                p.setDataSource(this, uri)
                p.prepare()
                p.isLooping = true
                p.start()
                player = p
                break
            } catch (e: Exception) {
                Log.w("Alert", "Cannot play $uri", e)
                p.release()
            }
        }
    }

    private fun setVolume(v: Int) {
        try {
            getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, v, 0)
        } catch (e: SecurityException) {
            Log.w("Alert", "Could not set alarm volume", e)
        }
    }

    private fun vibrate() {
        val vibrator = getSystemService(Vibrator::class.java)
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 800, 300), 0)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private val flash = object : Runnable {
        var on = false
        override fun run() {
            on = !on
            light(on)
            handler.postDelayed(this, 500)
        }
    }

    private fun blink(start: Boolean) {
        if (!start) {
            handler.removeCallbacks(flash)
            light(false)
            torch = null
            return
        }
        torch = try {
            val cameras = getSystemService(CameraManager::class.java)
            cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (e: Exception) {
            null
        }
        if (torch != null) handler.post(flash)
    }

    private fun light(on: Boolean) {
        val id = torch ?: return
        try {
            getSystemService(CameraManager::class.java).setTorchMode(id, on)
        } catch (e: Exception) {
            Log.w("Alert", "No torch", e)
        }
    }

    private fun speak(text: String) {
        voice = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                voice?.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                handler.postDelayed({ voice?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "alert") }, 1500)
            }
        }
    }

    private fun silence() {
        handler.removeCallbacksAndMessages(null)
        blink(false)
        player?.release()
        player = null
        voice?.shutdown()
        voice = null
        getSystemService(Vibrator::class.java).cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        silence()
        oldVolume?.let(::setVolume)
        ringing.value = null
        super.onDestroy()
    }

    companion object {
        private const val COMING = "coming"
        private const val SILENCE = "silence"
        private const val NUMBER = "number"

        /** Whose alert is ringing right now, or null. */
        val ringing = mutableStateOf<String?>(null)

        private fun intent(c: Context, number: String) = Intent(c, AlarmService::class.java).putExtra(NUMBER, number)
        fun comingIntent(c: Context, number: String): Intent = intent(c, number).setAction(COMING)

        fun start(c: Context, number: String) {
            try {
                c.startForegroundService(intent(c, number))
            } catch (e: Exception) {
                Log.e("Alert", "Cannot ring", e)
                Store.following(number)?.let { Notifications.missed(c, it) }
            }
        }

        fun silence(c: Context, number: String) {
            if (ringing.value == number) c.startService(intent(c, number).setAction(SILENCE))
        }

        fun stop(c: Context, number: String) {
            if (ringing.value != number) return
            ringing.value = null
            c.stopService(Intent(c, AlarmService::class.java))
        }

        /** Rings as if an alert arrived. Sends nothing. */
        fun test(c: Context) {
            Store.incoming.removeAll { it.number == "" }
            val s = Incoming("", newId(), t("Test", "Test"))
            s.text = Store.prefs.message
            s.test = true
            Store.incoming.add(0, s)
            Store.save()
            start(c, "")
            c.startActivity(AlarmActivity.intent(c, ""))
        }
    }
}
