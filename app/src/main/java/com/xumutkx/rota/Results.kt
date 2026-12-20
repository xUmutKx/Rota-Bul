@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.xumutkx.rota

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class ResultState {
    val offers = mutableStateListOf<Offer>()
    val states = mutableStateMapOf<String, SrcState>()
    val combos = mutableStateListOf<Combo>()
    var smartMsg by mutableStateOf("")
    var smartRunning by mutableStateOf(false)
    var done by mutableStateOf(false)
    val tips = mutableStateListOf<Tip>()
    var started = false
    var extras = false
}

object AppScope { val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main) }

/** Starts (once) the multi-source search for [q] in an app-wide scope so it survives navigation. */
fun runSearch(ctx: android.content.Context, q: Query): ResultState {
    val st = ResultCache.map.getOrPut(q.key()) { ResultState() }
    if (st.started) return st
    st.started = true
    AppScope.scope.launch {
        Engine.search(ctx.applicationContext, q,
            onOffers = { list ->
                list.forEach { o -> val k = okey(o); if (st.offers.none { okey(it) == k }) st.offers.add(o) }
                list.minOfOrNull { it.price }?.let { Store.record(q.mode, q.from, q.to, q.date, it) }
            },
            onState = { id, s -> st.states[id] = s })
        st.done = true
        Store.save()
    }
    return st
}

fun okey(o: Offer) = "${o.src}|${o.price}|${o.dep}|${o.arr}|${o.title}|${o.sub}"

object ResultCache { val map = HashMap<String, ResultState>() }

@Composable
fun ResultsScreen(q: Query) {
    val ctx = LocalContext.current
    val st = remember(q.key()) { ResultCache.map.getOrPut(q.key()) { ResultState() } }
    val scope = rememberCoroutineScope()
    var sort by remember { mutableIntStateOf(0) } // 0 price 1 time asc 2 total-with-fee 3 time desc
    var hourF by remember { mutableIntStateOf(-1) }
    var airF by remember { mutableStateOf<String?>(null) }
    var stopF by remember { mutableIntStateOf(-1) }
    var srcF by remember { mutableStateOf<String?>(null) }
    var alarm by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf<Combo?>(null) }
    var detail by remember { mutableStateOf<Offer?>(null) }
    var mapView by remember { mutableStateOf(false) }
    val addOffers: (List<Offer>) -> Unit = { list ->
        list.forEach { o -> val k = okey(o); if (st.offers.none { okey(it) == k }) st.offers.add(o) }
        list.minOfOrNull { it.price }?.let { Store.record(q.mode, q.from, q.to, q.date, it) }
    }
    val retry: (String) -> Unit = { id ->
        val src = Sources.byId(id)
        if (src != null && src.parser >= 0 && st.states[id]?.state != 1) scope.launch {
            st.states[id] = SrcState(1)
            val r = runCatching { Engine.scrapeSource(ctx, src, q) }.getOrDefault(emptyList())
            addOffers(r)
            st.states[id] = SrcState(if (r.isEmpty()) 3 else 2, r.size, r.minOfOrNull { it.price } ?: 0.0)
        }
    }

    LaunchedEffect(q.key()) {
        runSearch(ctx, q)
        if (st.extras) return@LaunchedEffect
        st.extras = true
        launch { val t = runCatching { Suggest.build(ctx, q) }.getOrDefault(emptyList()); st.tips.addAll(t) }
        if (q.mode == Mode.FLIGHT && q.smart && q.maxStops > 0 && q.ret.isEmpty()) launch {
            st.smartRunning = true
            val c = runCatching { Smart.find(q) { st.smartMsg = it } }.getOrDefault(emptyList())
            st.combos.addAll(c); st.smartRunning = false
        }
    }

    val shown = st.offers
        .filter { stopF < 0 || it.stops == stopF || (stopF == 2 && it.stops >= 2) }
        .filter { srcF == null || it.src == srcF }
        .filter { hourF < 0 || hourOf(it) == hourF }
        .filter { airF == null || it.title == airF }
        .let { l -> when (sort) { 1 -> l.sortedBy { it.dep.ifEmpty { "99" } }; 3 -> l.sortedByDescending { it.dep.ifEmpty { "" } }; 2 -> l.sortedBy { it.total }; else -> l.sortedBy { it.price } } }
    val airlines = st.offers.map { it.title }.filter { it.isNotEmpty() && it != "—" }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(12)
    val best = st.offers.minByOrNull { it.total }
    val loading = st.states.values.count { it.state <= 1 }
    val total = st.states.size

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopTitle(if (q.mode == Mode.HOTEL) q.toName else "${q.fromName} → ${q.toName}") {
                    if (q.mode == Mode.HOTEL) IconButton(onClick = { mapView = !mapView }) { Icon(if (mapView) Icons.Filled.ViewList else Icons.Filled.Map, "Harita") }
                    val fav = Store.isFav(q)
                    IconButton(onClick = { Store.toggleFav(q) }) { Icon(if (fav) Icons.Filled.Star else Icons.Outlined.StarOutline, "Rotayı kaydet") }
                    IconButton(onClick = { alarm = true }) { Icon(Icons.Outlined.NotificationAdd, "Fiyat alarmı") }
                    IconButton(onClick = {
                        ResultCache.map.remove(q.key()); Nav.back(); Nav.go(Screen.Results(q))
                    }) { Icon(Icons.Filled.Refresh, "Yenile") }
                }
                Text(
                    buildString {
                        append(if (q.mode == Mode.HOTEL) "${longDate(q.date)} – ${longDate(q.ret)}" else longDate(q.date) + if (q.ret.isNotEmpty()) " ⇄ ${longDate(q.ret)}" else "")
                        append(" · ${q.adults} ${if (q.mode == Mode.HOTEL) "kişi" else "yolcu"}")
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
                AnimatedVisibility(loading > 0) {
                    LinearProgressIndicator(
                        progress = { if (total == 0) 0f else (total - loading).toFloat() / total },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).clip(CircleShape)
                    )
                }
            }
        }
    ) { pad ->
        if (mapView && q.mode == Mode.HOTEL) { HotelMap(st.offers.toList(), q, Modifier.padding(pad).fillMaxSize()) { detail = it }; return@Scaffold }
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "best") {
                AnimatedContent(best, label = "best", contentKey = { it?.total?.toInt() }) { b ->
                    Card2 {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("EN UCUZ", style = MaterialTheme.typography.labelMedium, letterSpacing = 1.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (b == null && loading > 0) SearchingAnim(q.mode, total - loading, total)
                            else Text(if (b == null) "Sonuç yok" else money(b.total), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                            if (b != null) Text("${b.srcName} · ${b.title}", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (b != null && b.fee > 0) Text("bilet ${money(b.price)} + ücret ${money(b.fee)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (b != null && b.cached) Text("önbellek fiyatı — sitede doğrula", style = MaterialTheme.typography.bodySmall, color = BAD)
                        }
                    }
                }
            }
            if (q.mode == Mode.HOTEL && st.offers.isNotEmpty()) item(key = "minimap") {
                Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(22.dp))) {
                    HotelMap(st.offers.toList(), q, Modifier.fillMaxSize(), compact = true) { detail = it }
                    SmallFloatingActionButton({ mapView = true }, Modifier.align(Alignment.BottomEnd).padding(10.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Icon(Icons.Filled.Fullscreen, "Tam ekran harita")
                    }
                }
            }
            item(key = "srcs") { SourceRow(st, srcF, retry) { srcF = if (srcF == it) null else it } }
            if (st.tips.isNotEmpty()) item(key = "tips") { TipsCard(st.tips) }
            if (q.mode != Mode.HOTEL && st.offers.any { it.dep.isNotEmpty() }) item(key = "hours") { HourStrip(st.offers, hourF) { hourF = if (hourF == it) -1 else it } }
            if (q.mode == Mode.FLIGHT && (st.smartRunning || st.combos.isNotEmpty())) item(key = "smart") {
                SmartCard(st, q, verifying) { c ->
                    verifying = c
                    scope.launch {
                        val v = Smart.verify(ctx, c, q)
                        val i = st.combos.indexOf(c)
                        if (i >= 0) { if (v != null) st.combos[i] = v else st.combos.removeAt(i) }
                        verifying = null
                    }
                }
            }
            item(key = "filters") {
                Column {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { FilterChip(sort == 0, { sort = 0 }, { Text("Fiyat") }, leadingIcon = { Icon(Icons.Filled.Sell, null, Modifier.size(16.dp)) }) }
                        item { FilterChip(sort == 2, { sort = 2 }, { Text("Ücretlerle") }, leadingIcon = { Icon(Icons.Filled.Calculate, null, Modifier.size(16.dp)) }) }
                        if (q.mode != Mode.HOTEL) item { FilterChip(sort == 1, { sort = 1 }, { Text("Erken → geç") }, leadingIcon = { Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp)) }) }
                        if (q.mode != Mode.HOTEL) item { FilterChip(sort == 3, { sort = 3 }, { Text("Geç → erken") }, leadingIcon = { Icon(Icons.Filled.History, null, Modifier.size(16.dp)) }) }
                        if (q.mode == Mode.FLIGHT) {
                            item { FilterChip(stopF == 0, { stopF = if (stopF == 0) -1 else 0 }, { Text("Direkt") }) }
                            item { FilterChip(stopF == 1, { stopF = if (stopF == 1) -1 else 1 }, { Text("1 aktarma") }) }
                            item { FilterChip(stopF == 2, { stopF = if (stopF == 2) -1 else 2 }, { Text("2+") }) }
                        }
                    }
                    if (airlines.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        items(airlines, key = { "a$it" }) { a ->
                            FilterChip(airF == a, { airF = if (airF == a) null else a }, { Text(a, maxLines = 1) },
                                leadingIcon = { Icon(modeIcon(q.mode), null, Modifier.size(14.dp)) })
                        }
                    }
                    Text("${shown.size} sonuç", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                }
            }
            if (shown.isEmpty() && !st.done) items(4, key = { "sk$it" }) { SkeletonCard() }
            if (shown.isEmpty() && st.done) item { Empty(Icons.Outlined.SearchOff, "Kaynaklardan sonuç okunamadı.\nKaynak çipine dokunup tekrar dene.") }
            if (sort == 1 || sort == 3) {
                shown.groupBy { hourOf(it) }.forEach { (h, list) ->
                    item(key = "h$h") {
                        Text(if (h < 0) "Saat bilinmiyor" else String.format("%02d:00 – %02d:59", h, h), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, top = 6.dp).animateItem())
                    }
                    items(list, key = { okey(it) }) { o -> OfferCard(o, q, Modifier.animateItem()) { detail = o } }
                }
            } else items(shown, key = { okey(it) }) { o ->
                OfferCard(o, q, Modifier.animateItem()) { detail = o }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
    if (alarm) AlarmDialog(q, best?.price ?: 0.0) { alarm = false }
    detail?.let { o -> OfferSheet(o, q, st.offers.toList(), onAlarm = { detail = null; alarm = true }) { detail = null } }
}

@Composable
fun SourceRow(st: ResultState, sel: String?, onRetry: (String) -> Unit, onSel: (String) -> Unit) {
    val ids = st.states.keys.toList().sorted()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ids, key = { it }) { id ->
            val s = st.states[id] ?: SrcState()
            val name = Sources.byId(id)?.name ?: when (id) { "avs-cal" -> "Aviasales önbellek"; "pgs-api" -> "Pegasus takvim"; "gf-http" -> "Google Flights direkt"; "tp" -> "Travelpayouts"; "serp" -> "Google API"; "serph" -> "Google Hotels API"; else -> id }
            FilterChip(
                selected = sel == id,
                onClick = { if (s.state == 3) onRetry(id) else onSel(id) },
                label = { Text(if (s.state == 2) "$name · ${money(s.min)}" else name, maxLines = 1) },
                leadingIcon = {
                    when (s.state) {
                        0, 1 -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        2 -> Icon(Icons.Filled.CheckCircle, null, Modifier.size(16.dp))
                        else -> Icon(Icons.Filled.Replay, null, Modifier.size(16.dp))
                    }
                },
                modifier = Modifier.animateItem()
            )
        }
    }
}


@Composable
fun SmartCard(st: ResultState, q: Query, verifying: Combo?, onVerify: (Combo) -> Unit) {
    var open by remember { mutableStateOf(true) }
    val rot by animateFloatAsState(if (open) 180f else 0f, label = "o")
    Card2(Modifier.animateContentSize()) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AltRoute, null)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Akıllı ayrı bilet", fontWeight = FontWeight.SemiBold)
                Text(if (st.smartRunning) st.smartMsg.ifEmpty { "Aktarma noktaları taranıyor…" } else "${st.combos.size} kombinasyon · kendi aktarman",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (st.smartRunning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Icon(Icons.Filled.ExpandMore, null, Modifier.rotate(rot))
        }
        AnimatedVisibility(open) {
            Column {
                st.combos.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    else Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("via ${c.via}", fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (c.save > 0) Text("Direkte göre ${money(c.save)} ucuz", style = MaterialTheme.typography.bodySmall, color = GOOD)
                            else if (c.direct != null) Text("Direkt ${money(c.direct)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(money(c.total), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    c.legs.forEach { l ->
                        Row(
                            Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { Nav.go(Screen.Results(q.copy(from = l.from, to = l.to, fromName = Places.get(l.from)?.city ?: l.from, toName = Places.get(l.to)?.city ?: l.to, date = l.date, ret = "", maxStops = 0, smart = false))) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Flight, null, Modifier.size(16.dp).rotate(90f))
                            Spacer(Modifier.width(8.dp))
                            Text("${l.from} → ${l.to}", fontWeight = FontWeight.Medium)
                            Spacer(Modifier.width(8.dp))
                            Text(listOf(short(l.date), if (l.dep.isNotEmpty()) "${l.dep}–${l.arr}" else "", l.airline).filter { it.isNotEmpty() }.joinToString(" · "),
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(money(l.price), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        if (c.verified) {
                            Icon(Icons.Filled.Verified, null, Modifier.size(16.dp), tint = GOOD); Spacer(Modifier.width(4.dp))
                            Text("Saatler uygun · min ${Store.settings.mct / 60} sa aktarma", style = MaterialTheme.typography.bodySmall, color = GOOD)
                        } else if (verifying == c) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp))
                            Text("Canlı saatler kontrol ediliyor…", style = MaterialTheme.typography.bodySmall)
                        } else {
                            TextButton(onClick = { onVerify(c) }, enabled = verifying == null) {
                                Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Canlı fiyat + saat doğrula")
                            }
                        }
                    }
                }
                if (!st.smartRunning && st.combos.isEmpty()) Text("Uygun ayrı bilet kombinasyonu bulunamadı.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Text("Ayrı biletlerde rötar/bagaj senin sorumluluğunda. Bagajı tekrar check-in yap, vize/transit kurallarını kontrol et.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

@Composable
fun LegLine(dep: String, arr: String, fa: String, ta: String, dur: String, stops: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(dep, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (fa.isNotEmpty()) Text(" $fa", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (arr.isNotEmpty()) {
            Icon(Icons.Filled.ArrowRightAlt, null, Modifier.padding(horizontal = 4.dp).size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(arr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (ta.isNotEmpty()) Text(" $ta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else Text("  kalkış", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(listOfNotNull(dur.ifEmpty { null }, when (stops) { 0 -> "direkt"; -1 -> null; else -> "$stops aktarma" }).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = if (stops == 0) GOOD else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun OfferCard(o: Offer, q: Query, modifier: Modifier, onClick: () -> Unit) {
    Card2(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (o.img.isNotEmpty()) NetImage(o.img, Modifier.size(64.dp).clip(RoundedCornerShape(14.dp))) { Icon(modeIcon(q.mode), null) }
            else Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Text(o.title.take(1).uppercase(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(o.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (o.sub.isNotEmpty()) Text(o.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(money(o.total), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(o.srcName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (o.dep.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LegLine(o.dep, o.arr, o.fa, o.ta, o.dur, o.stops)
            if (o.dep2.isNotEmpty()) LegLine(o.dep2, o.arr2, o.ta, o.fa, o.dur2, o.stops2)
        }
        val chips = listOfNotNull(o.bag.ifEmpty { null }, if (o.fee > 0) "+${money(o.fee)} ücret dahil" else null, if (o.cached) "önbellek" else null)
        if (chips.isNotEmpty()) Text(chips.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

fun sameTrip(a: Offer, b: Offer): Boolean =
    a.dep.isNotEmpty() && a.dep == b.dep && a.arr == b.arr && a.dep2 == b.dep2 &&
        (a.title.equals(b.title, true) || a.title.contains(b.title, true) || b.title.contains(a.title, true))

@Composable
fun OfferSheet(o: Offer, q: Query, all: List<Offer>, onAlarm: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val same = all.filter { it.src != o.src && sameTrip(o, it) }.distinctBy { it.src }.sortedBy { it.total }
    val cheapest = (same + o).minByOrNull { it.total } ?: o
    val st = Store.settings
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.background) {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (o.img.isNotEmpty()) NetImage(o.img, Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(22.dp))) { Icon(modeIcon(q.mode), null) }
                    else Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                        Icon(modeIcon(q.mode), null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(o.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    if (o.sub.isNotEmpty()) Text(o.sub, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Text(money(o.total), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    Text("${o.srcName} · ${q.adults} ${if (q.mode == Mode.HOTEL) "kişi" else "yolcu"}" + if (q.mode == Mode.HOTEL) " · ${q.ret.let { r -> java.time.temporal.ChronoUnit.DAYS.between(parseDate(q.date), parseDate(r)) }} gece" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (o.dep.isNotEmpty()) item {
                SectionLabel("Yolculuk")
                Card2 {
                    Text("${if (q.ret.isNotEmpty()) "Gidiş" else "Sefer"} · ${longDate(q.date)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LegLine(o.dep, o.arr, o.fa.ifEmpty { if (q.mode == Mode.FLIGHT) q.from else "" }, o.ta.ifEmpty { if (q.mode == Mode.FLIGHT) q.to else "" }, o.dur, o.stops)
                    if (o.dep2.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Dönüş · ${longDate(q.ret)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LegLine(o.dep2, o.arr2, o.ta.ifEmpty { q.to }, o.fa.ifEmpty { q.from }, o.dur2, o.stops2)
                    }
                }
            }
            item {
                SectionLabel("Fiyat")
                Card2 {
                    PriceRow("Bilet", o.price)
                    if (o.fee > 0) PriceRow("Hizmet bedeli / komisyon", o.fee)
                    if (q.adults > 1) PriceRow("Kişi başı", o.total / q.adults)
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    PriceRow("Toplam", o.total, true)
                    if (q.mode == Mode.FLIGHT) {
                        val bagWarn = st.bag > 0 && o.bag == "Kabin"
                        Text(
                            if (bagWarn) "Tercihin ${BAGS[st.bag]} bagaj — bu fiyat sadece kabin, bagaj ek ücretli."
                            else "Bagaj: ${o.bag.ifEmpty { "sitede belirtilecek" }} · Tercihin: ${BAGS[st.bag]}",
                            style = MaterialTheme.typography.bodySmall, color = if (bagWarn) BAD else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (o.cached) Text("Bu önbellek fiyatı; satın alırken güncel fiyat değişebilir.", style = MaterialTheme.typography.bodySmall, color = BAD)
                }
            }
            if (same.isNotEmpty()) item {
                SectionLabel("Aynı yolculuk diğer sitelerde")
                Card2 {
                    (listOf(o) + same).sortedBy { it.total }.forEach { x ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (x == cheapest) Icons.Filled.Verified else Icons.Outlined.Storefront, null, Modifier.size(18.dp), tint = if (x == cheapest) GOOD else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(10.dp))
                            Text(x.srcName, Modifier.weight(1f), fontWeight = if (x == o) FontWeight.SemiBold else FontWeight.Normal)
                            Text(money(x.total), fontWeight = FontWeight.SemiBold, color = if (x == cheapest) GOOD else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    if (cheapest != o) Text("${cheapest.srcName} ${money(o.total - cheapest.total)} daha ucuz", color = GOOD, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (q.mode != Mode.HOTEL) item {
                SectionLabel("Tercihlerin")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (q.mode == Mode.FLIGHT) {
                        AssistChip({ Nav.go(Screen.SettingsS) }, { Text(SEATS[st.seat]) }, leadingIcon = { Icon(Icons.Filled.EventSeat, null, Modifier.size(16.dp)) })
                        AssistChip({ Nav.go(Screen.SettingsS) }, { Text(MEALS[st.meal]) }, leadingIcon = { Icon(Icons.Filled.Restaurant, null, Modifier.size(16.dp)) })
                        AssistChip({ Nav.go(Screen.SettingsS) }, { Text(BAGS[st.bag]) }, leadingIcon = { Icon(Icons.Filled.Luggage, null, Modifier.size(16.dp)) })
                    } else {
                        AssistChip({ Nav.go(Screen.SettingsS) }, { Text(BUS_SEATS[st.busSeat]) }, leadingIcon = { Icon(Icons.Filled.AirlineSeatReclineNormal, null, Modifier.size(16.dp)) })
                        AssistChip({}, { Text(if (q.gender == "K") "Kadın yolcu" else "Erkek yolcu") }, leadingIcon = { Icon(if (q.gender == "K") Icons.Filled.Female else Icons.Filled.Male, null, Modifier.size(16.dp)) })
                    }
                    Store.defaultPax()?.let { p -> AssistChip({ Nav.go(Screen.Passengers) }, { Text("${p.first} ${p.last}") }, leadingIcon = { Icon(Icons.Filled.Person, null, Modifier.size(16.dp)) }) }
                }
            }
            item {
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAlarm, Modifier.weight(1f)) { Icon(Icons.Outlined.NotificationAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Alarm") }
                    OutlinedButton(onClick = {
                        Store.tickets.add(Ticket(kind = q.mode, company = o.title, date = q.date, time = o.dep,
                            from = if (q.mode == Mode.HOTEL) "" else o.fa.ifEmpty { q.fromName }, to = if (q.mode == Mode.HOTEL) q.toName else o.ta.ifEmpty { q.toName },
                            note = "${o.srcName} ${money(o.total)} — taslak"))
                        Store.save(); android.widget.Toast.makeText(ctx, "Biletlerime taslak eklendi", android.widget.Toast.LENGTH_SHORT).show()
                    }, Modifier.weight(1f)) { Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Kaydet") }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { onDismiss(); Nav.web(cheapest.url, "Satın al · ${cheapest.srcName}") }, Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) {
                    Icon(Icons.Filled.ShoppingCart, null); Spacer(Modifier.width(8.dp))
                    Text("Satın al · ${cheapest.srcName} ${money(cheapest.total)}", fontWeight = FontWeight.SemiBold)
                }
                Text("Ödeme adımı sitenin kendisinde; yolcu bilgilerin ve kodların tek dokunuşla doldurulur.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}

@Composable
fun PriceRow(label: String, v: Double, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, Modifier.weight(1f), color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
        Text(money(v), fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun AlarmDialog(q: Query, current: Double, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var target by remember { mutableStateOf(if (current > 0) (current * 0.9).toInt().toString() else "") }
    var rise by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.NotificationsActive, null) },
        title = { Text("Fiyat alarmı") },
        text = {
            Column {
                Text(q.label(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (current > 0) Text("Şu an en ucuz: ${money(current)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Field(target, "Hedef fiyat (₺)", Icons.Filled.Sell, kb = androidx.compose.ui.text.input.KeyboardType.Number) { target = it.filter { c -> c.isDigit() } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(rise, { rise = it }); Text("Yükselirse de bildir")
                }
                Text("Her ${Store.settings.alarmHours} saatte kontrol edilir. Düşüşte ve hedefte bildirim gelir.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = {
                Store.alarms.add(Alarm(q = q, target = target.toDoubleOrNull() ?: 0.0, last = current, rise = rise, hist = if (current > 0) listOf(current) else emptyList()))
                Store.save(); AlarmJob.schedule(ctx)
                val act = ctx as? android.app.Activity
                if (android.os.Build.VERSION.SDK_INT >= 33 && act != null) act.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
                onDismiss()
            }) { Text("Kur") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

fun hourOf(o: Offer): Int = o.dep.substringBefore(':').toIntOrNull() ?: -1

@Composable
fun TipsCard(tips: List<Tip>) {
    Card2(Modifier.animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AutoAwesome, null); Spacer(Modifier.width(10.dp))
            Text("Akıllı öneriler", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        tips.forEach { t ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).let { m -> if (t.q != null) m.clickable { Nav.go(Screen.Results(t.q)) } else m }.padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(when (t.kind) { 0 -> Icons.Outlined.EventAvailable; 1 -> Icons.Outlined.LocalAirport; 2 -> Icons.Outlined.NearMe; else -> Icons.Outlined.Lightbulb }, null,
                    Modifier.size(18.dp), tint = if (t.q != null) GOOD else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(t.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (t.price > 0) Text(money(t.price), fontWeight = FontWeight.SemiBold, color = GOOD)
                if (t.q != null) Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun HourStrip(offers: List<Offer>, sel: Int, onSel: (Int) -> Unit) {
    val byH = offers.filter { hourOf(it) >= 0 }.groupBy { hourOf(it) }.mapValues { e -> e.value.minOf { it.total } }
    if (byH.isEmpty()) return
    val mn = byH.values.min(); val mx = byH.values.max(); val r = (mx - mn).takeIf { it > 0 } ?: 1.0
    Column {
        Text("Saat saat en ucuz", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items((0..23).filter { byH.containsKey(it) }, key = { "hr$it" }) { h ->
                val p = byH[h]!!
                val frac = (0.25 + 0.75 * (1 - (p - mn) / r)).toFloat()
                val col = when { p <= mn + r * 0.33 -> GOOD; p >= mn + r * 0.66 -> BAD; else -> MaterialTheme.colorScheme.onSurfaceVariant }
                val hgt by animateFloatAsState(frac, label = "bar")
                Column(
                    Modifier.width(52.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (sel == h) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onSel(h) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(compact(p), fontSize = 10.sp, color = col, maxLines = 1)
                    Box(Modifier.height(48.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.width(10.dp).fillMaxHeight(hgt).clip(RoundedCornerShape(5.dp)).background(col))
                    }
                    Text(String.format("%02d", h), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun SearchingAnim(mode: Mode, done: Int, total: Int) {
    val target = if (total == 0) 0.05f else (0.06f + 0.88f * done / total)
    val prog by animateFloatAsState(target, tween(1200, easing = FastOutSlowInEasing), label = "p")
    val t = rememberInfiniteTransition(label = "s")
    val bob by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val glow by t.animateFloat(0.25f, 0.6f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g")
    val c = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp)) {
            val w = maxWidth
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val y = size.height / 2; val x0 = 10f; val x1 = size.width - 10f; val xp = x0 + (x1 - x0) * prog
                drawLine(c.copy(alpha = 0.12f), androidx.compose.ui.geometry.Offset(x0, y), androidx.compose.ui.geometry.Offset(x1, y), strokeWidth = 3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(c.copy(alpha = 0.55f), androidx.compose.ui.geometry.Offset(x0, y), androidx.compose.ui.geometry.Offset(xp, y), strokeWidth = 3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(c, 6f, androidx.compose.ui.geometry.Offset(x0, y))
                drawCircle(c.copy(alpha = glow), 10f, androidx.compose.ui.geometry.Offset(x1, y))
                drawCircle(c.copy(alpha = 0.35f), 5f, androidx.compose.ui.geometry.Offset(x1, y))
            }
            Icon(modeIcon(mode), null, Modifier.offset(x = (w - 28.dp) * prog, y = 14.dp + (3 * bob).dp).size(28.dp).rotate(if (mode == Mode.FLIGHT) 90f else 0f))
        }
        Text("Aranıyor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        AnimatedContent(done, transitionSpec = { (fadeIn(tween(300)) + slideInVertically { it / 2 }) togetherWith fadeOut(tween(200)) }, label = "n") { d ->
            Text("$d / $total kaynak tamamlandı", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SkeletonCard() {
    val t = rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.04f, 0.10f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
    val c = MaterialTheme.colorScheme.onSurface.copy(alpha = a)
    Card2 {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(c))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth(0.6f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(c))
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(0.4f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c))
            }
            Box(Modifier.width(70.dp).height(22.dp).clip(RoundedCornerShape(8.dp)).background(c))
        }
    }
}
