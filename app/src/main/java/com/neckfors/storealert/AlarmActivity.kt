package com.neckfors.storealert

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** Full-screen alert, shown over the lock screen. */
class AlarmActivity : ComponentActivity() {
    private var number by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        number = intent.getStringExtra(NUMBER).orEmpty()
        setContent {
            Store.version.intValue
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(1000)
                    now = System.currentTimeMillis()
                }
            }
            val s = Store.following(number)
            LaunchedEffect(s?.state) { if (s == null || s.state == InState.CANCELLED) finish() }
            if (s != null) AlarmScreen(s, now, close = ::finish) {
                startActivity(MainActivity.intent(this, MainActivity.FOLLOW, s.number))
                finish()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        number = intent.getStringExtra(NUMBER).orEmpty()
    }

    companion object {
        private const val NUMBER = "number"
        fun intent(c: Context, number: String): Intent = Intent(c, AlarmActivity::class.java)
            .putExtra(NUMBER, number).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
