package com.neckfors.alert

import android.content.Context

/** Everything my phone does about my own alert. */
object Outgoing {
    /** The running alert as far as the screen may show it. A forced one is invisible. */
    val visible get() = Store.session?.takeUnless { it.forced }

    fun start(c: Context, alert: Boolean) {
        val to = Store.recipients()
        if (to.isEmpty()) return
        val now = System.currentTimeMillis()
        val text = if (alert) Store.prefs.message else t("I'm sharing my location.", "Jag delar min plats.")
        val s = Session(newId(), alert, now, text)
        s.share = !alert || Store.prefs.shareLocation
        s.lastSent = now
        s.targets.addAll(to.map { Target(it.number, it.name, it.hasApp) })
        Store.session = s
        Store.log(t("You: ", "Du: ") + text, s.targets.joinToString { it.name })
        val wire = wire(c, s, if (alert) Kind.ALERT else Kind.SHARE, text)
        s.targets.forEach { transmit(c, it.number, wire, track = true) }
        GuardService.refresh(c)
    }

    private fun wire(c: Context, s: Session, kind: Kind, text: String, extra: Int? = null) = Wire(
        kind, s.id, text,
        if (s.share) Locator.current(c) else null,
        battery(c),
        extra ?: if (s.share) interval(c, s) else null,
    )

    fun interval(c: Context, s: Session) = effectiveInterval(
        Store.prefs.interval, s.targets.count { it.hasApp },
        Store.prefs.saveBattery && battery(c) < 15,
    )

    /** A position update to everyone with the app. After a forced cancel it goes as a data text. */
    fun update(c: Context, only: String? = null) {
        val s = Store.session?.takeIf { it.share } ?: return
        if (only == null) s.lastSent = System.currentTimeMillis()
        Store.save()
        val wire = wire(c, s, Kind.LOCATION, t("My location.", "Min plats."))
        if (wire.pos == null) return
        s.targets.filter { it.hasApp && (only == null || it.number == only) }
            .forEach { transmit(c, it.number, wire, hidden = s.forced) }
    }

    fun retry(c: Context, target: Target) {
        val s = Store.session ?: return
        target.state = TargetState.SENDING
        Store.save()
        transmit(c, target.number, wire(c, s, if (s.alert) Kind.ALERT else Kind.SHARE, s.text), track = true)
    }

    fun note(c: Context, text: String) {
        val s = visible ?: return
        val wire = wire(c, s, Kind.NOTE, text)
        s.targets.forEach { transmit(c, it.number, wire) }
    }

    /** Checks a typed code and acts on it. The screen treats REAL and HELP exactly alike. */
    fun code(c: Context, code: String): CodeResult {
        val result = Codes.check(code, Store.salt, Store.realCode, Store.helpCode)
        when (result) {
            CodeResult.REAL -> cancel(c)
            CodeResult.HELP -> force(c)
            CodeResult.WRONG -> wrong(c)
        }
        return result
    }

    /** A code typed before anything was sent. As with [code], the screen treats REAL and HELP alike. */
    fun stopCountdown(c: Context, code: String): CodeResult {
        val result = Codes.check(code, Store.salt, Store.realCode, Store.helpCode)
        if (result == CodeResult.WRONG) return result
        Countdown.stop()
        Store.log(t("You stopped an alert before it was sent", "Du stoppade ett larm innan det skickades"), t("With code", "Med kod"))
        if (result == CodeResult.HELP) forceUnsent(c)
        return result
    }

    /**
     * The help code during the countdown. A real stop sends nothing, so nothing may show up in the
     * messaging app here: the others are told by data texts only.
     */
    private fun forceUnsent(c: Context) {
        val to = Store.recipients()
        if (to.isEmpty()) return
        val now = System.currentTimeMillis()
        val s = Session(newId(), true, now, Store.prefs.message)
        s.share = true
        s.forced = true
        s.lastSent = now
        s.targets.addAll(to.map { Target(it.number, it.name, it.hasApp) })
        Store.session = s
        Store.save()
        val wire = Wire(Kind.CANCEL, s.id, t("I'm OK now.", "Jag är OK nu."), extra = CancelMarker.make(s.id, true))
        s.targets.filter { it.hasApp }.forEach { transmit(c, it.number, wire, hidden = true) }
        update(c)
        GuardService.refresh(c)
    }

    private fun cancel(c: Context) {
        val s = Store.session ?: return
        val wire = Wire(
            Kind.CANCEL, s.id, t("I'm OK now.", "Jag är OK nu."),
            extra = CancelMarker.make(s.id, false),
        )
        Store.session = null
        if (!s.forced) logCancel()
        s.targets.forEach { transmit(c, it.number, wire) }
        Notifications.clearAnswers(c)
        GuardService.refresh(c)
    }

    /** Looks like a cancel on this phone and in its texts, tells the others the opposite. */
    private fun force(c: Context) {
        val s = Store.session ?: return
        if (s.forced) return
        s.forced = true
        s.share = true
        logCancel()
        val wire = Wire(
            Kind.CANCEL, s.id, t("I'm OK now.", "Jag är OK nu."),
            extra = CancelMarker.make(s.id, true),
        )
        // Someone without the app would read "I'm OK", so they get nothing.
        s.targets.filter { it.hasApp }.forEach { transmit(c, it.number, wire) }
        Notifications.clearAnswers(c)
        update(c)
        GuardService.refresh(c)
    }

    private fun logCancel() = Store.log(t("You cancelled the alert", "Du avbröt larmet"), t("With code", "Med kod"))

    private fun wrong(c: Context) {
        val s = Store.session ?: return
        s.wrong++
        Store.save()
        if (s.wrong == 3 && Store.prefs.warnWrong) {
            val wire = Wire(Kind.WRONG_CODE, s.id, t("Wrong code entered 3 times.", "Fel kod angiven 3 gånger."))
            s.targets.filter { it.hasApp }.forEach { transmit(c, it.number, wire, hidden = true) }
        }
    }
}
