package com.neckfors.storealert

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

@Composable
fun CountdownScreen(seconds: Int, onNow: () -> Unit, onCancel: () -> Unit) = Page {
    Note("Sending \"Come by when you can\" in")
    Spacer(Modifier.weight(1f))
    Title("$seconds", 110)
    Spacer(Modifier.weight(1f))
    BigButton("COME NOW\nsends immediately", Red, onClick = onNow)
    BigButton("Cancel", onClick = onCancel)
}

@Composable
fun SentScreen(store: Store, onNow: () -> Unit, onFalseAlarm: () -> Unit, onCall: () -> Unit, onClose: () -> Unit) = Page {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val answered = store.answeredAt
    val state = store.sendState
    val waited = now - store.sentAt
    val shouldCall = answered == 0L && (state == SendState.FAILED || waited > 60_000)

    Spacer(Modifier.weight(1f))
    Status(answered, state, waited, store.sentAt)
    Spacer(Modifier.weight(1f))
    BigButton("Call", if (shouldCall) Green else Grey, onClick = onCall)
    BigButton("COME NOW", Red, onClick = onNow)
    BigButton("False alarm", onClick = onFalseAlarm)
    BigButton("Close", onClick = onClose)
}

@Composable
private fun ColumnScope.Status(answered: Long, state: SendState, waited: Long, sentAt: Long) {
    when {
        answered > 0 -> {
            Title("On the way", 40)
            Note("Answered ${clock(answered)}")
        }
        state == SendState.FAILED -> {
            Title("NOT SENT", 40)
            Note("The message could not be sent. Call instead.")
        }
        state == SendState.SENDING -> {
            Title("Sending...")
            if (waited > 20_000) Note("This is taking long. Call instead.")
        }
        else -> {
            Title("Sent ${clock(sentAt)}")
            Note(if (waited > 60_000) "No answer yet. Call!" else "Waiting for answer...")
        }
    }
}
