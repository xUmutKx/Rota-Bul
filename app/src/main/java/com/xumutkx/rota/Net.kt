package com.xumutkx.rota

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

object Http {
    suspend fun get(url: String, timeout: Int = 12000): String? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = timeout; c.readTimeout = timeout
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36")
            c.setRequestProperty("Accept", "application/json,text/html,*/*")
            try {
                if (c.responseCode in 200..299) c.inputStream.bufferedReader().readText() else null
            } finally { c.disconnect() }
        }.getOrNull()
    }
}

/** Headless WebView: loads a real page (same as a browser would) and reads prices from DOM. */
object WebEngine {
    const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun scrape(ctx: Context, url: String, js: String, timeoutMs: Long): String? = withContext(Dispatchers.Main) {
        val wv = WebView(ctx.applicationContext)
        try {
            wv.settings.javaScriptEnabled = true
            wv.settings.domStorageEnabled = true
            wv.settings.blockNetworkImage = true
            wv.settings.loadsImagesAutomatically = false
            wv.settings.userAgentString = UA
            wv.webViewClient = WebViewClient()
            wv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY))
            wv.layout(0, 0, 1080, 2400)
            wv.loadUrl(url)
            val t0 = SystemClock.uptimeMillis()
            var last: String? = null
            var best: String? = null
            delay(2500)
            while (SystemClock.uptimeMillis() - t0 < timeoutMs) {
                val res = eval(wv, js)
                if (res != null && res.length > 4) {
                    if (res == last) return@withContext res
                    last = res; best = res
                }
                delay(1400)
            }
            best
        } catch (e: Throwable) {
            null
        } finally {
            runCatching { wv.stopLoading(); wv.destroy() }
        }
    }

    private suspend fun eval(wv: WebView, js: String): String? = suspendCancellableCoroutine { c ->
        wv.evaluateJavascript(js) { v -> if (c.isActive) c.resume(decode(v)) }
    }

    private fun decode(v: String?): String? = try {
        if (v == null || v == "null") null else JSONTokener(v).nextValue() as? String
    } catch (e: Exception) { null }

    const val GF_JS = """(function(){var o=[];var s={};document.querySelectorAll('[aria-label]').forEach(function(e){var a=e.getAttribute('aria-label');if(a&&a.indexOf('Turkish lira')>=0&&a.indexOf('Leaves')>=0&&!s[a]){s[a]=1;o.push(a);}});return JSON.stringify(o.slice(0,80));})()"""

    const val GENERIC_JS = """(function(){
var re=/(?:(?:₺|TL|TRY)\s?([0-9][0-9.,]{1,10}))|(?:([0-9][0-9.,]{1,10})\s?(?:TL|₺|TRY))/;
var out=[],seen={};var els=document.body?document.body.getElementsByTagName('*'):[];
for(var i=0;i<els.length&&out.length<90;i++){var e=els[i];
 if(e.children.length>3)continue;var tag=e.tagName;if(tag=='SCRIPT'||tag=='STYLE'||tag=='OPTION')continue;
 var t=(e.innerText||'').trim();if(!t||t.length>32)continue;var m=t.match(re);if(!m)continue;
 if(e.closest&&e.closest('s,del,strike'))continue;var st=getComputedStyle(e);if(st&&st.textDecorationLine&&st.textDecorationLine.indexOf('line-through')>=0)continue;
 var NT=__NT__;var c=e,cx='';for(var k=0;k<11&&c.parentElement;k++){var pc=c.parentElement;var it=(pc.innerText||'');if(it.length>1600)break;c=pc;cx=it;var nl=it.split('\n').length;
  if(NT){var tm=it.match(/\b\d{1,2}:\d{2}\b/g);if(tm&&tm.length>=2&&nl>=4&&it.length>=60)break;}else if(it.length>=90&&nl>=4)break;}
 if(cx.length>800)cx=cx.substring(0,800);
 var pv=m[1]||m[2];var key=pv+'|'+cx.substring(0,90);if(seen[key])continue;seen[key]=1;
 var a=(c.tagName=='A'&&c.href)?c:c.querySelector('a[href]');
 out.push({p:pv,t:cx,h:a?a.href:''});}
return JSON.stringify(out);})()"""
}

object Parse {
    fun price(raw: String): Double? {
        var s = raw.trim().replace(" ", "").replace("\u00a0", "")
        if (s.isEmpty()) return null
        val lastDot = s.lastIndexOf('.'); val lastCom = s.lastIndexOf(',')
        s = if (lastDot >= 0 && lastCom >= 0) {
            if (lastCom > lastDot) s.replace(".", "").replace(',', '.') else s.replace(",", "")
        } else if (lastDot >= 0 || lastCom >= 0) {
            val i = maxOf(lastDot, lastCom); val after = s.length - i - 1
            if (after == 3) s.replace(".", "").replace(",", "") else s.replace(",", ".").let { x -> val j = x.lastIndexOf('.'); x.substring(0, j).replace(".", "") + x.substring(j) }
        } else s
        return s.toDoubleOrNull()
    }

    private val TIME = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b")
    private val DUR = Regex("(\\d{1,2})\\s?(?:saat|sa|hr|h)\\b\\.?\\s?(?:(\\d{1,2})\\s?(?:dk|min|m)\\b\\.?)?", RegexOption.IGNORE_CASE)
    private val STOPS = Regex("(\\d)\\s?(?:aktarma|stop|durak|transfer)", RegexOption.IGNORE_CASE)
    private val STOPALL = Regex("(?:direkt|aktarmasız|nonstop|direct)|(\\d)\\s?(?:aktarma|stops?|durak|transfer)")
    private val IATA = Regex("\\b[A-Z]{3}\\b")

    fun generic(src: Source, json: String, mode: Mode, q: Query): List<Offer> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val (lo, hi) = when (mode) { Mode.FLIGHT -> 250.0 to 900000.0; Mode.BUS -> 80.0 to 40000.0; Mode.HOTEL -> 100.0 to 900000.0 }
        val out = ArrayList<Offer>(); val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val p = price(o.optString("p")) ?: continue
            if (p < lo || p > hi) continue
            val text = o.optString("t")
            val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            val times = TIME.findAll(text).map { it.value }.toList()
            if (mode != Mode.HOTEL && times.isEmpty()) continue
            val company = AIRLINES.firstOrNull { text.contains(it, ignoreCase = true) }
            val title = when (mode) {
                Mode.HOTEL -> lines.firstOrNull { l -> l.length in 4..70 && l.any { it.isLetter() } && !l.contains("₺") && !l.contains("TL") && l.count { it.isDigit() } < 4 } ?: src.name
                else -> company ?: lines.firstOrNull { l -> l.length in 3..40 && l.count { it.isLetter() } > 3 && !TIME.containsMatchIn(l) && !l.contains("₺") && !l.contains("TL") } ?: src.name
            }
            if (mode == Mode.HOTEL && q.femaleDorm && !Regex("female|kadın|women|bayan", RegexOption.IGNORE_CASE).containsMatchIn(text)) continue
            val low = text.lowercase()
            val stopList = STOPALL.findAll(low).map { m -> if (m.groupValues[1].isNotEmpty()) m.groupValues[1].toInt() else 0 }.toList()
            val stops = if (mode != Mode.FLIGHT) -1 else stopList.firstOrNull() ?: -1
            val stops2 = if (mode == Mode.FLIGHT && q.ret.isNotEmpty()) stopList.getOrElse(1) { -1 } else -1
            if (mode == Mode.FLIGHT && (stops > q.maxStops || stops2 > q.maxStops)) continue
            val durs = DUR.findAll(text).map { it.value.trim() }.filter { it.any { c -> c.isLetter() } }.toList()
            val codes = IATA.findAll(text).map { it.value }.filter { Places.get(it) != null }.toList()
            val twoLegs = mode == Mode.FLIGHT && q.ret.isNotEmpty() && times.size >= 4
            val sub = when (mode) {
                Mode.HOTEL -> lines.drop(1).filter { l -> !l.contains("₺") && !l.contains("TL") && l.length in 3..60 }.take(2).joinToString(" · ")
                Mode.BUS -> lines.filter { l -> l.length in 3..50 && !TIME.containsMatchIn(l) && !l.contains("₺") && !l.contains("TL") && l != title }.take(2).joinToString(" · ")
                else -> ""
            }
            val bag = when {
                Regex("sadece kabin|kabin bagaj|cabin bag|carry-on only|bagaj hariç", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Kabin"
                Regex("bagaj dahil|\\d{2}\\s?kg|checked bag", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "Bagaj dahil"
                else -> ""
            }
            val key = "${p.toInt()}|${times.firstOrNull()}|$title"
            if (!seen.add(key)) continue
            val href = o.optString("h")
            out.add(Offer(src.id, src.name, p, Store.fee(src.id, p), title, sub, times.getOrElse(0) { "" }, times.getOrElse(1) { "" }, stops,
                durs.getOrElse(0) { "" }, if (href.startsWith("http")) href else src.url(q),
                fa = codes.getOrElse(0) { "" }, ta = codes.getOrElse(1) { "" },
                dep2 = if (twoLegs) times[2] else "", arr2 = if (twoLegs) times[3] else "", dur2 = if (twoLegs) durs.getOrElse(1) { "" } else "",
                stops2 = stops2, bag = bag, raw = lines.take(14).joinToString("\n")))
        }
        return out.sortedBy { it.price }.take(25)
    }

    data class GfFlight(val price: Double, val airline: String, val stops: Int, val dep: LocalDateTime?, val arr: LocalDateTime?, val depAp: String, val arrAp: String, val dur: String, val lay: String)

    private val GP = Regex("From ([0-9][0-9,]*) Turkish lira")
    private val GA = Regex("flights? with ([^.]+)\\.")
    private val GS = Regex("(\\d+) stops? flight")
    private val GL = Regex("Leaves (.+?) at (\\d{1,2}:\\d{2}[\\s\u202f]?[AP]M) on (?:\\w+, )?(\\w+ \\d{1,2})(?:, \\d{4})? and arrives at (.+?) at (\\d{1,2}:\\d{2}[\\s\u202f]?[AP]M) on (?:\\w+, )?(\\w+ \\d{1,2})")
    private val GD = Regex("Total duration ([^.]+)\\.")
    private val GLAY = Regex("layover at ([^.]+?) in ([^.]+?)\\.")

    fun gf(json: String, year: Int): List<GfFlight> {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val out = ArrayList<GfFlight>()
        for (i in 0 until arr.length()) {
            val a = arr.optString(i)
            val p = GP.find(a)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: continue
            val air = GA.find(a)?.groupValues?.get(1)?.trim() ?: "—"
            val stops = if (a.contains("Nonstop")) 0 else GS.find(a)?.groupValues?.get(1)?.toIntOrNull() ?: -1
            val l = GL.find(a)
            val dep = l?.let { dt(it.groupValues[3], it.groupValues[2], year) }
            var arrT = l?.let { dt(it.groupValues[6], it.groupValues[5], year) }
            if (dep != null && arrT != null && arrT.isBefore(dep)) arrT = arrT.plusYears(1)
            val lay = GLAY.findAll(a).map { it.groupValues[2].trim() }.joinToString(", ")
            out.add(GfFlight(p, air, stops, dep, arrT, l?.groupValues?.get(1) ?: "", l?.groupValues?.get(4) ?: "", GD.find(a)?.groupValues?.get(1) ?: "", lay))
        }
        return out.distinctBy { "${it.price}|${it.dep}|${it.airline}" }.sortedBy { it.price }
    }

    private val MD = DateTimeFormatter.ofPattern("MMMM d yyyy", Locale.US)
    private val HM = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private fun dt(md: String, hm: String, year: Int): LocalDateTime? = runCatching {
        val d = LocalDate.parse("$md $year", MD)
        val t = LocalTime.parse(hm.replace('\u202f', ' ').replace("  ", " ").uppercase(), HM)
        LocalDateTime.of(d, t)
    }.getOrNull()

    fun gfOffers(list: List<GfFlight>, q: Query): List<Offer> {
        val src = Sources.byId("gf")!!
        val hm = DateTimeFormatter.ofPattern("HH:mm")
        return list.filter { it.stops <= q.maxStops }.take(30).map {
            Offer("gf", "Google Flights", it.price, Store.fee("gf", it.price), it.airline,
                listOf(it.depAp, it.arrAp).filter { s -> s.isNotEmpty() }.joinToString(" → ") + if (it.lay.isNotEmpty()) " · via ${it.lay}" else "",
                it.dep?.format(hm) ?: "", it.arr?.format(hm) ?: "", it.stops, it.dur, src.url(q))
        }
    }
}

data class CalPrice(val date: String, val price: Double, val changes: Int, val gate: String)

data class TpFlight(val from: String, val to: String, val price: Double, val airline: String, val num: String, val dep: LocalDateTime, val arr: LocalDateTime, val transfers: Int, val link: String, val depS: Long, val arrS: Long)

object Api {
    /** Aviasales public calendar (cached real searches, no key). */
    suspend fun calendar(o: String, d: String, date: String): List<CalPrice> {
        val path = "/calendar_preload?origin=$o&destination=$d&depart_date=$date&one_way=true&currency=try"
        val body = Http.get("https://min-prices.aviasales.ru$path") ?: Http.get("https://min-prices.aviasales.com$path") ?: return emptyList()
        return runCatching {
            val j = JSONObject(body); val out = ArrayList<CalPrice>()
            for (k in listOf("best_prices", "current_depart_date_prices")) {
                val a = j.optJSONArray(k) ?: continue
                for (i in 0 until a.length()) {
                    val x = a.getJSONObject(i)
                    out.add(CalPrice(x.optString("depart_date"), x.optDouble("value"), x.optInt("number_of_changes"), x.optString("gate")))
                }
            }
            out.filter { it.price > 0 }.groupBy { it.date }.map { e -> e.value.minBy { it.price } }
        }.getOrDefault(emptyList())
    }

    /** Travelpayouts Data API (free token) — real flight times. */
    suspend fun tp(o: String, d: String, date: String, direct: Boolean = false): List<TpFlight> {
        val tok = Store.settings.tpToken; if (tok.isBlank()) return emptyList()
        val body = Http.get("https://api.travelpayouts.com/aviasales/v3/prices_for_dates?origin=$o&destination=$d&departure_at=$date&one_way=true&direct=$direct&sorting=price&currency=try&limit=40&token=$tok") ?: return emptyList()
        return runCatching {
            val a = JSONObject(body).optJSONArray("data") ?: return emptyList()
            (0 until a.length()).mapNotNull { i ->
                val x = a.getJSONObject(i)
                val odt = runCatching { java.time.OffsetDateTime.parse(x.getString("departure_at")) }.getOrNull() ?: return@mapNotNull null
                val dep = odt.toLocalDateTime()
                val mins = x.optLong("duration_to", x.optLong("duration", 0))
                val ds = odt.toEpochSecond()
                TpFlight(x.optString("origin_airport", o), x.optString("destination_airport", d), x.optDouble("price"), x.optString("airline"),
                    x.optString("flight_number"), dep, dep.plusMinutes(mins), x.optInt("transfers"), "https://www.aviasales.com" + x.optString("link"), ds, ds + mins * 60)
            }
        }.getOrDefault(emptyList())
    }

    /** SerpApi Google Flights (optional key). */
    suspend fun serp(q: Query): List<Offer> {
        val key = Store.settings.serpKey; if (key.isBlank()) return emptyList()
        val type = if (q.ret.isEmpty()) 2 else 1
        val u = "https://serpapi.com/search.json?engine=google_flights&departure_id=${q.from}&arrival_id=${q.to}&outbound_date=${q.date}" +
            (if (q.ret.isNotEmpty()) "&return_date=${q.ret}" else "") + "&type=$type&adults=${q.adults}&currency=TRY&hl=tr&api_key=$key"
        val body = Http.get(u, 25000) ?: return emptyList()
        return runCatching {
            val j = JSONObject(body); val out = ArrayList<Offer>()
            for (k in listOf("best_flights", "other_flights")) {
                val a = j.optJSONArray(k) ?: continue
                for (i in 0 until a.length()) {
                    val x = a.getJSONObject(i); val fl = x.optJSONArray("flights") ?: continue
                    if (fl.length() == 0) continue
                    val f0 = fl.getJSONObject(0); val fn = fl.getJSONObject(fl.length() - 1)
                    val p = x.optDouble("price"); if (p.isNaN() || p <= 0) continue
                    val stops = fl.length() - 1; if (stops > q.maxStops) continue
                    val airlines = (0 until fl.length()).map { fl.getJSONObject(it).optString("airline") }.distinct().joinToString(" + ")
                    val via = (0 until fl.length() - 1).joinToString(", ") { fl.getJSONObject(it).optJSONObject("arrival_airport")?.optString("id") ?: "" }
                    val dt = f0.optJSONObject("departure_airport")?.optString("time") ?: ""
                    val at = fn.optJSONObject("arrival_airport")?.optString("time") ?: ""
                    val m = x.optInt("total_duration")
                    out.add(Offer("serp", "Google (API)", p, 0.0, airlines, if (via.isNotEmpty()) "via $via" else "",
                        dt.takeLast(5), at.takeLast(5), stops, "${m / 60}sa ${m % 60}dk", Sources.byId("gf")!!.url(q)))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    suspend fun serpHotels(q: Query): List<Offer> {
        val key = Store.settings.serpKey; if (key.isBlank()) return emptyList()
        val u = "https://serpapi.com/search.json?engine=google_hotels&q=" + java.net.URLEncoder.encode((if (q.hostel) "hostel " else "hotel ") + q.toName, "UTF-8") +
            "&check_in_date=${q.date}&check_out_date=${q.ret}&adults=${q.adults}&currency=TRY&hl=tr&gl=tr&sort_by=3&api_key=$key"
        val body = Http.get(u, 25000) ?: return emptyList()
        return runCatching {
            val a = JSONObject(body).optJSONArray("properties") ?: return emptyList()
            (0 until a.length()).mapNotNull { i ->
                val x = a.getJSONObject(i)
                val p = x.optJSONObject("total_rate")?.optDouble("extracted_lowest") ?: x.optJSONObject("rate_per_night")?.optDouble("extracted_lowest") ?: return@mapNotNull null
                if (p.isNaN()) return@mapNotNull null
                Offer("serph", "Google Hotels (API)", p, 0.0, x.optString("name"), listOf(x.optString("type"), x.optDouble("overall_rating").takeIf { !it.isNaN() }?.let { "★$it" } ?: "").filter { it.isNotEmpty() }.joinToString(" · "),
                    url = x.optString("link").ifEmpty { Sources.byId("ghotel")!!.url(q) })
            }
        }.getOrDefault(emptyList())
    }
}
