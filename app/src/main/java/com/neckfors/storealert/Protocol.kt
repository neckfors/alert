package com.neckfors.storealert

/** The SMS texts both phones exchange. The tag at the end is what the app recognises. */
enum class Msg(val tag: String, val text: String) {
    SOON("#SA1", "Store Alert: come by when you can."),
    NOW("#SA2", "Store Alert: COME NOW!"),
    FALSE_ALARM("#SA0", "Store Alert: false alarm, all is fine."),
    COMING("#SA9", "Store Alert: on the way.");

    val sms get() = "$text $tag"

    companion object {
        fun parse(body: String): Msg? = entries.firstOrNull { body.trimEnd().endsWith(it.tag) }
    }
}

/** Compares the last digits, so 070-123 45 67 matches +46701234567. */
fun samePhone(a: String, b: String): Boolean {
    val x = a.filter(Char::isDigit)
    val y = b.filter(Char::isDigit)
    if (x.length < 7 || y.length < 7) return x.isNotEmpty() && x == y
    val n = minOf(x.length, y.length, 9)
    return x.takeLast(n) == y.takeLast(n)
}
