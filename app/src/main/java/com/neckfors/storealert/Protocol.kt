package com.neckfors.storealert

import java.security.MessageDigest
import java.util.Locale
import kotlin.random.Random

/** What an SMS means. The code is what travels in the tag. */
enum class Kind(val code: String) {
    ALERT("A"), SHARE("S"), LOCATION("L"), CANCEL("C"), WRONG_CODE("W"), WHERE("Q"),
    COMING("Y"), CANT("N"), ARRIVED("V"), OTHER_COMING("O"), NOTE("M"), TEST("T"),
    HIDDEN_PING("H"), HIDDEN_OK("K");
}

data class Pos(val lat: Double, val lon: Double, val acc: Int = 0)

/**
 * One message. On the wire: "Name: text [map link] #AL;kind;id;lat;lon;acc;battery;extra",
 * so a person without the app can still read it.
 */
data class Wire(
    val kind: Kind,
    val id: String,
    val name: String,
    val text: String,
    val pos: Pos? = null,
    val battery: Int? = null,
    /** Update interval in minutes, or the cancel marker. */
    val extra: Int? = null,
) {
    fun encode(): String {
        val link = pos?.let { " https://maps.google.com/?q=${num(it.lat)},${num(it.lon)}" }.orEmpty()
        val fields = listOf(
            kind.code, id, pos?.let { num(it.lat) }, pos?.let { num(it.lon) }, pos?.acc, battery, extra,
        ).joinToString(";") { it?.toString().orEmpty() }.trimEnd(';')
        return "$name: ${text.replace(TAG, "")}$link $TAG$fields"
    }

    companion object {
        private const val TAG = "#AL;"
        private val LINK = Regex("\\s*https://maps\\.google\\.com/\\?q=\\S+$")

        private fun num(d: Double) = String.format(Locale.ROOT, "%.5f", d)

        fun parse(body: String): Wire? {
            val at = body.lastIndexOf(TAG)
            if (at < 0) return null
            val f = body.substring(at + TAG.length).trim().split(';')
            val kind = Kind.entries.firstOrNull { it.code == f[0] } ?: return null
            val id = f.getOrNull(1)?.takeIf { it.isNotEmpty() && it.all(Char::isLetterOrDigit) } ?: return null
            val head = body.substring(0, at).trim().replace(LINK, "")
            val lat = f.getOrNull(2)?.toDoubleOrNull()
            val lon = f.getOrNull(3)?.toDoubleOrNull()
            val pos = if (lat != null && lon != null) Pos(lat, lon, f.getOrNull(4)?.toIntOrNull() ?: 0) else null
            return Wire(
                kind, id, head.substringBefore(": ", ""), head.substringAfter(": "), pos,
                f.getOrNull(5)?.toIntOrNull(), f.getOrNull(6)?.toIntOrNull(),
            )
        }
    }
}

/**
 * A real and a forced cancel read the same. Only this number tells them apart, and it looks random
 * to someone holding the phone.
 */
object CancelMarker {
    fun isForced(id: String, marker: Int) = (marker + id.sumOf { it.code }) % 7 == 3

    fun make(id: String, forced: Boolean, random: Random = Random): Int {
        while (true) {
            val n = random.nextInt(1000, 10000)
            if (isForced(id, n) == forced) return n
        }
    }
}

enum class CodeResult { REAL, HELP, WRONG }

object Codes {
    fun hash(code: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest("$salt:$code".toByteArray()).joinToString("") { "%02x".format(it) }

    fun check(code: String, salt: String, real: String, help: String): CodeResult = when (hash(code, salt)) {
        real -> CodeResult.REAL
        help -> CodeResult.HELP
        else -> CodeResult.WRONG
    }
}

fun newId(random: Random = Random): String = random.nextInt(46656, 1679615).toString(36)

/** How long without an update before the receiver is warned. */
fun lostAfterMillis(intervalMinutes: Int): Long = maxOf(10.0, intervalMinutes * 2.5).times(60_000).toLong()

/** Slower updates for more people, so Android's limit on sending texts is not reached. */
fun effectiveInterval(chosen: Int, people: Int, lowBattery: Boolean): Int =
    maxOf(chosen, people + 1) * if (lowBattery) 2 else 1

/** Compares the last digits, so 070-123 45 67 matches +46701234567. */
fun samePhone(a: String, b: String): Boolean {
    val x = a.filter(Char::isDigit)
    val y = b.filter(Char::isDigit)
    if (x.length < 7 || y.length < 7) return x.isNotEmpty() && x == y
    val n = minOf(x.length, y.length, 9)
    return x.takeLast(n) == y.takeLast(n)
}
