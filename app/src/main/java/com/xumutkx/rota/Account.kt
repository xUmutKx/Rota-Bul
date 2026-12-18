@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.xumutkx.rota

import android.app.Activity
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.CookieManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun AccountScreen() {
    val pax = Store.defaultPax()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(76.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    if (pax != null && pax.first.isNotEmpty())
                        Text((pax.first.take(1) + pax.last.take(1)).uppercase(), color = MaterialTheme.colorScheme.onPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    else Icon(Icons.Filled.Person, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(38.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(if (pax != null) "${pax.first} ${pax.last}" else "Profil", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("${Store.tickets.size} bilet · ${Store.alarms.count { it.on }} alarm · ${Store.passengers.size} yolcu",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        item { SectionLabel("Seyahat") }
        item {
            Card2 {
                RowItem(Icons.Filled.ConfirmationNumber, "Biletlerim", "PNR, QR / biniş kartı, otel rezervasyonları", onClick = { Nav.go(Screen.Tickets) })
                RowItem(Icons.Filled.NotificationsActive, "Fiyat alarmları", "${Store.alarms.size} alarm", onClick = { Nav.go(Screen.Alarms) })
                RowItem(Icons.Filled.Groups, "Yolcular", "Pasaport, TC, mil numaraları — formları otomatik doldurur", onClick = { Nav.go(Screen.Passengers) })
            }
        }
        item { SectionLabel("Kartlarım") }
        item { CardsSection() }
        item { SectionLabel("Hesaplar") }
        item {
            Card2 {
                RowItem(Icons.Filled.AccountCircle, "Site hesapları", "Pegasus, THY, AJet… giriş, öğrenci, promosyon kodları", onClick = { Nav.go(Screen.Accounts) })
                RowItem(Icons.Filled.Hub, "Kaynaklar", "${Sources.all.size} site · ücret/komisyon ayarı", onClick = { Nav.go(Screen.SourcesS) })
            }
        }
        item { SectionLabel("Uygulama") }
        item {
            Card2 {
                RowItem(Icons.Filled.Palette, "Görünüm ve ayarlar", "Tema, renk paleti, aktarma algoritması, API anahtarları", onClick = { Nav.go(Screen.SettingsS) })
            }
        }
        item {
            val ctx = LocalContext.current
            val scope = rememberCoroutineScope()
            var checking by remember { mutableStateOf(false) }
            var msg by remember { mutableStateOf("") }
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Rota Bul v${Updater.versionName(ctx)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    checking = true; msg = ""
                    scope.launch { val r = Updater.check(ctx); checking = false; msg = if (Updater.latest == null) (if (r == null) "Bağlanılamadı" else "Güncelsin") else "" }
                }, enabled = !checking) {
                    Icon(Icons.Outlined.SystemUpdate, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (checking) "Denetleniyor…" else "Güncellemeleri denetle")
                }
                if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------------------------------------------------------- passengers

@Composable
fun PassengersScreen() {
    var edit by remember { mutableStateOf<Passenger?>(null) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopTitle("Yolcular") },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { edit = Passenger(isDefault = Store.passengers.isEmpty()) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Yolcu ekle") }) }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (Store.passengers.isEmpty()) item { Empty(Icons.Outlined.Badge, "Pasaport ve kimlik bilgilerini bir kez kaydet,\nsitelerde tek dokunuşla doldur.") }
            items(Store.passengers, key = { it.id }) { p ->
                Card2(Modifier.animateItem(), onClick = { edit = p }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (p.gender == "K") Icons.Filled.Female else Icons.Filled.Male, null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${p.first} ${p.last}", fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(p.birth.ifEmpty { null }?.let { short(it) + " " + it.take(4) }, if (p.passport.isNotEmpty()) "Pasaport ••${p.passport.takeLast(3)}" else null,
                                if (p.student) "Öğrenci" else null).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (p.isDefault) AssistChip({}, { Text("Varsayılan") }, leadingIcon = { Icon(Icons.Filled.Star, null, Modifier.size(14.dp)) })
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
    edit?.let { p -> PassengerEditor(p) { edit = null } }
}

@Composable
fun PassengerEditor(p0: Passenger, onDone: () -> Unit) {
    var p by remember { mutableStateOf(p0) }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("Yolcu") },
                    navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.Filled.Close, null) } },
                    actions = {
                        if (Store.passengers.any { it.id == p.id }) IconButton(onClick = { Store.passengers.removeAll { it.id == p.id }; Store.save(); onDone() }) { Icon(Icons.Filled.DeleteOutline, "Sil") }
                        IconButton(onClick = {
                            val list = Store.passengers.map { if (p.isDefault) it.copy(isDefault = false) else it }.toMutableList()
                            val i = list.indexOfFirst { it.id == p.id }
                            if (i >= 0) list[i] = p else list.add(p)
                            Store.passengers.clear(); Store.passengers.addAll(list); Store.save(); onDone()
                        }) { Icon(Icons.Filled.Check, "Kaydet") }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp)) {
                item {
                    Field(p.first, "Ad", Icons.Outlined.Person) { p = p.copy(first = it) }
                    Field(p.last, "Soyad", Icons.Outlined.Person) { p = p.copy(last = it) }
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        SegmentedButton(p.gender == "E", { p = p.copy(gender = "E") }, SegmentedButtonDefaults.itemShape(0, 2), icon = { Icon(Icons.Filled.Male, null) }) { Text("Erkek") }
                        SegmentedButton(p.gender == "K", { p = p.copy(gender = "K") }, SegmentedButtonDefaults.itemShape(1, 2), icon = { Icon(Icons.Filled.Female, null) }) { Text("Kadın") }
                    }
                    Field(p.birth, "Doğum tarihi (YYYY-AA-GG)", Icons.Outlined.Cake) { p = p.copy(birth = it) }
                    Field(p.tc, "TC kimlik no", Icons.Outlined.Badge, kb = KeyboardType.Number) { p = p.copy(tc = it) }
                    Field(p.nationality, "Uyruk", Icons.Outlined.Flag) { p = p.copy(nationality = it) }
                    SectionLabel("Pasaport")
                    Field(p.passport, "Pasaport no", Icons.Outlined.Book) { p = p.copy(passport = it) }
                    Field(p.passportExp, "Son geçerlilik (YYYY-AA-GG)", Icons.Outlined.Event) { p = p.copy(passportExp = it) }
                    SectionLabel("İletişim")
                    Field(p.email, "E-posta", Icons.Outlined.Email, kb = KeyboardType.Email) { p = p.copy(email = it) }
                    Field(p.phone, "Telefon", Icons.Outlined.Phone, kb = KeyboardType.Phone) { p = p.copy(phone = it) }
                    SectionLabel("Üyelik")
                    Field(p.miles, "Miles&Smiles no", Icons.Outlined.Loyalty) { p = p.copy(miles = it) }
                    Field(p.bolbol, "BolBol no", Icons.Outlined.Loyalty) { p = p.copy(bolbol = it) }
                    Toggle(Icons.Outlined.School, "Öğrenci", "Öğrenci tarifeleri için", p.student) { p = p.copy(student = it) }
                    Toggle(Icons.Outlined.Star, "Varsayılan yolcu", "", p.isDefault) { p = p.copy(isDefault = it) }
                    Text("Bilgiler sadece bu cihazda saklanır.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(16.dp), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- tickets hub

fun manageUrl(t: Ticket): String {
    val c = Places.norm(t.company)
    return when {
        c.contains("pegasus") -> "https://web.flypgs.com/manage-booking?pnr=${t.pnr}&surname=${Uri.encode(t.surname)}"
        c.contains("thy") || c.contains("turkish") || c.contains("turk hava") -> "https://www.turkishairlines.com/tr-tr/any-content/manage-booking/"
        c.contains("ajet") || c.contains("anadolu") -> "https://ajet.com/tr"
        c.contains("sunexpress") -> "https://www.sunexpress.com/tr-tr/manage-booking/"
        c.contains("wizz") -> "https://wizzair.com/tr-tr#/booking/manage-booking"
        c.contains("obilet") -> "https://www.obilet.com/"
        c.contains("booking") -> "https://secure.booking.com/myreservations.html"
        else -> "https://www.google.com/search?q=" + Uri.encode("${t.company} rezervasyon sorgula ${t.pnr}")
    }
}

@Composable
fun TicketsScreen() {
    var edit by remember { mutableStateOf<Ticket?>(null) }
    var qr by remember { mutableStateOf<Ticket?>(null) }
    val ctx = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopTitle("Biletlerim") },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = { edit = Ticket(date = java.time.LocalDate.now().toString()) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Bilet ekle") }) }
    ) { pad ->
        val list = Store.tickets.sortedBy { it.date }
        val today = java.time.LocalDate.now().toString()
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (list.isEmpty()) item { Empty(Icons.Outlined.ConfirmationNumber, "PNR, biniş kartı QR'ı ve otel rezervasyonlarını\ntek yerde tut.") }
            val up = list.filter { it.date >= today }; val past = list.filter { it.date < today }
            if (up.isNotEmpty()) item { SectionLabel("Yaklaşan") }
            items(up, key = { it.id }) { t -> TicketCard(t, Modifier.animateItem(), { edit = t }, { qr = t }) }
            if (past.isNotEmpty()) item { SectionLabel("Geçmiş") }
            items(past.reversed(), key = { it.id }) { t -> TicketCard(t, Modifier.animateItem(), { edit = t }, { qr = t }) }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
    edit?.let { TicketEditor(it) { edit = null } }
    qr?.let { t ->
        Dialog(onDismissRequest = { qr = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            val act = ctx as? Activity
            DisposableEffect(Unit) {
                val w = act?.window; val lp = w?.attributes; val old = lp?.screenBrightness ?: -1f
                if (w != null && lp != null) { lp.screenBrightness = 1f; w.attributes = lp }
                onDispose { if (w != null) { val l2 = w.attributes; l2.screenBrightness = old; w.attributes = l2 } }
            }
            Column(Modifier.fillMaxSize().background(Color.White).clickable { qr = null }.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val bmp = remember(t.image) { runCatching { BitmapFactory.decodeFile(t.image)?.asImageBitmap() }.getOrNull() }
                if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
                Spacer(Modifier.height(16.dp))
                Text(t.pnr, color = Color.Black, fontSize = 36.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 6.sp)
                Text("${t.company} · ${t.from} → ${t.to}", color = Color.DarkGray)
                if (t.seat.isNotEmpty()) Text("Koltuk ${t.seat}", color = Color.DarkGray)
            }
        }
    }
}

@Composable
fun TicketCard(t: Ticket, modifier: Modifier, onEdit: () -> Unit, onQr: () -> Unit) {
    val ctx = LocalContext.current
    Card2(modifier, onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(modeIcon(t.kind), null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (t.kind == Mode.HOTEL) t.to.ifEmpty { t.company } else "${t.from} → ${t.to}", fontWeight = FontWeight.SemiBold)
                Text(listOf(longDate(t.date), t.time, t.company, t.number).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (t.pnr.isNotEmpty() || t.image.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (t.pnr.isNotEmpty()) {
                    Text(t.pnr, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 3.sp,
                        modifier = Modifier.clickable { copy(ctx, t.pnr) })
                }
                Spacer(Modifier.weight(1f))
                if (t.image.isNotEmpty()) IconButton(onClick = onQr) { Icon(Icons.Filled.QrCode2, "QR") }
                if (t.kind == Mode.FLIGHT && t.number.isNotEmpty())
                    IconButton(onClick = { Nav.web("https://www.google.com/search?q=" + Uri.encode("${t.number} flight status"), "Uçuş durumu") }) { Icon(Icons.Filled.FlightTakeoff, "Durum") }
                IconButton(onClick = { Nav.web(manageUrl(t), t.company.ifEmpty { "Rezervasyon" }) }) { Icon(Icons.Filled.ManageSearch, "Yönet") }
            }
        }
    }
}

@Composable
fun TicketEditor(t0: Ticket, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var t by remember { mutableStateOf(t0.copy(surname = t0.surname.ifEmpty { Store.defaultPax()?.last ?: "" })) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runCatching {
            val f = File(ctx.filesDir, "t_${t.id}.img")
            ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            t = t.copy(image = f.absolutePath)
        }
    }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("Bilet") },
                    navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.Filled.Close, null) } },
                    actions = {
                        if (Store.tickets.any { it.id == t.id }) IconButton(onClick = {
                            Store.tickets.removeAll { it.id == t.id }; if (t.image.isNotEmpty()) File(t.image).delete(); Store.save(); onDone()
                        }) { Icon(Icons.Filled.DeleteOutline, "Sil") }
                        IconButton(onClick = {
                            val i = Store.tickets.indexOfFirst { it.id == t.id }
                            if (i >= 0) Store.tickets[i] = t else Store.tickets.add(t)
                            Store.save(); onDone()
                        }) { Icon(Icons.Filled.Check, "Kaydet") }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp)) {
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Mode.entries.forEachIndexed { i, m ->
                            SegmentedButton(t.kind == m, { t = t.copy(kind = m) }, SegmentedButtonDefaults.itemShape(i, 3), icon = { Icon(modeIcon(m), null, Modifier.size(16.dp)) }) {
                                Text(when (m) { Mode.FLIGHT -> "Uçak"; Mode.BUS -> "Otobüs"; Mode.HOTEL -> "Otel" })
                            }
                        }
                    }
                    Field(t.pnr, if (t.kind == Mode.HOTEL) "Rezervasyon no" else "PNR", Icons.Outlined.ConfirmationNumber) { t = t.copy(pnr = it.uppercase()) }
                    Field(t.surname, "Soyad", Icons.Outlined.Person) { t = t.copy(surname = it) }
                    Field(t.company, if (t.kind == Mode.HOTEL) "Otel / site" else "Firma", Icons.Outlined.Business) { t = t.copy(company = it) }
                    if (t.kind != Mode.HOTEL) Field(t.from, "Nereden", Icons.Outlined.TripOrigin) { t = t.copy(from = it) }
                    Field(t.to, if (t.kind == Mode.HOTEL) "Şehir" else "Nereye", Icons.Outlined.Place) { t = t.copy(to = it) }
                    Field(t.date, "Tarih (YYYY-AA-GG)", Icons.Outlined.Event) { t = t.copy(date = it) }
                    Field(t.time, "Saat", Icons.Outlined.Schedule) { t = t.copy(time = it) }
                    if (t.kind != Mode.HOTEL) Field(t.number, if (t.kind == Mode.FLIGHT) "Uçuş no (TK1951)" else "Sefer / peron", Icons.Outlined.Numbers) { t = t.copy(number = it.uppercase()) }
                    Field(t.seat, if (t.kind == Mode.HOTEL) "Oda" else "Koltuk", Icons.Outlined.EventSeat) { t = t.copy(seat = it) }
                    Field(t.note, "Not", Icons.Outlined.Notes) { t = t.copy(note = it) }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.QrCode2, null); Spacer(Modifier.width(8.dp))
                        Text(if (t.image.isEmpty()) "Biniş kartı / QR görseli ekle" else "Görseli değiştir")
                    }
                    if (t.image.isNotEmpty()) {
                        val bmp = remember(t.image) { runCatching { BitmapFactory.decodeFile(t.image)?.asImageBitmap() }.getOrNull() }
                        if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.FillWidth)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- alarms

@Composable
fun AlarmsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopTitle("Fiyat alarmları") {
                IconButton(onClick = {
                    checking = true
                    scope.launch { runCatching { AlarmJob.checkAll(ctx) }; checking = false }
                }, enabled = !checking) {
                    if (checking) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.Refresh, "Şimdi kontrol et")
                }
            }
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (Store.alarms.isEmpty()) item { Empty(Icons.Outlined.NotificationsNone, "Sonuç ekranında zil ikonuyla alarm kur.\nFiyat düşünce ya da hedefe gelince bildirim gelir.") }
            items(Store.alarms.toList(), key = { it.id }) { a ->
                Card2(Modifier.animateItem(), onClick = { Nav.go(Screen.Results(a.q)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(modeIcon(a.q.mode), null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.q.label(), fontWeight = FontWeight.SemiBold)
                            Text("Hedef ${money(a.target)} · son ${money(a.last)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(a.on, { v ->
                            val i = Store.alarms.indexOfFirst { it.id == a.id }
                            if (i >= 0) { Store.alarms[i] = a.copy(on = v); Store.save(); AlarmJob.schedule(ctx) }
                        })
                    }
                    if (a.hist.size >= 2) Spark(a.hist, Modifier.fillMaxWidth().height(40.dp).padding(top = 8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { Store.alarms.removeAll { it.id == a.id }; Store.save(); AlarmJob.schedule(ctx) }) {
                            Icon(Icons.Filled.DeleteOutline, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Sil")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Spark(v: List<Double>, modifier: Modifier) {
    val c = MaterialTheme.colorScheme.primary
    val down = v.last() <= v.first()
    val lc = if (down) GOOD else BAD
    androidx.compose.foundation.Canvas(modifier) {
        val mn = v.min(); val mx = v.max(); val r = (mx - mn).takeIf { it > 0 } ?: 1.0
        val path = androidx.compose.ui.graphics.Path()
        v.forEachIndexed { i, x ->
            val px = size.width * i / (v.size - 1); val py = size.height - (size.height * ((x - mn) / r)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(path, lc, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

// ---------------------------------------------------------------- site accounts

@Composable
fun AccountsScreen() {
    var edit by remember { mutableStateOf<Account?>(null) }
    val ctx = LocalContext.current
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { TopTitle("Site hesapları") }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Hesabına uygulama içinde bir kez giriş yap; oturum saklanır. Arama sonucundan siteye geçince öğrenci/üye fiyatın görünür, kodları tek dokunuşla uygularsın.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(8.dp))
            }
            items(Store.accounts.toList().chunked(2), key = { it.first().id }) { row ->
                Row(Modifier.fillMaxWidth().animateItem(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { a ->
                        val n = a.codes.split(',', '\n').count { it.isNotBlank() }
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                                .clickable { Nav.web(a.url, a.name) }.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text(a.name.take(1), fontWeight = FontWeight.Bold, fontSize = 22.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                if (a.student) Icon(Icons.Filled.School, null, Modifier.size(18.dp).align(Alignment.BottomEnd).clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(2.dp), tint = MaterialTheme.colorScheme.onPrimary)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(a.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(listOfNotNull(if (a.student) "Öğrenci" else null, if (n > 0) "$n kod" else null).joinToString(" · ").ifEmpty { "Giriş yap" },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = { edit = a }) { Icon(Icons.Outlined.Tune, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Ayarla") }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item {
                OutlinedButton(onClick = {
                    CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush()
                    android.widget.Toast.makeText(ctx, "Tüm oturumlar kapatıldı", android.widget.Toast.LENGTH_SHORT).show()
                }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Logout, null); Spacer(Modifier.width(8.dp)); Text("Tüm sitelerden çıkış yap") }
            }
        }
    }
    edit?.let { a0 ->
        var a by remember(a0.id) { mutableStateOf(a0) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(a0.name) },
            text = {
                Column {
                    Toggle(Icons.Outlined.School, "Öğrenci hesabı", "", a.student) { a = a.copy(student = it) }
                    Field(a.member, "Üyelik no", Icons.Outlined.Loyalty) { a = a.copy(member = it) }
                    OutlinedTextField(a.codes, { a = a.copy(codes = it) }, label = { Text("Promosyon kodları (virgülle)") }, leadingIcon = { Icon(Icons.Outlined.LocalOffer, null) },
                        shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Field(a.url, "Adres", Icons.Outlined.Link) { a = a.copy(url = it) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val i = Store.accounts.indexOfFirst { it.id == a.id }; if (i >= 0) Store.accounts[i] = a; Store.save(); edit = null
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("Vazgeç") } }
        )
    }
}

// ---------------------------------------------------------------- sources

@Composable
fun SourcesScreen() {
    var feeEdit by remember { mutableStateOf<Source?>(null) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { TopTitle("Kaynaklar") }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item {
                Text("Taranan kaynaklar arka planda gerçek tarayıcıyla açılıp fiyatlar okunur. 'Aç' kaynakları sadece bağlantıdır. Komisyon/hizmet bedeli girersen sonuçlar ücret dahil sıralanabilir.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(8.dp))
            }
            Mode.entries.forEach { m ->
                item { SectionLabel(when (m) { Mode.FLIGHT -> "Uçak"; Mode.BUS -> "Otobüs"; Mode.HOTEL -> "Otel" }) }
                items(Sources.of(m), key = { it.id }) { s ->
                    val fee = listOfNotNull((Store.feeFix[s.id] ?: 0.0).takeIf { it > 0 }?.let { money(it) }, (Store.feePct[s.id] ?: 0.0).takeIf { it > 0 }?.let { "%$it" }).joinToString(" + ")
                    RowItem(if (s.parser >= 0) Icons.Filled.TravelExplore else Icons.Outlined.OpenInBrowser, s.name,
                        listOf(if (s.parser >= 0) "Taranır" else "Aç", s.note, if (fee.isNotEmpty()) "Ücret $fee" else "").filter { it.isNotEmpty() }.joinToString(" · "),
                        trailing = { Switch(Store.isOn(s), { Store.sourceOn[s.id] = it; Store.save() }) },
                        onClick = { feeEdit = s })
                }
            }
        }
    }
    feeEdit?.let { s ->
        var fix by remember(s.id) { mutableStateOf((Store.feeFix[s.id] ?: 0.0).let { if (it > 0) it.toInt().toString() else "" }) }
        var pct by remember(s.id) { mutableStateOf((Store.feePct[s.id] ?: 0.0).let { if (it > 0) it.toString() else "" }) }
        AlertDialog(
            onDismissRequest = { feeEdit = null },
            title = { Text("${s.name} ücretleri") },
            text = {
                Column {
                    Text("Ödeme adımında eklenen hizmet bedeli / komisyon.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Field(fix, "Sabit (₺, kişi başı)", Icons.Outlined.Payments, kb = KeyboardType.Number) { fix = it }
                    Field(pct, "Yüzde (%)", Icons.Outlined.Percent, kb = KeyboardType.Decimal) { pct = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    Store.feeFix[s.id] = fix.replace(',', '.').toDoubleOrNull() ?: 0.0
                    Store.feePct[s.id] = pct.replace(',', '.').toDoubleOrNull() ?: 0.0
                    Store.save(); feeEdit = null
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { Nav.web(s.url(Forms.of(s.mode).query()), s.name); feeEdit = null }) { Text("Siteyi aç") } }
        )
    }
}

// ---------------------------------------------------------------- settings + palette maker

val SWATCHES = listOf(0xFFFFFFFF, 0xFF8AB4F8, 0xFF7FD1AE, 0xFFF28B82, 0xFFFDD663, 0xFFC58AF9, 0xFF78D9EC, 0xFFFCAD70, 0xFFFF8BCB, 0xFFB0BEC5)

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val s = Store.settings
    var hsv by remember { mutableStateOf(FloatArray(3).also { android.graphics.Color.colorToHSV(s.accent, it) }.toList()) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { TopTitle("Görünüm ve ayarlar") }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item { SectionLabel("Tema") }
            item {
                Card2 {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf("AMOLED", "Koyu", "Açık", "Sistem").forEachIndexed { i, t ->
                            SegmentedButton(s.theme == i, { Store.set(s.copy(theme = i)) }, SegmentedButtonDefaults.itemShape(i, 4), icon = {}) { Text(t, maxLines = 1, fontSize = 12.sp) }
                        }
                    }
                    if (android.os.Build.VERSION.SDK_INT >= 31)
                        Toggle(Icons.Outlined.Wallpaper, "Material You", "Duvar kağıdından renk", s.dynamic) { Store.set(s.copy(dynamic = it)) }
                    Toggle(Icons.Outlined.Animation, "Animasyonlar", "", s.anim) { Store.set(s.copy(anim = it)) }
                }
            }
            item { SectionLabel("Palet") }
            item {
                Card2 {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        SWATCHES.forEach { c ->
                            val sel = s.accent == c.toInt() && !s.dynamic
                            val sz by animateDpAsState(if (sel) 44.dp else 36.dp, label = "sw")
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(sz).clip(CircleShape).background(Color(c))
                                    .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline, CircleShape)
                                    .clickable {
                                        Store.set(s.copy(accent = c.toInt(), dynamic = false))
                                        hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toInt(), it) }.toList()
                                    })
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Palet yapıcı", style = MaterialTheme.typography.labelLarge, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    val preview = Color(android.graphics.Color.HSVToColor(hsv.toFloatArray()))
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(preview))
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = { Store.set(s.copy(accent = preview.toArgb(), dynamic = false)) },
                            colors = ButtonDefaults.buttonColors(containerColor = preview, contentColor = accentOn(preview))) { Text("Uygula") }
                    }
                    Text("Ton", style = MaterialTheme.typography.labelSmall)
                    Slider(hsv[0], { hsv = listOf(it, hsv[1], hsv[2]) }, valueRange = 0f..360f)
                    Text("Doygunluk", style = MaterialTheme.typography.labelSmall)
                    Slider(hsv[1], { hsv = listOf(hsv[0], it, hsv[2]) })
                    Text("Parlaklık", style = MaterialTheme.typography.labelSmall)
                    Slider(hsv[2], { hsv = listOf(hsv[0], hsv[1], it) })
                }
            }
            item { SectionLabel("Akıllı aktarma algoritması") }
            item {
                Card2 {
                    Text("Minimum aktarma süresi: ${s.mct / 60} sa ${s.mct % 60} dk", style = MaterialTheme.typography.bodyMedium)
                    Slider(s.mct.toFloat(), { Store.set(s.copy(mct = (it / 15).toInt() * 15)) }, valueRange = 60f..480f)
                    Text("Rota sapması: ${"%.1f".format(s.detour)}×  (yüksek = Hindistan gibi uzak aktarmalar)", style = MaterialTheme.typography.bodyMedium)
                    Slider(s.detour.toFloat(), { Store.set(s.copy(detour = Math.round(it * 10) / 10.0)) }, valueRange = 1.2f..4f)
                    Toggle(Icons.Outlined.Bedtime, "Gece aktarması", "Ertesi gün devam eden bağlantılar", s.overnight) { Store.set(s.copy(overnight = it)) }
                }
            }
            item { SectionLabel("Yolculuk tercihleri") }
            item {
                Card2 {
                    PrefRow(Icons.Outlined.EventSeat, "Uçak koltuğu", SEATS, s.seat) { Store.set(Store.settings.copy(seat = it)) }
                    PrefRow(Icons.Outlined.Restaurant, "Yemek", MEALS, s.meal) { Store.set(Store.settings.copy(meal = it)) }
                    PrefRow(Icons.Outlined.Luggage, "Bagaj", BAGS, s.bag) { Store.set(Store.settings.copy(bag = it)) }
                    PrefRow(Icons.Outlined.AirlineSeatReclineNormal, "Otobüs koltuğu", BUS_SEATS, s.busSeat) { Store.set(Store.settings.copy(busSeat = it)) }
                    Text("Sitelerde 'Yolcu doldur' bu tercihleri de seçmeye çalışır; ödeme ekranında hatırlatma çubuğunda görünür.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
            item { SectionLabel("Arama") }
            item {
                Card2 {
                    Toggle(Icons.Outlined.AutoAwesome, "Akıllı kaynak seçimi", "Rotaya göre en ucuz siteleri seçer (yurt içi, Asya, Avrupa…)", s.smartSrc) { Store.set(s.copy(smartSrc = it)) }
                    Text("Paralel kaynak: ${s.parallel}", style = MaterialTheme.typography.bodyMedium)
                    Slider(s.parallel.toFloat(), { Store.set(s.copy(parallel = it.toInt())) }, valueRange = 1f..8f, steps = 6)
                    Text("Kaynak başına süre: ${s.timeout} sn", style = MaterialTheme.typography.bodyMedium)
                    Slider(s.timeout.toFloat(), { Store.set(s.copy(timeout = it.toInt())) }, valueRange = 8f..40f)
                    Text("Alarm kontrol sıklığı: ${s.alarmHours} saat", style = MaterialTheme.typography.bodyMedium)
                    Slider(s.alarmHours.toFloat(), { Store.set(s.copy(alarmHours = it.toInt())); AlarmJob.schedule(ctx) }, valueRange = 1f..24f)
                }
            }
            item { SectionLabel("API anahtarları (isteğe bağlı)") }
            item {
                Card2 {
                    var tp by remember { mutableStateOf(s.tpToken) }
                    var sk by remember { mutableStateOf(s.serpKey) }
                    Field(tp, "Travelpayouts token", Icons.Outlined.Key) { tp = it.trim(); Store.set(Store.settings.copy(tpToken = tp)) }
                    Text("Ücretsiz. Gerçek uçuş saatleriyle akıllı aktarma (travelpayouts.com).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Field(sk, "SerpApi key", Icons.Outlined.Key) { sk = it.trim(); Store.set(Store.settings.copy(serpKey = sk)) }
                    Text("Google Flights / Hotels verisini API ile çeker (ayda 100 ücretsiz).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SectionLabel("Veri") }
            item {
                Card2 {
                    RowItem(Icons.Outlined.History, "Arama geçmişini temizle", onClick = { Store.recents.clear(); Store.save() })
                    RowItem(Icons.Outlined.DeleteSweep, "Fiyat geçmişini temizle", "Takvim renkleri sıfırlanır", onClick = { Store.history.clear(); CalCache.prices.clear(); CalCache.loaded.clear(); Store.save() })
                }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
fun PrefRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, opts: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(8.dp))
            Text(title, fontWeight = FontWeight.Medium)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            opts.forEachIndexed { i, o -> FilterChip(sel == i, { onSel(i) }, { Text(o) }) }
        }
    }
}
