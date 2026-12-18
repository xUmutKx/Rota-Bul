@file:OptIn(ExperimentalMaterial3Api::class)

package com.xumutkx.rota

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

object Fill {
    fun js(p: Passenger): String {
        val o = JSONObject().apply {
            put("fn", p.first); put("ln", p.last); put("em", p.email); put("ph", p.phone); put("tc", p.tc)
            put("pp", p.passport); put("pe", p.passportExp); put("bd", p.birth); put("ff", p.miles.ifEmpty { p.bolbol }); put("g", p.gender)
            put("seat", Store.settings.seat); put("meal", Store.settings.meal)
        }
        return """(function(p){
function iso(d){return d||'';}
function tr(d){if(!d)return '';var a=d.split('-');return a.length==3?a[2]+'.'+a[1]+'.'+a[0]:d;}
function set(el,v){if(!v)return false;try{var pr=el.tagName=='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;Object.getOwnPropertyDescriptor(pr,'value').set.call(el,v);}catch(e){el.value=v;}
el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));el.dispatchEvent(new Event('blur',{bubbles:true}));return true;}
var n=0;document.querySelectorAll('input,textarea').forEach(function(el){
 if(el.type=='hidden'||el.type=='checkbox'||el.type=='radio'||el.type=='password')return;
 var k=((el.name||'')+' '+(el.id||'')+' '+(el.placeholder||'')+' '+(el.getAttribute('autocomplete')||'')+' '+(el.getAttribute('aria-label')||'')+' '+(el.getAttribute('formcontrolname')||'')).toLowerCase();
 var lb=el.id?document.querySelector('label[for="'+el.id+'"]'):null;if(lb)k+=' '+lb.innerText.toLowerCase();
 var v=null;
 if(/e-?mail|eposta|e-posta/.test(k))v=p.em;
 else if(/phone|tel|gsm|mobile|cep/.test(k))v=p.ph;
 else if(/passport.*(exp|valid)|expir|son kullan|ge[cç]erlilik/.test(k))v=el.type=='date'?iso(p.pe):tr(p.pe);
 else if(/passport|pasaport|document.?n/.test(k))v=p.pp;
 else if(/birth|do[gğ]um|dob/.test(k))v=el.type=='date'?iso(p.bd):tr(p.bd);
 else if(/tckn|tc.?kimlik|identity|kimlik|citizen|national.?id/.test(k))v=p.tc;
 else if(/miles|ffp|frequent|bolbol|loyalty|[uü]yelik/.test(k))v=p.ff;
 else if(/surname|last.?name|family|soyad|lastname/.test(k))v=p.ln;
 else if(/first.?name|given|firstname|(^|[^a-z])ad([^a-z]|$)|(^|[^a-z])name([^a-z]|$)|isim/.test(k))v=p.fn;
 if(v&&!el.value&&set(el,v))n++;});
document.querySelectorAll('select').forEach(function(s){var k=((s.name||'')+' '+(s.id||'')).toLowerCase();
 if(/gender|cinsiyet|title|unvan/.test(k)){for(var i=0;i<s.options.length;i++){var t=(s.options[i].text+' '+s.options[i].value).toLowerCase();
 if((p.g=='K'&&/(kad[iı]n|female|bayan|mrs|ms|^f$)/.test(t))||(p.g!='K'&&/(erkek|male|bay$|^mr$|^m$|mr\b)/.test(t)&&!/female/.test(t))){s.selectedIndex=i;s.dispatchEvent(new Event('change',{bubbles:true}));n++;break;}}}});
var MR=[null,/veget|vejet|vgml|avml/,/vegan|vgml/,/halal|helal|moml/,/gluten|glutensiz|gfml/,/(no meal|istemiyorum|yok)/][p.meal];
var SR=[null,/(window|cam)/,/(aisle|koridor)/,/(front|[oö]n)/,/(exit|[cç][iı]k[iı][sş])/][p.seat];
document.querySelectorAll('select').forEach(function(s){var k=((s.name||'')+' '+(s.id||'')).toLowerCase();var re=null;
 if(MR&&/meal|yemek|food/.test(k))re=MR;else if(SR&&/seat|koltuk/.test(k))re=SR;if(!re)return;
 for(var i=0;i<s.options.length;i++){if(re.test(s.options[i].text.toLowerCase())){s.selectedIndex=i;s.dispatchEvent(new Event('change',{bubbles:true}));n++;break;}}});
return n;})(${o})"""
    }

    fun promoJs(code: String): String = """(function(c){var n=0;document.querySelectorAll('input').forEach(function(el){var k=((el.name||'')+' '+(el.id||'')+' '+(el.placeholder||'')+' '+(el.getAttribute('aria-label')||'')).toLowerCase();
if(/promo|kupon|coupon|kampanya|voucher|discount|indirim|code|kod/.test(k)&&!/(post|zip|posta|country|phone)/.test(k)){try{Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(el,c);}catch(e){el.value=c;}
el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));n++;}});return n;})(${JSONObject.quote(code)})"""

    const val DARK_CSS = """(function(){if(document.getElementById('rota-dark'))return;var s=document.createElement('style');s.id='rota-dark';
s.textContent='html{filter:invert(1) hue-rotate(180deg)!important;background:#fff!important}img,video,picture,svg image,[style*="background-image"]{filter:invert(1) hue-rotate(180deg)!important}';document.documentElement.appendChild(s);})()"""
}

fun copy(ctx: Context, s: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("rota", s))
    Toast.makeText(ctx, "Kopyalandı", Toast.LENGTH_SHORT).show()
}

fun openExternal(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun accountFor(url: String): Account? {
    val h = runCatching { Uri.parse(url).host ?: "" }.getOrDefault("").removePrefix("www.").removePrefix("web.")
    return Store.accounts.firstOrNull { a ->
        val ah = runCatching { Uri.parse(a.url).host ?: "" }.getOrDefault("").removePrefix("www.").removePrefix("web.")
        ah.isNotEmpty() && (h.endsWith(ah) || ah.endsWith(h) || h.substringAfter('.') == ah.substringAfter('.'))
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebScreen(url: String, title: String) {
    val ctx = LocalContext.current
    var wv by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var cur by remember { mutableStateOf(url) }
    var pageTitle by remember { mutableStateOf(title) }
    var menu by remember { mutableStateOf(false) }
    var paxPick by remember { mutableStateOf(false) }
    var codePick by remember { mutableStateOf(false) }
    var dark by remember { mutableStateOf(false) }
    var payPick by remember { mutableStateOf(false) }

    BackHandler { val w = wv; if (w != null && w.canGoBack()) w.goBack() else Nav.back() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(pageTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(Uri.parse(cur).host ?: "", maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    navigationIcon = { IconButton(onClick = { Nav.back() }) { Icon(Icons.Filled.Close, "Kapat") } },
                    actions = {
                        IconButton(onClick = { paxPick = true }) { Icon(Icons.Filled.PersonAdd, "Yolcu doldur") }
                        IconButton(onClick = { codePick = true }) { Icon(Icons.Filled.LocalOffer, "Kod") }
                        IconButton(onClick = { payPick = true }) { Icon(Icons.Filled.CreditCard, "Kartla doldur") }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Yenile") }, { menu = false; wv?.reload() }, leadingIcon = { Icon(Icons.Filled.Refresh, null) })
                            DropdownMenuItem({ Text(if (dark) "Koyu modu kapat" else "Sayfayı koyulaştır") }, {
                                menu = false; dark = !dark
                                if (dark) wv?.evaluateJavascript(Fill.DARK_CSS, null) else wv?.evaluateJavascript("(function(){var s=document.getElementById('rota-dark');if(s)s.remove();})()", null)
                            }, leadingIcon = { Icon(Icons.Filled.DarkMode, null) })
                            DropdownMenuItem({ Text("Bağlantıyı kopyala") }, { menu = false; copy(ctx, cur) }, leadingIcon = { Icon(Icons.Filled.Link, null) })
                            DropdownMenuItem({ Text("Tarayıcıda aç") }, { menu = false; openExternal(ctx, cur) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) })
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
                AnimatedVisibility(progress in 1..99) { LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth()) }
            }
        }
        ,
        bottomBar = {
            val st = Store.settings
            val prefs = listOfNotNull(
                if (st.seat > 0) Icons.Filled.EventSeat to SEATS[st.seat] else null,
                if (st.meal > 0) Icons.Filled.Restaurant to MEALS[st.meal] else null,
                Icons.Filled.Luggage to BAGS[st.bag],
                if (st.busSeat > 0) Icons.Filled.AirlineSeatReclineNormal to BUS_SEATS[st.busSeat] else null
            )
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, androidx.compose.ui.Alignment.CenterHorizontally)) {
                prefs.forEach { (ic, t) -> AssistChip({}, { Text(t, maxLines = 1) }, leadingIcon = { Icon(ic, null, Modifier.size(14.dp)) }) }
            }
        }
    ) { pad ->
        AndroidView(
            modifier = Modifier.padding(pad).fillMaxSize(),
            factory = { c ->
                WebView(c).apply {
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.setSupportMultipleWindows(false)
                    settings.userAgentString = WebEngine.UA
                    setBackgroundColor(android.graphics.Color.BLACK)
                    if (android.os.Build.VERSION.SDK_INT >= 33) settings.setAlgorithmicDarkeningAllowed(true)
                    else if (android.os.Build.VERSION.SDK_INT >= 29) { @Suppress("DEPRECATION") settings.setForceDark(android.webkit.WebSettings.FORCE_DARK_ON) }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val u = request.url.toString()
                            if (u.startsWith("http")) return false
                            openExternal(c, u); return true
                        }
                        override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) { cur = u }
                        override fun onPageFinished(view: WebView, u: String) {
                            cur = u; CookieManager.getInstance().flush()
                            if (dark) view.evaluateJavascript(Fill.DARK_CSS, null)
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, p: Int) { progress = p }
                        override fun onReceivedTitle(view: WebView, t: String?) { if (!t.isNullOrBlank()) pageTitle = t }
                    }
                    loadUrl(url)
                    wv = this
                }
            },
            onRelease = { it.stopLoading(); it.destroy() }
        )
    }

    if (paxPick) {
        val list = Store.passengers
        AlertDialog(
            onDismissRequest = { paxPick = false },
            icon = { Icon(Icons.Filled.PersonAdd, null) },
            title = { Text("Yolcu bilgilerini doldur") },
            text = {
                Column {
                    if (list.isEmpty()) Text("Kayıtlı yolcu yok. Hesap → Yolcular'dan ekle.")
                    list.forEach { p ->
                        RowItem(if (p.gender == "K") Icons.Filled.Female else Icons.Filled.Male, "${p.first} ${p.last}",
                            listOfNotNull(if (p.isDefault) "Varsayılan" else null, if (p.student) "Öğrenci" else null, p.passport.ifEmpty { null }?.let { "Pasaport" }).joinToString(" · "),
                            onClick = {
                                paxPick = false
                                wv?.evaluateJavascript(Fill.js(p)) { r -> Toast.makeText(ctx, "${r ?: 0} alan dolduruldu", Toast.LENGTH_SHORT).show() }
                            })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { paxPick = false }) { Text("Kapat") } }
        )
    }
    if (payPick) PayFillDialog(onFill = { js ->
        wv?.evaluateJavascript(js) { r ->
            val o = runCatching { org.json.JSONObject(org.json.JSONTokener(r).nextValue() as String) }.getOrNull()
            val n = o?.optInt("n") ?: 0; val f = o?.optInt("f") ?: 0
            Toast.makeText(ctx, if (n > 0) "$n kart alanı dolduruldu" else if (f > 0) "Kart alanları bankanın güvenli çerçevesinde; elle girmen gerekiyor" else "Bu sayfada kart alanı bulunamadı", Toast.LENGTH_LONG).show()
        }
    }) { payPick = false }
    if (codePick) {
        val acc = accountFor(cur)
        val codes = Store.accounts.flatMap { a -> a.codes.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { a to it } }
            .sortedBy { if (it.first.id == acc?.id) 0 else 1 }
        var manual by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { codePick = false },
            icon = { Icon(Icons.Filled.LocalOffer, null) },
            title = { Text("Promosyon / öğrenci kodu") },
            text = {
                Column {
                    if (acc != null) Text("${acc.name}" + if (acc.student) " · öğrenci hesabı" else "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    codes.forEach { (a, c) ->
                        RowItem(Icons.Filled.ConfirmationNumber, c, a.name, onClick = {
                            codePick = false; copy(ctx, c)
                            wv?.evaluateJavascript(Fill.promoJs(c), null)
                        })
                    }
                    Field(manual, "Kod yaz", Icons.Filled.Edit) { manual = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    codePick = false
                    if (manual.isNotBlank()) { copy(ctx, manual.trim()); wv?.evaluateJavascript(Fill.promoJs(manual.trim()), null) }
                }) { Text("Uygula") }
            }
        )
    }
}
