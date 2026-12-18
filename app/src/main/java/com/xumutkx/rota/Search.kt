@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.xumutkx.rota

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

class Form(val mode: Mode) {
    var from by mutableStateOf(""); var fromName by mutableStateOf("")
    var to by mutableStateOf(""); var toName by mutableStateOf("")
    var date by mutableStateOf(LocalDate.now().plusDays(7).toString())
    var ret by mutableStateOf(LocalDate.now().plusDays(9).toString())
    var round by mutableStateOf(mode == Mode.HOTEL)
    var adults by mutableIntStateOf(1)
    var stops by mutableIntStateOf(2)
    var smart by mutableStateOf(true)
    var hostel by mutableStateOf(false)
    var female by mutableStateOf(false)
    var gender by mutableStateOf("E")

    fun query() = Query(mode, from, to, fromName, toName, date, if (round) ret else "", adults, stops, smart, hostel, female, gender)
    fun load(q: Query) {
        from = q.from; fromName = q.fromName; to = q.to; toName = q.toName; adults = q.adults; stops = q.maxStops; smart = q.smart
        hostel = q.hostel; female = q.femaleDorm; gender = q.gender
        val today = LocalDate.now().toString()
        date = if (q.date >= today) q.date else LocalDate.now().plusDays(7).toString()
        round = q.ret.isNotEmpty(); if (round) ret = if (q.ret > date) q.ret else parseDate(date)!!.plusDays(2).toString()
    }
    fun valid() = when (mode) { Mode.HOTEL -> toName.isNotBlank() && ret > date; else -> from.isNotBlank() && to.isNotBlank() && from != to }
}

object Forms {
    val flight = Form(Mode.FLIGHT).apply { from = "IST"; fromName = "İstanbul"; to = "AMS"; toName = "Amsterdam" }
    val bus = Form(Mode.BUS).apply { from = "istanbul"; fromName = "İstanbul"; to = "ankara"; toName = "Ankara" }
    val hotel = Form(Mode.HOTEL).apply { toName = "Amsterdam"; to = "amsterdam" }
    fun of(m: Mode) = when (m) { Mode.FLIGHT -> flight; Mode.BUS -> bus; Mode.HOTEL -> hotel }
}

fun modeIcon(m: Mode): ImageVector = when (m) { Mode.FLIGHT -> Icons.Filled.Flight; Mode.BUS -> Icons.Filled.DirectionsBus; Mode.HOTEL -> Icons.Filled.Hotel }

fun startSearch(q: Query) { Store.addRecent(q); Nav.go(Screen.Results(q)) }

@Composable
fun SearchScreen(mode: Mode) {
    val f = Forms.of(mode)
    var picker by remember { mutableIntStateOf(0) } // 1 from, 2 to
    var cal by remember { mutableIntStateOf(-1) }
    val recents = Store.recents.filter { it.mode == mode }
    val favs = Store.favs.filter { it.mode == mode }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(28); Spacer(Modifier.width(10.dp))
            Text(when (mode) { Mode.FLIGHT -> "Uçak bileti"; Mode.BUS -> "Otobüs bileti"; Mode.HOTEL -> "Otel & hostel" },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (mode == Mode.FLIGHT) {
                Spacer(Modifier.width(10.dp))
                AssistChip(onClick = { if (Forms.flight.valid()) Nav.go(Screen.All) }, label = { Text("Hepsi") },
                    leadingIcon = { Icon(Icons.Outlined.Apps, null, Modifier.size(16.dp)) })
            }
        }
        if (favs.isNotEmpty() || recents.isNotEmpty()) {
            LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(favs, key = { "f" + Store.favKey(it) }) { q ->
                    InputChip(selected = true, onClick = { f.load(q); startSearch(f.query()) },
                        label = { Text(if (q.mode == Mode.HOTEL) q.toName else "${q.fromName} → ${q.toName}", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Filled.Star, null, Modifier.size(16.dp)) }, modifier = Modifier.animateItem())
                }
                items(recents, key = { it.key() }) { q ->
                    InputChip(selected = false, onClick = { f.load(q) },
                        label = { Text(if (q.mode == Mode.HOTEL) q.toName else "${q.fromName} → ${q.toName}", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Filled.History, null, Modifier.size(16.dp)) },
                        trailingIcon = { Icon(Icons.Filled.Close, null, Modifier.size(16.dp).clickable { Store.recents.remove(q); Store.save() }) },
                        modifier = Modifier.animateItem())
                }
            }
        }
        SearchCard(f, onPick = { picker = it }, onCal = { cal = it })
        Spacer(Modifier.height(12.dp))
    }
    if (picker != 0) PlacePicker(mode, picker == 1 && mode != Mode.HOTEL, onDismiss = { picker = 0 }) { code, name ->
        if (picker == 1 && mode != Mode.HOTEL) { f.from = code; f.fromName = name } else { f.to = code; f.toName = name }
        picker = 0
    }
    if (cal >= 0) CalendarSheet(f, cal) { cal = -1 }
}

@Composable
fun LineToggle(icon: ImageVector, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp)).clickable { onChange(!checked) }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Switch(checked, onChange)
    }
}

@Composable
fun SearchCard(f: Form, onPick: (Int) -> Unit, onCal: (Int) -> Unit) {
    var spin by remember { mutableFloatStateOf(0f) }
    val rot by animateFloatAsState(spin, tween(380, easing = FastOutSlowInEasing), label = "swap")
    Card2(Modifier.animateContentSize()) {
        if (f.mode != Mode.HOTEL) {
            Box(Modifier.fillMaxWidth()) {
                Column {
                    PlaceBox(Icons.Filled.FlightTakeoff.takeIf { f.mode == Mode.FLIGHT } ?: Icons.Filled.TripOrigin, "Nereden", f.fromName, f.from.takeIf { f.mode == Mode.FLIGHT } ?: "") { onPick(1) }
                    Spacer(Modifier.height(6.dp))
                    PlaceBox(Icons.Filled.FlightLand.takeIf { f.mode == Mode.FLIGHT } ?: Icons.Filled.Place, "Nereye", f.toName, f.to.takeIf { f.mode == Mode.FLIGHT } ?: "") { onPick(2) }
                }
                FilledIconButton(
                    onClick = {
                        spin += 180f
                        val a = f.from; val an = f.fromName; f.from = f.to; f.fromName = f.toName; f.to = a; f.toName = an
                    },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).size(42.dp).border(4.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                ) { Icon(Icons.Filled.SwapVert, "Yön değiştir", Modifier.rotate(rot)) }
            }
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(40.dp)) {
                SegmentedButton(!f.round, { f.round = false }, SegmentedButtonDefaults.itemShape(0, 2), icon = {}) { Text("Tek yön") }
                SegmentedButton(f.round, { f.round = true }, SegmentedButtonDefaults.itemShape(1, 2), icon = {}) { Text("Gidiş-dönüş") }
            }
        } else {
            PlaceBox(Icons.Filled.LocationCity, "Şehir / bölge", f.toName, "") { onPick(2) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateBox(Modifier.weight(1f), if (f.mode == Mode.HOTEL) "Giriş" else "Gidiş", f.date) { onCal(0) }
            AnimatedVisibility(f.round, Modifier.weight(1f), enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                DateBox(Modifier, if (f.mode == Mode.HOTEL) "Çıkış" else "Dönüş", f.ret) { onCal(1) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Group, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onClick = { if (f.adults > 1) f.adults-- }, Modifier.size(36.dp)) { Icon(Icons.Filled.Remove, null, Modifier.size(18.dp)) }
            AnimatedContent(f.adults, label = "pax") { Text("$it", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(20.dp), textAlign = TextAlign.Center) }
            IconButton(onClick = { if (f.adults < 9) f.adults++ }, Modifier.size(36.dp)) { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) }
            Spacer(Modifier.width(6.dp))
            when (f.mode) {
                Mode.FLIGHT -> SingleChoiceSegmentedButtonRow(Modifier.weight(1f).height(40.dp)) {
                    listOf("Direkt", "1 akt.", "2 akt.").forEachIndexed { i, t ->
                        SegmentedButton(f.stops == i, { f.stops = i }, SegmentedButtonDefaults.itemShape(i, 3), icon = {}) { Text(t, maxLines = 1, fontSize = 13.sp) }
                    }
                }
                Mode.BUS -> SingleChoiceSegmentedButtonRow(Modifier.weight(1f).height(40.dp)) {
                    SegmentedButton(f.gender == "E", { f.gender = "E" }, SegmentedButtonDefaults.itemShape(0, 2), icon = { Icon(Icons.Filled.Male, null, Modifier.size(16.dp)) }) { Text("Erkek") }
                    SegmentedButton(f.gender == "K", { f.gender = "K" }, SegmentedButtonDefaults.itemShape(1, 2), icon = { Icon(Icons.Filled.Female, null, Modifier.size(16.dp)) }) { Text("Kadın") }
                }
                Mode.HOTEL -> Spacer(Modifier.weight(1f))
            }
        }
        when (f.mode) {
            Mode.FLIGHT -> AnimatedVisibility(f.stops > 0) { LineToggle(Icons.Outlined.AltRoute, "Akıllı ayrı bilet", f.smart) { f.smart = it } }
            Mode.HOTEL -> {
                LineToggle(Icons.Outlined.Bed, "Sadece hostel", f.hostel) { f.hostel = it }
            }
            else -> {}
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { startSearch(f.query()) }, enabled = f.valid(),
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(18.dp)
        ) {
            Icon(Icons.Filled.Search, null); Spacer(Modifier.width(8.dp))
            Text("En ucuzu bul", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
}

@Composable
fun PlaceBox(icon: ImageVector, label: String, name: String, code: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(name.ifEmpty { "Seç" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (code.isNotEmpty()) Text(code, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 56.dp))
    }
}

@Composable
fun DateBox(modifier: Modifier, label: String, date: String, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(longDate(date), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun PlacePicker(mode: Mode, isFrom: Boolean, onDismiss: () -> Unit, onPick: (String, String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var map by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val geo = remember { mutableStateListOf<GeoHit>() }
    fun useLocation() {
        locating = true
        scope.launch {
            val p = Loc.current(ctx)
            if (p == null) { locating = false; android.widget.Toast.makeText(ctx, "Konum alınamadı", android.widget.Toast.LENGTH_SHORT).show(); return@launch }
            val here = Place("", "", "", "", p.first, p.second)
            when (mode) {
                Mode.FLIGHT -> Places.all.minByOrNull { Places.km(it, here) }?.let { onPick(it.code, it.city) }
                Mode.BUS -> Places.busData.minByOrNull { Places.km(it, here) }?.let { onPick(it.code, it.city) }
                Mode.HOTEL -> {
                    val h = Geo.reverse(p.first, p.second, 14)
                    val name = h?.let { g -> listOf(g.name, g.detail.substringBefore(',')).filter { it.isNotEmpty() }.distinct().joinToString(", ") } ?: "Konumum"
                    onPick(Places.slug(name), name)
                }
            }
            locating = false
        }
    }
    val perm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) useLocation()
    }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(250); runCatching { focus.requestFocus() }; kb?.show() }
    LaunchedEffect(q) {
        geo.clear()
        if (mode != Mode.FLIGHT && q.trim().length >= 3) {
            kotlinx.coroutines.delay(450)
            geo.addAll(Geo.search(q, mode == Mode.BUS))
        }
    }
    val n = Places.norm(q)
    val airports = if (mode == Mode.FLIGHT) Places.search(q) else emptyList()
    val cities = when (mode) {
        Mode.BUS -> Places.busCities.filter { n.isEmpty() || Places.norm(it.first).contains(n) }
        Mode.HOTEL -> (Places.all.map { it.city } + Places.busCities.map { it.first }).distinct().filter { n.isEmpty() || Places.norm(it).contains(n) }.map { it to Places.slug(it) }
        else -> emptyList()
    }
    fun pickFirst() {
        when {
            airports.isNotEmpty() -> onPick(airports[0].code, airports[0].city)
            cities.isNotEmpty() -> onPick(cities[0].second, cities[0].first)
            geo.isNotEmpty() -> geo[0].let { g -> onPick(Places.slug(g.name), if (mode == Mode.HOTEL && g.detail.isNotEmpty()) "${g.name}, ${g.detail.substringBefore(',')}" else g.name) }
            q.isNotBlank() -> onPick(Places.slug(q), q.trim())
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 16.dp).imePadding()) {
            Text(if (mode == Mode.HOTEL) "Nerede kalacaksın?" else if (isFrom) "Nereden" else "Nereye",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = q, onValueChange = { q = it }, singleLine = true,
                placeholder = { Text(when (mode) { Mode.FLIGHT -> "Şehir, havalimanı ya da kod"; Mode.BUS -> "İl ya da ilçe"; Mode.HOTEL -> "Şehir, ilçe, semt, mekan" }) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, null) } },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { pickFirst() }),
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
            LazyColumn(Modifier.weight(1f)) {
                item {
                    RowItem(Icons.Filled.MyLocation, if (locating) "Konum alınıyor…" else "Konumum",
                        when (mode) { Mode.FLIGHT -> "En yakın havalimanı"; Mode.BUS -> "En yakın şehir"; Mode.HOTEL -> "Bulunduğun semt" }, onClick = {
                            kb?.hide()
                            if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) useLocation()
                            else perm.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
                        })
                }
                item { RowItem(Icons.Filled.Map, "Haritadan seç", "Haritada dokunduğun yer", onClick = { kb?.hide(); map = true }) }
                if (mode == Mode.FLIGHT) {
                    val metros = airports.groupBy { it.metro }.filter { it.value.size > 1 }
                    items(airports, key = { it.code }) { p ->
                        RowItem(Icons.Filled.LocalAirport, "${p.city} · ${p.code}", "${p.name}, ${p.country}" + if (metros.containsKey(p.metro)) " · şehirde başka havalimanı var" else "", onClick = { onPick(p.code, p.city) })
                    }
                } else {
                    items(cities.take(30), key = { "c" + it.second }) { c -> RowItem(Icons.Filled.LocationCity, c.first, onClick = { onPick(c.second, c.first) }) }
                    if (geo.isNotEmpty()) item { SectionLabel("İlçe, semt ve yerler") }
                    items(geo, key = { "g" + it.name + it.detail + it.lat }) { g ->
                        RowItem(if (g.kind in listOf("hotel", "tourism", "amenity", "attraction")) Icons.Filled.Place else Icons.Filled.LocationOn, g.name, g.detail,
                            onClick = { onPick(Places.slug(g.name), if (mode == Mode.HOTEL && g.detail.isNotEmpty()) "${g.name}, ${g.detail.substringBefore(',')}" else g.name) })
                    }
                    if (q.isNotBlank()) item { RowItem(Icons.Filled.Edit, "\"${q.trim()}\" kullan", "Yazdığın gibi ara", onClick = { onPick(Places.slug(q), q.trim()) }) }
                }
            }
        }
    }
    if (map) MapPickDialog(mode, onDismiss = { map = false }) { code, name -> map = false; onPick(code, name) }
}

// ------------------------------------------------------------- price calendar

object CalCache {
    val prices = mutableStateMapOf<String, Double>() // route|date
    val campaign = mutableStateMapOf<String, Boolean>()
    val loaded = HashSet<String>()
}

@Composable
fun CalendarSheet(f: Form, startPhase: Int = 0, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val range = f.round
    var phase by remember { mutableIntStateOf(if (f.round) startPhase else 0) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(
        initialFirstVisibleItemIndex = (parseDate(if (startPhase == 1 && f.round) f.ret else f.date)?.let { d ->
            java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(LocalDate.now()), YearMonth.from(d)).toInt() } ?: 0).coerceIn(0, 11))
    val today = LocalDate.now()
    val months = remember { (0 until 12).map { YearMonth.from(today).plusMonths(it.toLong()) } }
    val (rf, rt) = if (phase == 1 && f.mode != Mode.HOTEL) f.to to f.from else f.from to f.to
    val route = "${f.mode.name}|$rf|$rt"
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Text(
                when { !range -> "Tarih seç"; phase == 0 -> if (f.mode == Mode.HOTEL) "Giriş tarihi" else "Gidiş tarihi"; else -> if (f.mode == Mode.HOTEL) "Çıkış tarihi" else "Dönüş tarihi" },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
                Legend(GOOD, "Ucuz"); Spacer(Modifier.width(14.dp)); Legend(MaterialTheme.colorScheme.onSurfaceVariant, "Normal"); Spacer(Modifier.width(14.dp)); Legend(BAD, "Pahalı"); Spacer(Modifier.width(14.dp)); Text("• kampanya", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz").forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (range) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(phase == 0, { phase = 0 }, { Text((if (f.mode == Mode.HOTEL) "Giriş: " else "Gidiş: ") + short(f.date)) }, Modifier.weight(1f))
                FilterChip(phase == 1, { phase = 1 }, { Text((if (f.mode == Mode.HOTEL) "Çıkış: " else "Dönüş: ") + short(f.ret)) }, Modifier.weight(1f))
            }
            LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(12.dp)) {
                items(months, key = { it.toString() }) { ym ->
                    LaunchedEffect(route, ym) {
                        if (f.mode == Mode.FLIGHT && rf.isNotEmpty() && rt.isNotEmpty()) {
                            val k = "$route|$ym"
                            if (CalCache.loaded.add(k)) {
                                val first = ym.atDay(1).let { if (it.isBefore(today)) today else it }
                                runCatching { Api.pegasusMonth(ctx, rf, rt, first.toString()) }.getOrDefault(emptyList()).forEach { c ->
                                    val key = "$route|${c.date}"
                                    val old = CalCache.prices[key]
                                    if (old == null || c.price < old) CalCache.prices[key] = c.price
                                    if (c.campaign) CalCache.campaign[key] = true
                                }
                                for (day in listOf(1, 15)) {
                                    val dd = ym.atDay(day).let { if (it.isBefore(today)) today else it }
                                    Api.calendar(rf, rt, dd.toString()).forEach { c ->
                                        val key = "$route|${c.date}"
                                        val old = CalCache.prices[key]
                                        if (c.changes <= f.stops && (old == null || c.price < old)) CalCache.prices[key] = c.price
                                    }
                                }
                            }
                        }
                    }
                    Month(ym, today, f, phase, route) { picked ->
                        if (!range) { f.date = picked.toString(); onDismiss() }
                        else if (phase == 0) {
                            f.date = picked.toString()
                            if (f.ret < f.date || (f.mode == Mode.HOTEL && f.ret == f.date)) f.ret = picked.plusDays(if (f.mode == Mode.HOTEL) 1 else 3).toString()
                            phase = 1
                        } else { f.ret = picked.toString(); onDismiss() }
                    }
                }
            }
        }
    }
}

@Composable
fun Legend(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(4.dp))
        Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Month(ym: YearMonth, today: LocalDate, f: Form, phase: Int, route: String, onPick: (LocalDate) -> Unit) {
    val title = ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("tr", "TR"))).replaceFirstChar { it.uppercase() }
    val days = (1..ym.lengthOfMonth()).map { ym.atDay(it) }
    val priceOf: (LocalDate) -> Double? = { d -> CalCache.prices["$route|$d"] ?: Store.history["$route|$d"] }
    val known = days.mapNotNull { d -> if (d.isBefore(today)) null else priceOf(d) }.sorted()
    val p33 = known.getOrNull(known.size / 3); val p66 = known.getOrNull(known.size * 2 / 3)
    val start = parseDate(f.date); val end = if (f.round) parseDate(f.ret) else null
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), textAlign = TextAlign.Center)
        val lead = ym.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
        val cells: List<LocalDate?> = List(lead) { null } + days
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f).height(58.dp).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val minDay = if (phase == 1 && f.round) parseDate(f.date)?.let { if (f.mode == Mode.HOTEL) it.plusDays(1) else it } ?: today else today
                            val past = d.isBefore(minDay)
                            val sel = d == start || d == end
                            val inRange = start != null && end != null && d.isAfter(start) && d.isBefore(end)
                            val p = if (past) null else priceOf(d)
                            val pc = when {
                                p == null || p33 == null || p66 == null || known.size < 3 -> MaterialTheme.colorScheme.onSurfaceVariant
                                p <= p33 -> GOOD
                                p <= p66 -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> BAD
                            }
                            val bg by animateColorAsState(
                                when { sel -> MaterialTheme.colorScheme.primary; inRange -> MaterialTheme.colorScheme.secondaryContainer; else -> Color.Transparent }, label = "d")
                            Column(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(bg).clickable(enabled = !past) { onPick(d) },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                            ) {
                                Text("${d.dayOfMonth}", fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = when { sel -> MaterialTheme.colorScheme.onPrimary; past -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f); else -> MaterialTheme.colorScheme.onSurface })
                                if (p != null) Text(compact(p) + if (CalCache.campaign["$route|$d"] == true) "•" else "", fontSize = 10.sp, maxLines = 1,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else pc, fontWeight = if (pc == GOOD) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}
