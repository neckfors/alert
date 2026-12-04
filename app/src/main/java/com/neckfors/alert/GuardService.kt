package com.neckfors.alert

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import kotlin.math.sqrt

/**
 * Runs while my alert shares location, and for the lock screen button and shake trigger.
 * After either code it shows the same "ready" notification.
 */
class GuardService : Service(), SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var countdown = -1
    private var shaking = false
    private var shakes = 0
    private var lastShake = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    private val tick = object : Runnable {
        override fun run() {
            val s = Store.session
            if (s != null && s.share) {
                val now = System.currentTimeMillis()
                val level = battery(this@GuardService)
                val dying = Store.prefs.lastGasp && level <= 3 && !s.lastGasp
                if (dying) s.lastGasp = true
                if (dying || now - s.lastSent >= Outgoing.interval(this@GuardService, s) * 60_000L) {
                    Outgoing.update(this@GuardService)
                }
                if (!s.forced && Store.prefs.remind > 0 && now - s.lastReminder >= Store.prefs.remind * 60_000L) {
                    s.lastReminder = now
                    Store.save()
                    Notifications.info(
                        this@GuardService, t("Still sharing your location", "Du delar fortfarande din plats"),
                        t("Open and enter your code to stop.", "Öppna och ange din kod för att sluta."), null,
                    )
                }
            }
            handler.postDelayed(this, 20_000)
        }
    }

    private val count = object : Runnable {
        override fun run() {
            if (countdown <= 0) {
                countdown = -1
                Outgoing.start(this@GuardService, true)
                return
            }
            show()
            countdown--
            handler.postDelayed(this, 1000)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            SEND -> {
                show()
                if (Store.ready && countdown < 0) begin()
            }
            CANCEL -> {
                handler.removeCallbacks(count)
                countdown = -1
            }
        }
        update()
        return START_STICKY
    }

    private fun begin() {
        if (Countdown.running) return
        countdown = maxOf(Store.prefs.countdown, 3)
        if (!Store.prefs.discreet) buzz(this, longArrayOf(0, 80))
        handler.post(count)
    }

    private fun update() {
        show()
        val s = Store.session
        val sharing = s?.share == true
        handler.removeCallbacks(tick)
        if (sharing) {
            Locator.start(this)
            if (wakeLock == null) {
                wakeLock = getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alert:share").apply { acquire() }
            }
            handler.post(tick)
        } else {
            Locator.stop(this)
            release()
        }
        shake(Store.prefs.shake)
        if (!wanted()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun wanted() = Store.session != null || countdown >= 0 || Countdown.running ||
        (Store.ready && (Store.prefs.lockButton || Store.prefs.shake))

    private fun show() {
        val n = Notifications.guard(this, countdown)
        try {
            when {
                Build.VERSION.SDK_INT >= 29 && Locator.allowed(this) ->
                    startForeground(Notifications.GUARD_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
                Build.VERSION.SDK_INT >= 34 ->
                    startForeground(Notifications.GUARD_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                else -> startForeground(Notifications.GUARD_ID, n)
            }
        } catch (e: Exception) {
            // Location from the background needs "all the time"; keep running without that type.
            Log.w("Alert", "Location service refused", e)
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Notifications.GUARD_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
        }
    }

    private fun shake(on: Boolean) {
        if (on == shaking) return
        val sensors = getSystemService(SensorManager::class.java)
        if (on) sensors.registerListener(this, sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_UI)
        else sensors.unregisterListener(this)
        shaking = on
    }

    /** Five hard jolts within a few seconds. */
    override fun onSensorChanged(e: SensorEvent) {
        val g = sqrt(e.values.take(3).sumOf { (it * it).toDouble() }) / SensorManager.GRAVITY_EARTH
        if (g < 2.7) return
        val now = System.currentTimeMillis()
        if (now - lastShake < 200) return
        shakes = if (now - lastShake < 1000) shakes + 1 else 1
        lastShake = now
        if (shakes >= 5 && countdown < 0 && Store.ready && Outgoing.visible == null) {
            shakes = 0
            begin()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun release() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        shake(false)
        Locator.stop(this)
        release()
        super.onDestroy()
    }

    companion object {
        const val SEND = "send"
        const val CANCEL = "cancel"

        fun intent(c: Context, action: String? = null): Intent = Intent(c, GuardService::class.java).setAction(action)

        /** Starts, updates or ends the service to match the stored state. */
        fun refresh(c: Context) {
            val needed = Store.session != null || Countdown.running || (Store.ready && (Store.prefs.lockButton || Store.prefs.shake))
            try {
                if (needed) c.startForegroundService(intent(c)) else c.stopService(intent(c))
            } catch (e: Exception) {
                Log.w("Alert", "Could not start", e)
            }
        }
    }
}
