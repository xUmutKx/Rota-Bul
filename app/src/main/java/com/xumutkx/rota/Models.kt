package com.xumutkx.rota

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Mode { FLIGHT, BUS, HOTEL }

data class Query(
    val mode: Mode,
    val from: String,
    val to: String,
    val fromName: String,
    val toName: String,
    val date: String,
    val ret: String = "",
    val adults: Int = 1,
    val maxStops: Int = 2,
    val smart: Boolean = true,
    val hostel: Boolean = false,
    val femaleDorm: Boolean = false,
    val gender: String = "E"
) {
    fun key() = "${mode.name}|$from|$to|$date|$ret|$adults|$hostel"
    fun routeKey() = "${mode.name}|$from|$to"
    fun json(): JSONObject = JSONObject().apply {
        put("m", mode.name); put("f", from); put("t", to); put("fn", fromName); put("tn", toName)
        put("d", date); put("r", ret); put("a", adults); put("s", maxStops); put("sm", smart)
        put("h", hostel); put("fd", femaleDorm); put("g", gender)
    }
    fun label(): String = when (mode) {
        Mode.HOTEL -> "$toName · ${short(date)}–${short(ret)}"
        else -> "$fromName → $toName · ${short(date)}" + if (ret.isNotEmpty()) " ⇄ ${short(ret)}" else ""
    }
    companion object {
        fun of(o: JSONObject) = Query(
            Mode.valueOf(o.optString("m", "FLIGHT")), o.optString("f"), o.optString("t"),
            o.optString("fn"), o.optString("tn"), o.optString("d"), o.optString("r"),
            o.optInt("a", 1), o.optInt("s", 2), o.optBoolean("sm", true),
            o.optBoolean("h"), o.optBoolean("fd"), o.optString("g", "E")
        )
    }
}

data class Offer(
    val src: String,
    val srcName: String,
    val price: Double,
    val fee: Double = 0.0,
    val title: String = "",
    val sub: String = "",
    val dep: String = "",
    val arr: String = "",
    val stops: Int = -1,
    val dur: String = "",
    val url: String = "",
    val cached: Boolean = false,
    val fa: String = "", val ta: String = "",
    val dep2: String = "", val arr2: String = "", val dur2: String = "", val stops2: Int = -1,
    val bag: String = "", val raw: String = "",
    val lat: Double = 0.0, val lon: Double = 0.0, val img: String = ""
) {
    val total get() = price + fee
}

data class Passenger(
    val id: Long = System.currentTimeMillis(),
    val first: String = "", val last: String = "", val gender: String = "E",
    val birth: String = "", val nationality: String = "TR", val tc: String = "",
    val passport: String = "", val passportExp: String = "", val phone: String = "",
    val email: String = "", val student: Boolean = false, val miles: String = "",
    val bolbol: String = "", val isDefault: Boolean = false
) {
    fun json() = JSONObject().apply {
        put("id", id); put("f", first); put("l", last); put("g", gender); put("b", birth); put("n", nationality)
        put("tc", tc); put("p", passport); put("pe", passportExp); put("ph", phone); put("e", email)
        put("st", student); put("mi", miles); put("bb", bolbol); put("df", isDefault)
    }
    companion object {
        fun of(o: JSONObject) = Passenger(
            o.optLong("id"), o.optString("f"), o.optString("l"), o.optString("g", "E"), o.optString("b"),
            o.optString("n", "TR"), o.optString("tc"), o.optString("p"), o.optString("pe"), o.optString("ph"),
            o.optString("e"), o.optBoolean("st"), o.optString("mi"), o.optString("bb"), o.optBoolean("df")
        )
    }
}

data class Ticket(
    val id: Long = System.currentTimeMillis(),
    val kind: Mode = Mode.FLIGHT, val company: String = "", val pnr: String = "", val surname: String = "",
    val date: String = "", val time: String = "", val from: String = "", val to: String = "",
    val number: String = "", val seat: String = "", val note: String = "", val image: String = ""
) {
    fun json() = JSONObject().apply {
        put("id", id); put("k", kind.name); put("c", company); put("p", pnr); put("s", surname); put("d", date)
        put("t", time); put("f", from); put("to", to); put("n", number); put("se", seat); put("no", note); put("i", image)
    }
    companion object {
        fun of(o: JSONObject) = Ticket(
            o.optLong("id"), Mode.valueOf(o.optString("k", "FLIGHT")), o.optString("c"), o.optString("p"),
            o.optString("s"), o.optString("d"), o.optString("t"), o.optString("f"), o.optString("to"),
            o.optString("n"), o.optString("se"), o.optString("no"), o.optString("i")
        )
    }
}

data class Alarm(
    val id: Long = System.currentTimeMillis(), val q: Query, val target: Double, val last: Double,
    val rise: Boolean = true, val on: Boolean = true, val checked: Long = 0, val hist: List<Double> = emptyList()
) {
    fun json() = JSONObject().apply {
        put("id", id); put("q", q.json()); put("t", target); put("l", last); put("r", rise); put("o", on); put("c", checked)
        put("h", JSONArray().apply { hist.takeLast(30).forEach { put(it) } })
    }
    companion object {
        fun of(o: JSONObject): Alarm {
            val h = o.optJSONArray("h"); val l = ArrayList<Double>()
            if (h != null) for (i in 0 until h.length()) l.add(h.optDouble(i))
            return Alarm(o.optLong("id"), Query.of(o.getJSONObject("q")), o.optDouble("t"), o.optDouble("l"),
                o.optBoolean("r", true), o.optBoolean("o", true), o.optLong("c"), l)
        }
    }
}

data class Account(
    val id: String, val name: String, val url: String, val student: Boolean = false,
    val member: String = "", val codes: String = "", val note: String = ""
) {
    fun json() = JSONObject().apply { put("id", id); put("n", name); put("u", url); put("s", student); put("m", member); put("c", codes); put("no", note) }
    companion object {
        fun of(o: JSONObject) = Account(o.optString("id"), o.optString("n"), o.optString("u"), o.optBoolean("s"),
            o.optString("m"), o.optString("c"), o.optString("no"))
    }
}

data class Settings(
    val theme: Int = 0, val accent: Int = 0xFFFFFFFF.toInt(), val dynamic: Boolean = false,
    val tpToken: String = "", val serpKey: String = "", val parallel: Int = 5, val timeout: Int = 14,
    val alarmHours: Int = 6, val mct: Int = 180, val detour: Double = 2.2, val overnight: Boolean = true,
    val anim: Boolean = true, val inApp: Boolean = true, val smartSrc: Boolean = true,
    val seat: Int = 0, val meal: Int = 0, val bag: Int = 0, val busSeat: Int = 0
) {
    fun json() = JSONObject().apply {
        put("th", theme); put("ac", accent); put("dy", dynamic); put("tp", tpToken); put("sk", serpKey); put("pa", parallel)
        put("to", timeout); put("ah", alarmHours); put("mct", mct); put("de", detour); put("on", overnight); put("an", anim); put("ia", inApp)
        put("ss", smartSrc); put("se", seat); put("me", meal); put("bg", bag); put("bs", busSeat)
    }
    companion object {
        fun of(o: JSONObject) = Settings(
            o.optInt("th", 0), o.optInt("ac", 0xFFFFFFFF.toInt()), o.optBoolean("dy"), o.optString("tp"), o.optString("sk"),
            o.optInt("pa", 4), o.optInt("to", 18), o.optInt("ah", 6), o.optInt("mct", 180), o.optDouble("de", 2.2),
            o.optBoolean("on", true), o.optBoolean("an", true), o.optBoolean("ia", true), o.optBoolean("ss", true),
            o.optInt("se"), o.optInt("me"), o.optInt("bg"), o.optInt("bs")
        )
    }
}

val DEFAULT_ACCOUNTS = listOf(
    Account("pgs", "Pegasus", "https://web.flypgs.com/"),
    Account("thy", "Türk Hava Yolları", "https://www.turkishairlines.com/tr-tr/"),
    Account("ajet", "AJet", "https://ajet.com/tr"),
    Account("sxs", "SunExpress", "https://www.sunexpress.com/tr-tr/"),
    Account("wizz", "Wizz Air", "https://wizzair.com/tr-tr"),
    Account("enuygun", "Enuygun", "https://www.enuygun.com/"),
    Account("obilet", "Obilet", "https://www.obilet.com/"),
    Account("booking", "Booking.com", "https://www.booking.com/"),
    Account("hostelworld", "Hostelworld", "https://www.hostelworld.com/"),
    Account("airbnb", "Airbnb", "https://www.airbnb.com.tr/")
)

object Store {
    private lateinit var sp: SharedPreferences
    private var ready = false
    val passengers = mutableStateListOf<Passenger>()
    val tickets = mutableStateListOf<Ticket>()
    val alarms = mutableStateListOf<Alarm>()
    val recents = mutableStateListOf<Query>()
    val favs = mutableStateListOf<Query>()
    val accounts = mutableStateListOf<Account>()
    val sourceOn = mutableStateMapOf<String, Boolean>()
    val feeFix = mutableStateMapOf<String, Double>()
    val feePct = mutableStateMapOf<String, Double>()
    val history = HashMap<String, Double>()
    var settings by mutableStateOf(Settings())

    fun init(ctx: Context) {
        if (ready) return
        sp = ctx.applicationContext.getSharedPreferences("rota", 0)
        arr("pax").forEachObj { passengers.add(Passenger.of(it)) }
        arr("tix").forEachObj { tickets.add(Ticket.of(it)) }
        arr("alarm").forEachObj { runCatching { alarms.add(Alarm.of(it)) } }
        arr("rec").forEachObj { recents.add(Query.of(it)) }
        arr("fav").forEachObj { favs.add(Query.of(it)) }
        val acc = arr("acc"); val seen = HashSet<String>()
        acc.forEachObj { val a = Account.of(it); accounts.add(a); seen.add(a.id) }
        DEFAULT_ACCOUNTS.forEach { if (it.id !in seen) accounts.add(it) }
        runCatching { settings = Settings.of(JSONObject(sp.getString("set", "{}") ?: "{}")) }
        runCatching {
            val o = JSONObject(sp.getString("src", "{}") ?: "{}")
            o.keys().forEach { sourceOn[it] = o.getBoolean(it) }
            val f = JSONObject(sp.getString("fee", "{}") ?: "{}")
            f.keys().forEach { k -> val x = f.getJSONArray(k); feeFix[k] = x.optDouble(0); feePct[k] = x.optDouble(1) }
            val h = JSONObject(sp.getString("hist", "{}") ?: "{}")
            h.keys().forEach { history[it] = h.getDouble(it) }
        }
        ready = true
    }

    private fun arr(k: String): JSONArray = runCatching { JSONArray(sp.getString(k, "[]")) }.getOrDefault(JSONArray())
    private inline fun JSONArray.forEachObj(f: (JSONObject) -> Unit) { for (i in 0 until length()) optJSONObject(i)?.let(f) }
    private fun <T> list(l: List<T>, f: (T) -> JSONObject) = JSONArray().apply { l.forEach { put(f(it)) } }.toString()

    fun save() {
        if (!ready) return
        sp.edit()
            .putString("pax", list(passengers) { it.json() })
            .putString("tix", list(tickets) { it.json() })
            .putString("alarm", list(alarms) { it.json() })
            .putString("rec", list(recents) { it.json() })
            .putString("fav", list(favs) { it.json() })
            .putString("acc", list(accounts) { it.json() })
            .putString("set", settings.json().toString())
            .putString("src", JSONObject().apply { sourceOn.forEach { (k, v) -> put(k, v) } }.toString())
            .putString("fee", JSONObject().apply {
                (feeFix.keys + feePct.keys).forEach { put(it, JSONArray().put(feeFix[it] ?: 0.0).put(feePct[it] ?: 0.0)) }
            }.toString())
            .putString("hist", JSONObject().apply { history.entries.toList().takeLast(3000).forEach { put(it.key, it.value) } }.toString())
            .apply()
    }

    fun set(s: Settings) { settings = s; save() }
    fun isOn(s: Source) = sourceOn[s.id] ?: s.defOn
    fun fee(id: String, price: Double) = (feeFix[id] ?: 0.0) + price * (feePct[id] ?: 0.0) / 100.0
    fun addRecent(q: Query) {
        recents.removeAll { it.key() == q.key() }
        recents.add(0, q)
        while (recents.size > 12) recents.removeAt(recents.lastIndex)
        save()
    }
    fun record(mode: Mode, from: String, to: String, date: String, price: Double) {
        if (price <= 0) return
        val k = "${mode.name}|$from|$to|$date"
        val old = history[k]
        if (old == null || price < old) history[k] = price
    }
    fun favKey(q: Query) = "${q.mode.name}|${q.from}|${q.to}|${q.hostel}"
    fun isFav(q: Query) = favs.any { favKey(it) == favKey(q) }
    fun toggleFav(q: Query) { if (isFav(q)) favs.removeAll { favKey(it) == favKey(q) } else favs.add(0, q); save() }
    fun defaultPax(): Passenger? = passengers.firstOrNull { it.isDefault } ?: passengers.firstOrNull()
}

private val TR = Locale("tr", "TR")
fun parseDate(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()
fun short(s: String): String = parseDate(s)?.format(DateTimeFormatter.ofPattern("d MMM", TR)) ?: s
fun longDate(s: String): String = parseDate(s)?.format(DateTimeFormatter.ofPattern("d MMMM EEE", TR)) ?: s
fun fmtDate(s: String, p: String): String = parseDate(s)?.format(DateTimeFormatter.ofPattern(p, Locale.US)) ?: s
fun money(v: Double): String {
    if (v <= 0) return "—"
    val n = Math.round(v)
    val s = String.format(Locale.US, "%,d", n).replace(',', '.')
    return "₺$s"
}
fun compact(v: Double): String = when {
    v >= 100000 -> "${(v / 1000).toInt()}b"
    v >= 1000 -> String.format(Locale.US, "%.1fb", v / 1000).replace(".0b", "b").replace('.', ',')
    else -> v.toInt().toString()
}

val SEATS = listOf("Fark etmez", "Cam kenarı", "Koridor", "Ön sıra", "Acil çıkış")
val MEALS = listOf("Standart", "Vejetaryen", "Vegan", "Helal", "Glutensiz", "Yemek istemem")
val BAGS = listOf("Sadece kabin", "15 kg", "20 kg", "23 kg")
val BUS_SEATS = listOf("Fark etmez", "Tekli koltuk", "Cam kenarı", "Koridor", "Yanı boş", "Bayan yanı")
