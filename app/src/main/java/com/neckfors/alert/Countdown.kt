package com.neckfors.alert

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.CountDownTimer
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.mutableIntStateOf

/**
 * The time before an alert goes out. It lives outside the screen: when [needsCode], leaving or
 * closing the page does not stop it. Used from the main thread only.
 */
object Countdown {
    val seconds = mutableIntStateOf(0)
    var needsCode = false
        private set
    var running = false
        private set
    /** When the latest countdown ends or ended, in elapsed realtime. */
    var deadline = 0L
        private set
    /** Tells the open page that the time ran out. */
    var finished: (() -> Unit)? = null
    private var timer: CountDownTimer? = null
    private var context: Context? = null
    private var awake: PowerManager.WakeLock? = null

    fun start(c: Context, millis: Long, code: Boolean) {
        stop()
        val app = c.applicationContext
        context = app
        needsCode = code
        running = true
        deadline = SystemClock.elapsedRealtime() + millis
        seconds.intValue = ((millis + 999) / 1000).toInt()
        // The screen may go off in a pocket; the processor has to stay on until the alert is out.
        awake = app.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alert:countdown").apply { acquire(millis + 5000) }
        timer = object : CountDownTimer(millis, 200) {
            override fun onTick(left: Long) {
                seconds.intValue = ((left + 999) / 1000).toInt()
            }

            override fun onFinish() {
                if (app.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED && Store.ready) {
                    Outgoing.start(app, alert = true)
                }
                stop()
                finished?.invoke()
            }
        }.start()
        // The service keeps the process alive if the page is swiped away.
        if (code) GuardService.refresh(app)
    }

    fun stop() {
        val held = running && needsCode
        timer?.cancel()
        timer = null
        running = false
        needsCode = false
        awake?.takeIf { it.isHeld }?.release()
        awake = null
        if (held) context?.let(GuardService::refresh)
    }
}
