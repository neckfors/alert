package com.neckfors.storealert

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Full-screen alert on the receiving phone, shown over the lock screen. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val msg = AlarmService.ringing.value
            LaunchedEffect(msg) { if (msg == null) finish() }
            if (msg != null) {
                val urgent = msg == Msg.NOW
                val color = if (urgent) DeepRed else Orange
                Page(color) {
                    Spacer(Modifier.weight(1f))
                    Title("ALERT FROM THE STORE", 20)
                    Title(if (urgent) "COME NOW" else "Come by when you can", if (urgent) 52 else 40)
                    Note(clock(Store(this@AlarmActivity).lastAlertAt))
                    Spacer(Modifier.weight(1f))
                    BigButton("I'm coming", Color.White, color) { AlarmService.answer(this@AlarmActivity) }
                    BigButton("Call her", Color.Transparent) { dial(this@AlarmActivity) }
                }
            }
        }
    }
}

fun ComponentActivity.showOverLockScreen(show: Boolean) {
    if (Build.VERSION.SDK_INT >= 27) {
        setShowWhenLocked(show)
        setTurnScreenOn(show)
    } else {
        @Suppress("DEPRECATION")
        val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        if (show) window.addFlags(flags) else window.clearFlags(flags)
    }
}
