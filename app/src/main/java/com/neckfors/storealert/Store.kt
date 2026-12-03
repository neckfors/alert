package com.neckfors.storealert

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import java.text.DateFormat
import java.util.Date

enum class Role { SENDER, RECEIVER }

enum class SendState { NONE, SENDING, SENT, FAILED }

/** Settings and the latest alert, kept in SharedPreferences. Reading [version] makes Compose redraw. */
class Store(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("store", Context.MODE_PRIVATE)

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        p.edit().apply(block).apply()
        version.intValue++
    }

    var role: Role?
        get() = p.getString("role", null)?.let(Role::valueOf)
        set(v) = edit { putString("role", v?.name) }

    var number: String
        get() = p.getString("number", "")!!
        set(v) = edit { putString("number", v.trim()) }

    val configured get() = role != null && number.isNotEmpty()

    var sendState: SendState
        get() = SendState.valueOf(p.getString("sendState", SendState.NONE.name)!!)
        set(v) = edit { putString("sendState", v.name) }

    var sentAt: Long
        get() = p.getLong("sentAt", 0)
        set(v) = edit { putLong("sentAt", v) }

    var answeredAt: Long
        get() = p.getLong("answeredAt", 0)
        set(v) = edit { putLong("answeredAt", v) }

    var lastAlertAt: Long
        get() = p.getLong("lastAlertAt", 0)
        set(v) = edit { putLong("lastAlertAt", v) }

    companion object {
        val version = mutableIntStateOf(0)
    }
}

fun clock(time: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(time))

fun dayAndClock(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))
