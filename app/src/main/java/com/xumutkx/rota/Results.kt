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

    LaunchedEffect(q.key()) {
        if (st.started) return@LaunchedEffect
        st.started = true
        launch {
            Engine.search(ctx, q,
                onOffers = { list ->
                    list.forEach { o -> val k = okey(o); if (st.offers.none { okey(it) == k }) st.offers.add(o) }
                    list.minOfOrNull { it.price }?.let { Store.record(q.mode, q.from, q.to, q.date, it) }
                },
                onState = { id, s -> st.states[id] = s })
            st.done = true
            Store.save()
        }
        launch { val t = runCatching { Suggest.build(q) }.getOrDefault(emptyList()); st.tips.addAll(t) }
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
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "best") {
                AnimatedContent(best, label = "best", contentKey = { it?.total?.toInt() }) { b ->
                    Card2 {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("EN UCUZ", style = MaterialTheme.typography.labelMedium, letterSpacing = 1.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (b == null) (if (loading > 0) "Aranıyor…" else "Sonuç yok") else money(b.total),
                                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                            if (b != null) Text("${b.srcName} · ${b.title}", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (b != null && b.fee > 0) Text("bilet ${money(b.price)} + ücret ${money(b.fee)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (b != null && b.cached) Text("önbellek fiyatı — sitede doğrula", style = MaterialTheme.typography.bodySmall, color = BAD)
                        }
                    }
                }
            }
            item(key = "srcs") { SourceRow(st, srcF) { srcF = if (srcF == it) null else it } }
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
            if (shown.isEmpty() && st.done) item { Empty(Icons.Outlined.SearchOff, "Kaynaklardan sonuç okunamadı.\nÜstteki kaynak çiplerine dokunup siteyi aç.") }
            if (sort == 1 || sort == 3) {
                shown.groupBy { hourOf(it) }.forEach { (h, list) ->
                    item(key = "h$h") {
                        Text(if (h < 0) "Saat bilinmiyor" else String.format("%02d:00 – %02d:59", h, h), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, top = 6.dp).animateItem())
                    }
                    items(list, key = { okey(it) }) { o -> OfferCard(o, q, Modifier.animateItem()) }
                }
            } else items(shown, key = { okey(it) }) { o ->
                OfferCard(o, q, Modifier.animateItem())
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
    if (alarm) AlarmDialog(q, best?.price ?: 0.0) { alarm = false }
}

@Composable
fun SourceRow(st: ResultState, sel: String?, onSel: (String) -> Unit) {
    val ids = st.states.keys.toList().sorted()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ids, key = { it }) { id ->
            val s = st.states[id] ?: SrcState()
            val name = Sources.byId(id)?.name ?: when (id) { "avs-cal" -> "Aviasales önbellek"; "tp" -> "Travelpayouts"; "serp" -> "Google API"; "serph" -> "Google Hotels API"; else -> id }
            FilterChip(
                selected = sel == id,
                onClick = { if (s.state == 3) Sources.byId(id)?.let { src -> Nav.web(src.url(currentQuery(st) ?: return@let), src.name) } else onSel(id) },
                label = { Text(if (s.state == 2) "$name · ${money(s.min)}" else name, maxLines = 1) },
                leadingIcon = {
                    when (s.state) {
                        0, 1 -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        2 -> Icon(Icons.Filled.CheckCircle, null, Modifier.size(16.dp))
                        else -> Icon(Icons.Outlined.OpenInBrowser, null, Modifier.size(16.dp))
                    }
                },
                modifier = Modifier.animateItem()
            )
        }
    }
}

private fun currentQuery(st: ResultState): Query? = (Nav.stack.lastOrNull() as? Screen.Results)?.q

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
                                .clickable { Nav.web(l.url.ifEmpty { Sources.byId("gf")!!.url(q.copy(from = l.from, to = l.to, date = l.date, ret = "")) }, "${l.from} → ${l.to}") }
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
fun OfferCard(o: Offer, q: Query, modifier: Modifier) {
    Card2(modifier, onClick = { Nav.web(o.url, o.srcName) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(modeIcon(q.mode), null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(o.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (o.dep.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(o.dep, style = MaterialTheme.typography.titleMedium)
                        Icon(Icons.Filled.ArrowRightAlt, null, Modifier.padding(horizontal = 4.dp).size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(o.arr.ifEmpty { "?" }, style = MaterialTheme.typography.titleMedium)
                        if (o.dur.isNotEmpty()) Text("  ${o.dur}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                val meta = listOfNotNull(
                    when (o.stops) { 0 -> "Direkt"; -1 -> null; else -> "${o.stops} aktarma" },
                    o.sub.ifEmpty { null }
                ).joinToString(" · ")
                if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = if (o.stops == 0) GOOD else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(money(o.total), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (o.fee > 0) Text("+${money(o.fee)} ücret dahil", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(o.srcName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
