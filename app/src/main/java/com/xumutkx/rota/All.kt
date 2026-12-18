@file:OptIn(ExperimentalMaterial3Api::class)

package com.xumutkx.rota

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Genel arama: aynı rota için uçak + otobüs + otel tek ekranda. */
fun allQueries(): List<Pair<Mode, Query?>> {
    val f = Forms.flight
    val date = f.date
    val ret = if (f.round) f.ret else parseDate(date)!!.plusDays(2).toString()
    val fq = f.query()
    val bFrom = Places.busData.firstOrNull { Places.norm(it.city) == Places.norm(f.fromName) }
    val bTo = Places.busData.firstOrNull { Places.norm(it.city) == Places.norm(f.toName) }
    val bq = if (bFrom != null && bTo != null && bFrom.code != bTo.code)
        Query(Mode.BUS, bFrom.code, bTo.code, bFrom.city, bTo.city, date, "", f.adults, gender = Forms.bus.gender) else null
    val hq = Query(Mode.HOTEL, "", Places.slug(f.toName), "", f.toName, date, ret, f.adults, hostel = Forms.hotel.hostel)
    return listOf(Mode.FLIGHT to fq, Mode.BUS to bq, Mode.HOTEL to hq)
}

@Composable
fun AllScreen() {
    val ctx = LocalContext.current
    val qs = remember { allQueries() }
    val states = remember { qs.map { (_, q) -> q?.let { runSearch(ctx, it) } } }
    LaunchedEffect(Unit) { qs.forEach { (_, q) -> if (q != null) Store.addRecent(q) } }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { TopTitle("Hepsi · ${Forms.flight.toName}") }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("${Forms.flight.fromName} → ${Forms.flight.toName} · ${longDate(Forms.flight.date)}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            qs.forEachIndexed { i, (mode, q) ->
                item(key = mode.name) {
                    val st = states[i]
                    val best = st?.offers?.minByOrNull { it.total }
                    val loading = st != null && st.states.values.any { it.state <= 1 }
                    Card2(onClick = if (q != null) ({ Nav.go(Screen.Results(q)) }) else null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                Icon(modeIcon(mode), null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(when (mode) { Mode.FLIGHT -> "Uçak"; Mode.BUS -> "Otobüs"; Mode.HOTEL -> "Konaklama" }, fontWeight = FontWeight.SemiBold)
                                Text(when {
                                    q == null -> "Bu rotada otobüs yok"
                                    best != null -> best.title + (if (best.dep.isNotEmpty()) " · ${best.dep}" else "") + " · ${best.srcName}"
                                    loading -> "Aranıyor…"
                                    else -> "Sonuç yok"
                                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (st != null) Text("${st.offers.size} sonuç", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (loading && best == null) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else AnimatedContent(best?.total ?: 0.0, label = "p") { v ->
                                Text(if (v > 0) money(v) else "—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp).clip(CircleShape))
                    }
                }
            }
            item {
                val f = states[0]?.offers?.minOfOrNull { it.total }
                val b = states[1]?.offers?.minOfOrNull { it.total }
                val h = states[2]?.offers?.minOfOrNull { it.total }
                val way = listOfNotNull(f, b).minOrNull()
                if (way != null && h != null) Card2 {
                    Text("En ucuz paket", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text(money(way + h), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text((if (way == b) "Otobüs" else "Uçak") + " ${money(way)} + konaklama ${money(h)}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
