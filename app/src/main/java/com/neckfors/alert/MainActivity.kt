package com.neckfors.alert

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

sealed interface Route {
    data object Welcome : Route
    data object Home : Route
    data object Counting : Route
    data object Stopped : Route
    data object Sent : Route
    data object Code : Route
    data object Done : Route
    data class Follow(val number: String) : Route
    data class Where(val number: String, val id: String) : Route
    data object People : Route
    data class PersonPage(val number: String) : Route
    data class GroupPage(val name: String) : Route
    data object History : Route
    data class HistoryMap(val index: Int) : Route
    data object Settings : Route
    data object MyAlert : Route
    data object Triggers : Route
    data object CodeSetup : Route
    data object Sharing : Route
    data object Incoming : Route
    data object Permissions : Route
    data object Backup : Route
}

/**
 * Only the countdown, alert, code and "OK" pages work over the lock screen.
 */
class MainActivity : ComponentActivity() {
    private val stack = mutableStateListOf<Route>()
    val route get() = stack.last()

    /** Redraws permission rows after returning from a settings page. */
    var resumes by mutableIntStateOf(0)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        stack.add(Route.Home)
        Countdown.finished = { if (route == Route.Counting) { if (Outgoing.visible == null) home() else sent() } }
        if (savedInstanceState == null) launched(intent) else restore(savedInstanceState)
        setContent { Content() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(COUNTING, route == Route.Counting)
        outState.putBoolean(NEEDS_CODE, Countdown.needsCode)
        outState.putLong(DEADLINE, Countdown.deadline)
    }

    /**
     * Turning the screen on can recreate the activity in the middle of a launch, so a running
     * countdown continues where it was. One that ran out long ago (process killed) is dropped.
     */
    private fun restore(state: Bundle) {
        if (Countdown.running) return reset(Route.Counting)
        val saved = state.getLong(DEADLINE)
        val left = saved - SystemClock.elapsedRealtime()
        // The same deadline still known here means it has already sent or been stopped.
        val lost = state.getBoolean(COUNTING) && saved != Countdown.deadline
        if (lost && left > -10_000 && canSend()) startCountdown(left.coerceAtLeast(1), state.getBoolean(NEEDS_CODE)) else home()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launched(intent)
    }

    override fun onResume() {
        super.onResume()
        resumes++
        GuardService.refresh(this)
    }

    override fun onDestroy() {
        if (!Countdown.needsCode) Countdown.stop()
        super.onDestroy()
    }

    fun canSend() = Store.ready && granted(Manifest.permission.SEND_SMS)

    private fun launched(intent: Intent) {
        // Reopening from the recent apps list must not send anything.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val what = if (fromHistory) QUIET else intent.getStringExtra(WHAT)
        val number = intent.getStringExtra("number").orEmpty()
        // Nothing gets past a countdown that needs a code: not the other icon, not a notification.
        if (Countdown.running && Countdown.needsCode) return reset(Route.Counting)
        when {
            what == FOLLOW -> reset(Route.Home, Route.Follow(number))
            what == WHERE -> reset(Route.Home, Route.Where(number, intent.getStringExtra("id").orEmpty()))
            !Store.ready -> reset(Route.Welcome)
            what == CODE -> reset(Route.Home, Route.Code)
            Outgoing.visible != null -> reset(Route.Sent)
            what == SEND && canSend() -> startCountdown()
            what == null && !fromSettingsIcon(intent) && mayAlertOnOpen() ->
                if (Store.prefs.onOpen == "send") startCountdown(0) else startCountdown(OPEN_COUNTDOWN, needsCode = true)
            else -> home()
        }
    }

    /** The second app icon, "Alert settings", opens without sending. */
    private fun fromSettingsIcon(intent: Intent) = intent.component?.className?.endsWith(SETTINGS_ICON) == true

    /** Someone who opens the app because they were just alerted must not send an alert back. */
    private fun mayAlertOnOpen(): Boolean {
        val recently = System.currentTimeMillis() - 10 * 60_000
        val alerted = Store.incoming.any { it.live && !it.test && it.state != InState.SHARE && it.lastAt > recently }
        return Store.prefs.onOpen != "none" && canSend() && !alerted && Store.unknown == null
    }

    private fun reset(vararg routes: Route) {
        if (!Countdown.needsCode) Countdown.stop()
        stack.clear()
        stack.addAll(routes)
        lockScreen()
    }

    fun go(next: Route) {
        stack.add(next)
        lockScreen()
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (route != Route.Home && Store.ready) return home() else finish()
        lockScreen()
    }

    fun home() = reset(if (!Store.ready) Route.Welcome else Route.Home)
    fun tab(next: Route) = if (next == Route.Home) reset(Route.Home) else reset(Route.Home, next)
    fun sent() = reset(Route.Sent)
    fun done() = reset(Route.Done)
    fun stopped() = reset(Route.Stopped)

    private fun lockScreen() {
        val r = route
        showOverLockScreen(r == Route.Counting || r == Route.Stopped || r == Route.Sent || r == Route.Done || (r == Route.Code && Outgoing.visible != null))
        val dim = Store.prefs.discreet && (r == Route.Counting || r == Route.Sent)
        window.attributes = window.attributes.apply {
            screenBrightness = if (dim) 0.02f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    fun startCountdown(millis: Long = Store.prefs.countdown * 1000L, needsCode: Boolean = false) {
        reset(Route.Counting)
        if (millis <= 0) return send()
        if (!Store.prefs.discreet) buzz(this, longArrayOf(0, 80))
        Countdown.start(this, millis, needsCode)
    }

    fun send(alert: Boolean = true) {
        Countdown.stop()
        if (!canSend()) return go(Route.Permissions)
        Outgoing.start(this, alert)
        if (Outgoing.visible == null) home() else sent()
    }

    /** Calls the first person if nobody has answered in time. Needs the sent page to be open. */
    fun autoCall() {
        val s = Outgoing.visible ?: return
        val wait = Store.prefs.autoCall
        if (wait == 0 || !s.alert || s.autoCalled || System.currentTimeMillis() - s.startedAt < wait * 1000L) return
        if (s.targets.any { it.state >= TargetState.COMING } || !granted(Manifest.permission.CALL_PHONE)) return
        s.autoCalled = true
        Store.save()
        startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", s.targets.first().number, null)))
    }

    @Composable
    private fun Content() {
        Store.version.intValue // redraw when stored values change
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(1000)
                now = System.currentTimeMillis()
                if (route == Route.Sent) autoCall()
            }
        }
        BackHandler {
            when {
                route != Route.Counting -> back()
                !Countdown.needsCode -> finishAndRemoveTask()
            }
        }
        when (val r = route) {
            Route.Welcome -> WelcomeScreen(this)
            Route.Home -> if (Store.unknown != null) UnknownScreen(this) else HomeScreen(this, now)
            Route.Counting -> CountdownScreen(this, onCancel = { Countdown.stop(); home() })
            Route.Stopped -> DoneScreen(t("Cancelled. Nothing was sent.", "Avbrutet. Inget skickades.")) { home(); finishAndRemoveTask() }
            Route.Sent -> SentScreen(this, now)
            Route.Code -> CodeScreen(this)
            Route.Done -> DoneScreen(t("Everyone was told you're OK", "Alla har fått veta att du är OK")) { home(); finishAndRemoveTask() }
            is Route.Follow -> FollowScreen(this, r.number, now)
            is Route.Where -> WhereScreen(this, r.number, r.id)
            Route.People -> PeopleScreen(this)
            is Route.PersonPage -> PersonScreen(this, r.number)
            is Route.GroupPage -> GroupScreen(this, r.name)
            Route.History -> HistoryScreen(this)
            is Route.HistoryMap -> HistoryMapScreen(this, r.index)
            Route.Settings -> SettingsScreen(this)
            Route.MyAlert -> MyAlertScreen(this)
            Route.Triggers -> TriggersScreen(this)
            Route.CodeSetup -> CodeSetupScreen(this)
            Route.Sharing -> SharingScreen(this)
            Route.Incoming -> IncomingScreen(this)
            Route.Permissions -> PermissionsScreen(this)
            Route.Backup -> BackupScreen(this)
        }
    }

    companion object {
        const val WHAT = "what"
        const val QUIET = "quiet"
        const val SEND = "send"
        const val CODE = "code"
        const val FOLLOW = "follow"
        const val WHERE = "where"
        private const val SETTINGS_ICON = ".SettingsIcon"
        private const val COUNTING = "counting"
        private const val NEEDS_CODE = "needsCode"
        private const val OPEN_COUNTDOWN = 10_000L
        private const val DEADLINE = "deadline"

        fun intent(c: Context, what: String, number: String = ""): Intent =
            Intent(c, MainActivity::class.java).putExtra(WHAT, what).putExtra("number", number)
    }
}
