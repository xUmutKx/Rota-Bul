@file:OptIn(ExperimentalMaterial3Api::class)

package com.xumutkx.rota

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

/** Small dependency-free slippy map (CARTO dark tiles, © OpenStreetMap). */
object Tiles {
    private val mem = LruCache<String, ImageBitmap>(120)
    val loaded = mutableStateMapOf<String, Boolean>()
    private val sem = Semaphore(6)
    private val busy = HashSet<String>()
    private val failed = HashMap<String, Long>()
    @Volatile private var hostIdx = 0
    private val hosts = listOf(
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        "https://tile.openstreetmap.de/{z}/{x}/{y}.png",
        "https://a.tile.openstreetmap.fr/osmfr/{z}/{x}/{y}.png",
        "https://tile.opentopomap.org/{z}/{x}/{y}.png"
    )
    fun get(k: String): ImageBitmap? = mem.get(k)

    suspend fun load(z: Int, x: Int, y: Int) {
        val k = "$z/$x/$y"
        if (mem.get(k) != null) return
        val f = failed[k]; if (f != null && System.currentTimeMillis() - f < 15000) return
        if (!synchronized(busy) { busy.add(k) }) return
        try {
            sem.withPermit {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching {
                        var out: ImageBitmap? = null
                        for (h in hosts.indices) {
                            val i = (hostIdx + h) % hosts.size
                            val b = runCatching {
                                val c = URL(hosts[i].replace("{z}", "$z").replace("{x}", "$x").replace("{y}", "$y")).openConnection() as HttpURLConnection
                                c.setRequestProperty("User-Agent", "RotaBul/1.0 (Android app; github.com/xUmutKx/Rota-Bul)")
                                c.setRequestProperty("Referer", "https://github.com/xUmutKx/Rota-Bul")
                                c.connectTimeout = 8000; c.readTimeout = 10000
                                if (c.responseCode != 200) null else c.inputStream.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
                            }.getOrNull()
                            if (b != null) { hostIdx = i; out = b; break }
                        }
                        out
                    }.getOrNull()
                }
                if (bmp != null) { mem.put(k, bmp); loaded[k] = true } else failed[k] = System.currentTimeMillis()
            }
        } finally { synchronized(busy) { busy.remove(k) } }
    }
}

private const val TS = 256.0

/** OSM tiles → AMOLED: invert + desaturate + darken. */
private val DARK = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
    -0.33f, -0.62f, -0.12f, 0f, 255f,
    -0.33f, -0.62f, -0.12f, 0f, 258f,
    -0.33f, -0.62f, -0.12f, 0f, 268f,
    0f, 0f, 0f, 1f, 0f)))
fun lonToX(lon: Double, z: Double) = (lon + 180.0) / 360.0 * TS * 2.0.pow(z)
fun latToY(lat: Double, z: Double): Double { val r = Math.toRadians(lat); return (1 - ln(tan(r) + 1 / Math.cos(r)) / PI) / 2 * TS * 2.0.pow(z) }
fun xToLon(x: Double, z: Double) = x / (TS * 2.0.pow(z)) * 360.0 - 180.0
fun yToLat(y: Double, z: Double): Double { val n = PI - 2 * PI * y / (TS * 2.0.pow(z)); return Math.toDegrees(atan(0.5 * (exp(n) - exp(-n)))) }

class MapState(lat: Double, lon: Double, zoom: Double) {
    var lat by mutableDoubleStateOf(lat)
    var lon by mutableDoubleStateOf(lon)
    var zoom by mutableDoubleStateOf(zoom)
    var size by mutableStateOf(IntSize.Zero)
    fun toScreen(la: Double, lo: Double): Offset {
        val cx = lonToX(lon, zoom); val cy = latToY(lat, zoom)
        return Offset((lonToX(lo, zoom) - cx + size.width / 2).toFloat(), (latToY(la, zoom) - cy + size.height / 2).toFloat())
    }
    fun toGeo(p: Offset): Pair<Double, Double> {
        val x = lonToX(lon, zoom) + p.x - size.width / 2; val y = latToY(lat, zoom) + p.y - size.height / 2
        return yToLat(y, zoom) to xToLon(x, zoom)
    }
    fun fit(points: List<Pair<Double, Double>>) {
        if (points.isEmpty() || size.width == 0) return
        val la = points.map { it.first }; val lo = points.map { it.second }
        lat = (la.min() + la.max()) / 2; lon = (lo.min() + lo.max()) / 2
        var z = 15.0
        while (z > 3) {
            val w = lonToX(lo.max(), z) - lonToX(lo.min(), z); val h = latToY(la.min(), z) - latToY(la.max(), z)
            if (w < size.width * 0.8 && h < size.height * 0.7) break
            z -= 0.5
        }
        zoom = z
    }
}

data class Pin(val lat: Double, val lon: Double, val label: String, val id: String, val hot: Boolean = false)

@Composable
fun MapView(st: MapState, pins: List<Pin>, modifier: Modifier = Modifier, onTap: ((Double, Double) -> Unit)? = null, onPin: ((Pin) -> Unit)? = null, showZoom: Boolean = true) {
    val scope = rememberCoroutineScope()
    val lvl = floor(st.zoom).toInt().coerceIn(2, 19)
    val scale = 2.0.pow(st.zoom - lvl)
    Box(modifier.clip(RoundedCornerShape(0.dp)).background(Color.Black).onSizeChanged { st.size = it }
        .then(if (!showZoom) Modifier else Modifier.pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zoomCh, _ ->
                val before = st.toGeo(centroid)
                st.zoom = (st.zoom + ln(zoomCh.toDouble()) / ln(2.0)).coerceIn(3.0, 18.5)
                val cx = lonToX(st.lon, st.zoom) - pan.x; val cy = latToY(st.lat, st.zoom) - pan.y
                st.lon = xToLon(cx, st.zoom); st.lat = yToLat(cy, st.zoom)
                if (zoomCh != 1f) {
                    val after = st.toGeo(centroid)
                    st.lat += before.first - after.first; st.lon += before.second - after.second
                }
            }
        })
        .pointerInput(onTap) { detectTapGestures { p -> onTap?.let { val (a, b) = st.toGeo(p); it(a, b) } } }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (Tiles.loaded.size < 0 || st.size.width == 0) return@Canvas
            val cx = lonToX(st.lon, lvl.toDouble()); val cy = latToY(st.lat, lvl.toDouble())
            val tpx = TS * scale
            val x0 = cx - size.width / 2 / scale; val y0 = cy - size.height / 2 / scale
            val n = 1 shl lvl
            val tx0 = floor(x0 / TS).toInt(); val ty0 = floor(y0 / TS).toInt()
            val tx1 = floor((x0 + size.width / scale) / TS).toInt(); val ty1 = floor((y0 + size.height / scale) / TS).toInt()
            for (tx in tx0..tx1) for (ty in ty0..ty1) {
                if (ty < 0 || ty >= n) continue
                val wx = ((tx % n) + n) % n
                val bmp = Tiles.get("$lvl/$wx/$ty")
                val left = ((tx * TS - x0) * scale).toFloat(); val top = ((ty * TS - y0) * scale).toFloat()
                if (bmp != null) {
                    drawImage(bmp, srcOffset = IntOffset.Zero, srcSize = IntSize(bmp.width, bmp.height),
                        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()), dstSize = IntSize(tpx.roundToInt() + 1, tpx.roundToInt() + 1), colorFilter = DARK)
                } else scope.launch { Tiles.load(lvl, wx, ty) }
            }
        }
        pins.forEach { p ->
            val o = st.toScreen(p.lat, p.lon)
            if (o.x < -100 || o.y < -60 || o.x > st.size.width + 100 || o.y > st.size.height + 60) return@forEach
            Box(Modifier.offset { IntOffset(o.x.roundToInt(), o.y.roundToInt()) }) {
                Text(p.label, color = if (p.hot) Color.Black else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.offset((-24).dp, (-30).dp).clip(RoundedCornerShape(12.dp))
                        .background(if (p.hot) GOOD else Color(0xFF1E1E1E)).border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(12.dp))
                        .clickable(enabled = onPin != null) { onPin?.invoke(p) }.padding(horizontal = 8.dp, vertical = 4.dp))
                Box(Modifier.offset((-4).dp, (-4).dp).size(8.dp).clip(CircleShape).background(if (p.hot) GOOD else Color.White))
            }
        }
        Text("© OpenStreetMap", color = Color(0x88FFFFFF), fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp))
        if (showZoom) Column(Modifier.align(Alignment.CenterEnd).padding(10.dp)) {
            SmallFloatingActionButton({ st.zoom = (st.zoom + 1).coerceAtMost(18.5) }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) { Icon(Icons.Filled.Add, null) }
            Spacer(Modifier.height(8.dp))
            SmallFloatingActionButton({ st.zoom = (st.zoom - 1).coerceAtLeast(3.0) }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) { Icon(Icons.Filled.Remove, null) }
        }
    }
}

/** Haritadan konum seçme. */
@Composable
fun MapPickDialog(mode: Mode, onDismiss: () -> Unit, onPick: (code: String, name: String) -> Unit) {
    val st = remember { MapState(39.0, 35.0, 5.0) }
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var me by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(Unit) { me = Loc.current(ctx); me?.let { st.lat = it.first; st.lon = it.second; st.zoom = 11.0 } }
    var pin by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var hit by remember { mutableStateOf<GeoHit?>(null) }
    var loading by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(containerColor = Color.Black, topBar = { TopAppBarSimple("Haritadan seç", onDismiss) }) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                MapView(st, listOfNotNull(me?.let { Pin(it.first, it.second, "Sen", "__me") }, pin?.let { Pin(it.first, it.second, hit?.name ?: "…", "sel", true) }), Modifier.fillMaxSize(), onTap = { a, b ->
                    pin = a to b; hit = null; loading = true
                    scope.launch { hit = Geo.reverse(a, b, if (mode == Mode.HOTEL) 14 else 10); loading = false }
                })
                Card2(Modifier.align(Alignment.BottomCenter).padding(16.dp)) {
                    if (pin == null) Text("Haritada bir yere dokun", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else {
                        val p = pin!!
                        val near: Place? = when (mode) {
                            Mode.FLIGHT -> Places.all.minByOrNull { Places.km(it, Place("", "", "", "", p.first, p.second)) }
                            Mode.BUS -> Places.busData.minByOrNull { Places.km(it, Place("", "", "", "", p.first, p.second)) }
                            Mode.HOTEL -> null
                        }
                        Text(if (loading) "Yer adı alınıyor…" else hit?.name ?: "Bilinmeyen yer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        hit?.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (near != null) Text(if (mode == Mode.FLIGHT) "En yakın havalimanı: ${near.city} ${near.code}" else "En yakın terminal şehri: ${near.city}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = {
                            when (mode) {
                                Mode.FLIGHT -> near?.let { onPick(it.code, it.city) }
                                Mode.BUS -> near?.let { n -> onPick(n.code, n.city) }
                                Mode.HOTEL -> { val n = hit?.name ?: "${"%.4f".format(p.first)},${"%.4f".format(p.second)}"; onPick(Places.slug(n), listOf(n, hit?.detail?.substringBefore(',') ?: "").filter { it.isNotEmpty() }.distinct().joinToString(", ")) }
                            }
                        }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Check, null); Spacer(Modifier.width(8.dp)); Text("Bunu seç") }
                    }
                }
            }
        }
    }
}

@Composable
fun TopAppBarSimple(title: String, onClose: () -> Unit) {
    CenterAlignedTopAppBar(title = { Text(title) }, navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, null) } },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Black))
}

/** Otel sonuçları harita görünümü: fiyat etiketli pinler. */
@Composable
fun HotelMap(offers: List<Offer>, q: Query, modifier: Modifier, compact: Boolean = false, onOpen: (Offer) -> Unit) {
    val st = remember { MapState(41.0, 29.0, 11.0) }
    val located = remember(q.key()) { mutableStateMapOf<String, Pair<Double, Double>>() }
    var center by remember { mutableStateOf<GeoHit?>(null) }
    val list = offers.sortedBy { it.total }.distinctBy { it.title }.take(20)
    LaunchedEffect(q.key()) {
        center = Geo.photon(q.toName, null, null) ?: Geo.search(q.toName, false).firstOrNull()
        center?.let { st.lat = it.lat; st.lon = it.lon; st.zoom = 12.0 }
    }
    LaunchedEffect(q.key(), list.size) {
        var w = 0; while (center == null && w < 8) { kotlinx.coroutines.delay(700); w++ }
        for (o in list) {
            if (located.containsKey(o.title)) continue
            if (o.lat != 0.0) { located[o.title] = o.lat to o.lon; continue }
            val c = center
            val g = Geo.locate(o.title, q.toName, c?.lat, c?.lon)
            if (g != null) located[o.title] = g.lat to g.lon
        }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var me by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(Unit) { me = Loc.current(ctx) }
    val cheapest = list.firstOrNull()?.total
    val pins = listOfNotNull(me?.let { Pin(it.first, it.second, "Sen", "__me") }) + list.mapNotNull { o -> located[o.title]?.let { Pin(it.first, it.second, (if (o.title.length > 18) o.title.take(16) + "…" else o.title) + " · " + money(o.total), o.title, o.total == cheapest) } }
    Box(modifier) {
        MapView(st, pins, Modifier.fillMaxSize(), onPin = { p -> list.firstOrNull { it.title == p.id }?.let(onOpen) }, showZoom = !compact)
        if (pins.none { it.id != "__me" }) Text(if (list.isEmpty()) "Otel bekleniyor…" else "Otellerin konumu bulunuyor…", color = Color.White,
            modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color(0xCC000000)).padding(12.dp))
        Text("${pins.size}/${list.size} otel haritada", style = MaterialTheme.typography.labelSmall, color = Color.White,
            modifier = Modifier.align(Alignment.TopCenter).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xCC000000)).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

object Loc {
    @android.annotation.SuppressLint("MissingPermission")
    suspend fun current(ctx: android.content.Context): Pair<Double, Double>? {
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return null
        val lm = ctx.getSystemService(android.location.LocationManager::class.java) ?: return null
        val last = lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000) return last.latitude to last.longitude
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val prov = listOf(android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER).firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            if (prov != null) {
                val fresh = kotlinx.coroutines.withTimeoutOrNull(12000) {
                    kotlinx.coroutines.suspendCancellableCoroutine<android.location.Location?> { c ->
                        lm.getCurrentLocation(prov, null, ctx.mainExecutor) { l -> if (c.isActive) c.resumeWith(Result.success(l)) }
                    }
                }
                if (fresh != null) return fresh.latitude to fresh.longitude
            }
        }
        return last?.let { it.latitude to it.longitude }
    }
}


/** Basit görsel yükleyici (bellek önbellekli, küçültülmüş). */
object Img {
    private val mem = LruCache<String, ImageBitmap>(60)
    private val sem = Semaphore(4)
    fun cached(u: String): ImageBitmap? = mem.get(u)
    suspend fun load(u: String, maxPx: Int = 640): ImageBitmap? {
        mem.get(u)?.let { return it }
        return sem.withPermit {
            withContext(Dispatchers.IO) {
                runCatching {
                    val c = URL(u).openConnection() as HttpURLConnection
                    c.setRequestProperty("User-Agent", WebEngine.UA); c.connectTimeout = 10000; c.readTimeout = 15000
                    val bytes = c.inputStream.use { it.readBytes() }
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                    var ss = 1; while (o.outWidth / ss > maxPx * 2) ss *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = ss })?.asImageBitmap()
                }.getOrNull()
            }?.also { mem.put(u, it) }
        }
    }
}

@Composable
fun NetImage(url: String, modifier: Modifier, placeholder: @Composable () -> Unit = {}) {
    var bmp by remember(url) { mutableStateOf(Img.cached(url)) }
    LaunchedEffect(url) { if (bmp == null && url.startsWith("http")) bmp = Img.load(url) }
    androidx.compose.animation.Crossfade(bmp, modifier, label = "img") { b ->
        if (b != null) androidx.compose.foundation.Image(b, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) { placeholder() }
    }
}
