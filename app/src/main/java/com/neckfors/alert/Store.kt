package com.neckfors.alert

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class Person(var number: String, var name: String) {
    var gets = true
    var canAlarm = true
    var loud = true
    var mayLocate = false
    var hasApp = true
    var sound = ""

    fun json(): JSONObject = JSONObject().put("number", number).put("name", name).put("gets", gets)
        .put("canAlarm", canAlarm).put("loud", loud).put("mayLocate", mayLocate).put("hasApp", hasApp).put("sound", sound)

    companion object {
        fun of(o: JSONObject) = Person(o.getString("number"), o.getString("name")).apply {
            gets = o.optBoolean("gets", true)
            canAlarm = o.optBoolean("canAlarm", true)
            loud = o.optBoolean("loud", true)
            mayLocate = o.optBoolean("mayLocate")
            hasApp = o.optBoolean("hasApp", true)
            sound = o.optString("sound")
        }
    }
}

class Group(var name: String, val numbers: MutableList<String>) {
    fun json(): JSONObject = JSONObject().put("name", name).put("numbers", JSONArray(numbers))

    companion object {
        fun of(o: JSONObject) = Group(o.getString("name"), o.getJSONArray("numbers").strings())
    }
}

enum class TargetState { SENDING, SENT, DELIVERED, FAILED, COMING, CANT, ARRIVED }

/** Someone the running alert went to. */
class Target(val number: String, val name: String, val hasApp: Boolean) {
    var state = TargetState.SENDING
    var at = 0L
    var pos: Pos? = null

    fun json(): JSONObject = JSONObject().put("number", number).put("name", name).put("hasApp", hasApp)
        .put("state", state.name).put("at", at).putPos(pos)

    companion object {
        fun of(o: JSONObject) = Target(o.getString("number"), o.getString("name"), o.optBoolean("hasApp", true)).apply {
            state = TargetState.valueOf(o.getString("state"))
            at = o.optLong("at")
            pos = o.pos()
        }
    }
}

/** My own running alert or location sharing. It ends only with a code. */
class Session(val id: String, val alert: Boolean, val startedAt: Long, val text: String) {
    var share = true
    var forced = false
    var wrong = 0
    var lastSent = 0L
    var lastReminder = startedAt
    var lastGasp = false
    var autoCalled = false
    val targets = mutableListOf<Target>()

    fun json(): JSONObject = JSONObject().put("id", id).put("alert", alert).put("startedAt", startedAt).put("text", text)
        .put("share", share).put("forced", forced).put("wrong", wrong).put("lastSent", lastSent)
        .put("lastReminder", lastReminder).put("lastGasp", lastGasp).put("autoCalled", autoCalled)
        .put("targets", JSONArray(targets.map { it.json() }))

    companion object {
        fun of(o: JSONObject) = Session(o.getString("id"), o.getBoolean("alert"), o.getLong("startedAt"), o.getString("text")).apply {
            share = o.optBoolean("share", true)
            forced = o.optBoolean("forced")
            wrong = o.optInt("wrong")
            lastSent = o.optLong("lastSent")
            lastReminder = o.optLong("lastReminder")
            lastGasp = o.optBoolean("lastGasp")
            autoCalled = o.optBoolean("autoCalled")
            targets.addAll(o.getJSONArray("targets").objects().map(Target::of))
        }
    }
}

enum class InState { ALARM, ANSWERED, SHARE, CANCELLED, FORCED, LOST }

class Point(val pos: Pos, val at: Long)

/** Someone else's alert or sharing that I am following. One per number. */
class Incoming(val number: String, var id: String, var name: String) {
    var text = ""
    var startedAt = System.currentTimeMillis()
    var state = InState.ALARM
    var lastAt = startedAt
    var endedAt = 0L
    var interval = 0
    var battery: Int? = null
    var answer: Kind? = null
    var test = false
    var warning = ""
    val points = mutableListOf<Point>()
    val extra = mutableListOf<String>()

    val live get() = state != InState.CANCELLED

    fun json(): JSONObject = JSONObject().put("number", number).put("id", id).put("name", name).put("text", text)
        .put("startedAt", startedAt).put("state", state.name).put("lastAt", lastAt).put("endedAt", endedAt)
        .put("interval", interval).put("battery", battery ?: -1).put("answer", answer?.name.orEmpty())
        .put("test", test).put("warning", warning)
        .put("points", JSONArray(points.map { JSONObject().put("at", it.at).putPos(it.pos) }))
        .put("extra", JSONArray(extra))

    companion object {
        fun of(o: JSONObject) = Incoming(o.getString("number"), o.getString("id"), o.getString("name")).apply {
            text = o.optString("text")
            startedAt = o.optLong("startedAt")
            state = InState.valueOf(o.getString("state"))
            lastAt = o.optLong("lastAt")
            endedAt = o.optLong("endedAt")
            interval = o.optInt("interval")
            battery = o.optInt("battery", -1).takeIf { it >= 0 }
            answer = o.optString("answer").takeIf { it.isNotEmpty() }?.let(Kind::valueOf)
            test = o.optBoolean("test")
            warning = o.optString("warning")
            points.addAll(o.getJSONArray("points").objects().mapNotNull { p -> p.pos()?.let { Point(it, p.getLong("at")) } })
            extra.addAll(o.getJSONArray("extra").strings())
        }
    }
}

class Event(val at: Long, val title: String, val detail: String, val pos: Pos? = null) {
    fun json(): JSONObject = JSONObject().put("at", at).put("title", title).put("detail", detail).putPos(pos)

    companion object {
        fun of(o: JSONObject) = Event(o.getLong("at"), o.getString("title"), o.getString("detail"), o.pos())
    }
}

/** Settings, kept as one JSON object so that backup is simply that object. */
class Prefs(val o: JSONObject) {
    private fun set(key: String, v: Any) {
        o.put(key, v)
        Store.save()
    }

    var swedish: Boolean get() = o.optBoolean("swedish", Locale.getDefault().language == "sv"); set(v) = set("swedish", v)
    var message: String get() = o.optString("message", "COME NOW"); set(v) = set("message", v)
    /** Empty means everyone marked "gets my alerts", otherwise a group name. */
    var sendTo: String get() = o.optString("sendTo"); set(v) = set("sendTo", v)
    var countdown: Int get() = o.optInt("countdown", 3); set(v) = set("countdown", v)
    var shareLocation: Boolean get() = o.optBoolean("shareLocation", true); set(v) = set("shareLocation", v)
    var autoCall: Int get() = o.optInt("autoCall", 0); set(v) = set("autoCall", v)
    var discreet: Boolean get() = o.optBoolean("discreet"); set(v) = set("discreet", v)
    /** What a tap on the app icon does: "count" down until a code stops it, "send" at once, or "none". */
    var onOpen: String get() = o.optString("onOpen", "count"); set(v) = set("onOpen", v)
    var lockButton: Boolean get() = o.optBoolean("lockButton", true); set(v) = set("lockButton", v)
    var shake: Boolean get() = o.optBoolean("shake"); set(v) = set("shake", v)
    var interval: Int get() = o.optInt("interval", 4); set(v) = set("interval", v)
    var remind: Int get() = o.optInt("remind", 30); set(v) = set("remind", v)
    var saveBattery: Boolean get() = o.optBoolean("saveBattery", true); set(v) = set("saveBattery", v)
    var lastGasp: Boolean get() = o.optBoolean("lastGasp", true); set(v) = set("lastGasp", v)
    var sound: String get() = o.optString("sound"); set(v) = set("sound", v)
    var volume: Int get() = o.optInt("volume", 100); set(v) = set("volume", v)
    var gradual: Boolean get() = o.optBoolean("gradual"); set(v) = set("gradual", v)
    var vibrate: Boolean get() = o.optBoolean("vibrate", true); set(v) = set("vibrate", v)
    var torch: Boolean get() = o.optBoolean("torch", true); set(v) = set("torch", v)
    var speak: Boolean get() = o.optBoolean("speak"); set(v) = set("speak", v)
    var ringMinutes: Int get() = o.optInt("ringMinutes", 5); set(v) = set("ringMinutes", v)
    var warnWrong: Boolean get() = o.optBoolean("warnWrong", true); set(v) = set("warnWrong", v)
}

/**
 * All state, in memory and saved as JSON. Used from the main thread only.
 * The getters read [version], so Compose redraws whatever read them after the next [save].
 */
object Store {
    val version = mutableIntStateOf(0)
    private lateinit var sp: SharedPreferences

    var prefs = Prefs(JSONObject()); private set
        get() { version.intValue; return field }
    val people = mutableListOf<Person>()
        get() { version.intValue; return field }
    val groups = mutableListOf<Group>()
        get() { version.intValue; return field }
    val blocked = mutableListOf<String>()
        get() { version.intValue; return field }
    var session: Session? = null
        get() { version.intValue; return field }
    val incoming = mutableListOf<Incoming>()
        get() { version.intValue; return field }
    val history = mutableListOf<Event>()
        get() { version.intValue; return field }
    /** An alert from a number that is not in the list yet: number to message text. */
    var unknown: Pair<String, String>? = null
        get() { version.intValue; return field }
    var salt = ""
    var realCode = ""
        get() { version.intValue; return field }
    var helpCode = ""
        get() { version.intValue; return field }

    val hasCodes get() = realCode.isNotEmpty() && helpCode.isNotEmpty()
    val ready get() = hasCodes && people.isNotEmpty()

    fun init(c: Context) {
        sp = c.getSharedPreferences("alert", Context.MODE_PRIVATE)
        val d = JSONObject(sp.getString("data", "{}")!!)
        read(d)
        salt = d.optString("salt").ifEmpty { newId() + newId() }
        realCode = d.optString("realCode")
        helpCode = d.optString("helpCode")
        session = d.optJSONObject("session")?.let(Session::of)
        d.optJSONArray("incoming")?.let { a -> incoming.addAll(a.objects().map(Incoming::of)) }
        d.optJSONArray("history")?.let { a -> history.addAll(a.objects().map(Event::of)) }
        d.optJSONArray("unknown")?.let { unknown = it.getString(0) to it.getString(1) }
        if (people.isEmpty()) migrate(c)
    }

    /** Version 1 had exactly one other phone. */
    private fun migrate(c: Context) {
        val old = c.getSharedPreferences("store", Context.MODE_PRIVATE)
        val number = old.getString("number", "").orEmpty()
        if (number.isEmpty()) return
        people.add(Person(number, number))
        old.edit().clear().apply()
        save()
    }

    private fun read(d: JSONObject) {
        prefs = Prefs(d.optJSONObject("prefs") ?: JSONObject())
        d.optJSONArray("people")?.let { a -> people.clear(); people.addAll(a.objects().map(Person::of)) }
        d.optJSONArray("groups")?.let { a -> groups.clear(); groups.addAll(a.objects().map(Group::of)) }
        d.optJSONArray("blocked")?.let { blocked.clear(); blocked.addAll(it.strings()) }
    }

    /** Settings and people only. Codes are never exported. */
    fun backup(): JSONObject = JSONObject().put("prefs", prefs.o)
        .put("people", JSONArray(people.map { it.json() }))
        .put("groups", JSONArray(groups.map { it.json() }))
        .put("blocked", JSONArray(blocked))

    fun restore(text: String): Boolean = try {
        val d = JSONObject(text)
        require(d.has("people"))
        read(d)
        save()
        true
    } catch (e: Exception) {
        false
    }

    fun save() {
        val d = backup().put("salt", salt).put("realCode", realCode).put("helpCode", helpCode)
            .put("incoming", JSONArray(incoming.map { it.json() }))
            .put("history", JSONArray(history.map { it.json() }))
        session?.let { d.put("session", it.json()) }
        unknown?.let { d.put("unknown", JSONArray(listOf(it.first, it.second))) }
        sp.edit().putString("data", d.toString()).apply()
        version.intValue++
    }

    fun person(number: String) = people.firstOrNull { samePhone(it.number, number) }
    fun following(number: String) = incoming.firstOrNull { samePhone(it.number, number) }

    fun recipients(): List<Person> {
        val group = groups.firstOrNull { it.name == prefs.sendTo }
        return if (group == null) people.filter { it.gets }
        else people.filter { p -> group.numbers.any { samePhone(it, p.number) } }
    }

    fun log(title: String, detail: String, pos: Pos? = null) {
        history.add(0, Event(System.currentTimeMillis(), title, detail, pos))
        while (history.size > 100) history.removeAt(history.lastIndex)
        save()
    }
}

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifications.channels(this)
    }
}

/** The two languages sit next to each other where they are used. */
fun t(en: String, sv: String) = if (Store.prefs.swedish) sv else en

fun clock(time: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(time))

fun dayAndClock(time: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

fun JSONArray.objects() = List(length()) { getJSONObject(it) }
fun JSONArray.strings() = MutableList(length()) { getString(it) }
fun JSONObject.putPos(p: Pos?): JSONObject = apply { if (p != null) put("lat", p.lat).put("lon", p.lon).put("acc", p.acc) }
fun JSONObject.pos(): Pos? = if (has("lat")) Pos(getDouble("lat"), getDouble("lon"), optInt("acc")) else null
