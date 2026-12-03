package com.neckfors.storealert

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Screen { SETUP, STATUS, COUNTDOWN, SENT }

/**
 * On the sending phone, every launch (for example a double press of the side button) starts the
 * countdown. The countdown and "sent" screens work over the lock screen; setup and status do not.
 */
class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private var screen by mutableStateOf(Screen.STATUS)
    private var seconds by mutableIntStateOf(COUNTDOWN)
    private var timer: CountDownTimer? = null
    private var deadline = 0L

    /** Redraws the permission rows after returning from a settings page. */
    var resumes by mutableIntStateOf(0)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        Notifications.channels(this)
        if (savedInstanceState == null) launched(intent) else restore(savedInstanceState)
        setContent { Content() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SCREEN, screen.name)
        outState.putLong(DEADLINE, deadline)
    }

    /**
     * Turning the screen on can recreate the activity in the middle of a launch, so a running
     * countdown continues where it was. One that ran out long ago (process killed) is dropped.
     */
    private fun restore(state: Bundle) {
        val saved = state.getString(SCREEN)?.let(Screen::valueOf)
        val left = state.getLong(DEADLINE) - SystemClock.elapsedRealtime()
        when {
            !store.configured -> show(Screen.SETUP)
            saved == Screen.COUNTDOWN && left > -STALE_MS && canSend() -> startCountdown(left.coerceAtLeast(1))
            saved == Screen.SENT -> show(Screen.SENT)
            else -> show(Screen.STATUS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launched(intent)
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    private fun canSend() = checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    private fun launched(intent: Intent) {
        // Reopening from the recent apps list must not send anything.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val quiet = fromHistory || intent.getBooleanExtra(NO_COUNTDOWN, false)
        when {
            !store.configured -> show(Screen.SETUP)
            store.role == Role.SENDER && !quiet && canSend() -> startCountdown()
            store.role == Role.SENDER && !fromHistory && quiet && store.sentAt > 0 -> show(Screen.SENT)
            else -> show(Screen.STATUS)
        }
    }

    private fun show(next: Screen) {
        if (next != Screen.COUNTDOWN) timer?.cancel()
        screen = next
        showOverLockScreen(next == Screen.COUNTDOWN || next == Screen.SENT)
    }

    private fun startCountdown(millis: Long = COUNTDOWN * 1000L) {
        timer?.cancel()
        deadline = SystemClock.elapsedRealtime() + millis
        seconds = ((millis + 999) / 1000).toInt()
        show(Screen.COUNTDOWN)
        if (millis == COUNTDOWN * 1000L) buzz(this, longArrayOf(0, 80))
        timer = object : CountDownTimer(millis, 200) {
            override fun onTick(left: Long) {
                seconds = ((left + 999) / 1000).toInt()
            }

            override fun onFinish() = send(Msg.SOON)
        }.start()
    }

    private fun send(msg: Msg) {
        timer?.cancel()
        if (!canSend()) return show(Screen.STATUS)
        sendSms(this, msg)
        show(Screen.SENT)
    }

    @Composable
    private fun Content() {
        Store.version.intValue // redraw when stored values change
        when (screen) {
            Screen.SETUP -> SetupScreen(store) { show(Screen.STATUS) }
            Screen.STATUS -> StatusScreen(this, store, onSettings = { show(Screen.SETUP) }, onAlert = { startCountdown() })
            Screen.COUNTDOWN -> {
                BackHandler { cancel() }
                CountdownScreen(seconds, onNow = { send(Msg.NOW) }, onCancel = ::cancel)
            }
            Screen.SENT -> SentScreen(
                store,
                onNow = { send(Msg.NOW) },
                onFalseAlarm = {
                    sendSms(this, Msg.FALSE_ALARM)
                    store.sentAt = 0
                    store.sendState = SendState.NONE
                    finishAndRemoveTask()
                },
                onCall = { dial(this) },
                onClose = ::finishAndRemoveTask,
            )
        }
    }

    private fun cancel() {
        timer?.cancel()
        finishAndRemoveTask()
    }

    companion object {
        const val NO_COUNTDOWN = "noCountdown"
        private const val COUNTDOWN = 3
        private const val SCREEN = "screen"
        private const val DEADLINE = "deadline"
        private const val STALE_MS = 10_000L
    }
}
