@file:OptIn(ExperimentalMaterial3Api::class)

package com.xumutkx.rota

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Cihaz içi şifreli kasa (Android Keystore, AES-GCM). Kart numarası şifreli tutulur, CVV hiç saklanmaz. */
object Vault {
    private const val ALIAS = "rota_vault"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return kg.generateKey()
    }
    fun enc(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(s.toByteArray()), Base64.NO_WRAP)
    }
    fun dec(s: String): String? = runCatching {
        val (iv, data) = s.split(':')
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(data, Base64.NO_WRAP)))
    }.getOrNull()
}

data class PayCard(val id: Long = System.currentTimeMillis(), val label: String = "", val holder: String = "", val numEnc: String = "", val last4: String = "", val exp: String = "") {
    fun json() = JSONObject().put("id", id).put("l", label).put("h", holder).put("n", numEnc).put("4", last4).put("e", exp)
    val brand get() = when { last4.isEmpty() -> ""; else -> "" }
    companion object { fun of(o: JSONObject) = PayCard(o.optLong("id"), o.optString("l"), o.optString("h"), o.optString("n"), o.optString("4"), o.optString("e")) }
}

object Cards {
    val list = mutableStateListOf<PayCard>()
    private var ready = false
    fun init(ctx: android.content.Context) {
        if (ready) return; ready = true
        val a = runCatching { JSONArray(ctx.getSharedPreferences("rota", 0).getString("cards", "[]")) }.getOrDefault(JSONArray())
        for (i in 0 until a.length()) list.add(PayCard.of(a.getJSONObject(i)))
    }
    fun save(ctx: android.content.Context) {
        ctx.getSharedPreferences("rota", 0).edit().putString("cards", JSONArray().apply { list.forEach { put(it.json()) } }.toString()).apply()
    }
    fun luhn(n: String): Boolean {
        val d = n.filter { it.isDigit() }; if (d.length !in 13..19) return false
        var sum = 0; var alt = false
        for (i in d.indices.reversed()) { var x = d[i] - '0'; if (alt) { x *= 2; if (x > 9) x -= 9 }; sum += x; alt = !alt }
        return sum % 10 == 0
    }
    fun brand(n: String) = when { n.startsWith("4") -> "Visa"; n.take(2).toIntOrNull() in 51..55 || n.take(4).toIntOrNull() in 2221..2720 -> "Mastercard"; n.startsWith("9792") -> "Troy"; n.startsWith("34") || n.startsWith("37") -> "Amex"; else -> "Kart" }

    /** Ödeme sayfasındaki kart alanlarını doldurur (yalnızca sayfanın kendi alanları; banka iframe'leri hariç). */
    fun fillJs(num: String, holder: String, exp: String, cvv: String): String {
        val mm = exp.substringBefore('/').padStart(2, '0'); val yy = exp.substringAfter('/').takeLast(2)
        val o = JSONObject().put("num", num).put("name", holder).put("mm", mm).put("yy", yy).put("cvv", cvv)
        return """(function(c){function set(el,v){try{Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(el,v);}catch(e){el.value=v;}
['input','change','blur'].forEach(function(t){el.dispatchEvent(new Event(t,{bubbles:true}));});return true;}
var n=0;document.querySelectorAll('input').forEach(function(el){if(el.type=='hidden'||el.type=='checkbox'||el.type=='radio')return;
var k=((el.name||'')+' '+(el.id||'')+' '+(el.placeholder||'')+' '+(el.getAttribute('autocomplete')||'')+' '+(el.getAttribute('aria-label')||'')+' '+(el.getAttribute('data-testid')||'')).toLowerCase();
var v=null;
if(/cc-number|cardnumber|card.?num|card.?no|kart.?no|kart.?num|pan(\W|$)/.test(k))v=c.num;
else if(/cc-csc|cvv|cvc|cvn|güvenlik kod|security.?code/.test(k))v=c.cvv;
else if(/cc-exp-month|exp.?month|expiry.?month|son.?kullanma.?ay|(^|\W)ay(\W|$)|month/.test(k))v=c.mm;
else if(/cc-exp-year|exp.?year|expiry.?year|son.?kullanma.?y[iı]l|y[iı]l|year/.test(k))v=(el.maxLength==4?'20'+c.yy:c.yy);
else if(/cc-exp|expir|son.?kullanma|valid|mm.?yy|aa.?yy/.test(k))v=c.mm+'/'+c.yy;
else if(/cc-name|card.?holder|kart.?sahib|name.?on.?card|holder|kart üzerindeki/.test(k))v=c.name;
if(v&&set(el,v))n++;});
document.querySelectorAll('select').forEach(function(s){var k=((s.name||'')+' '+(s.id||'')).toLowerCase();var want=null;
if(/month|(^|\W)ay|exp.?m/.test(k))want=[c.mm,String(parseInt(c.mm,10))];else if(/year|y[iı]l|exp.?y/.test(k))want=[c.yy,'20'+c.yy];if(!want)return;
for(var i=0;i<s.options.length;i++){var t=(s.options[i].value+' '+s.options[i].text).trim();if(want.some(function(w){return s.options[i].value==w||s.options[i].text.trim()==w;})){s.selectedIndex=i;s.dispatchEvent(new Event('change',{bubbles:true}));n++;break;}}});
var fr=document.querySelectorAll('iframe').length;return JSON.stringify({n:n,f:fr});})($o)"""
    }
}

@Composable
fun CardsSection() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { Cards.init(ctx) }
    var add by remember { mutableStateOf(false) }
    Card2 {
        Cards.list.forEach { c ->
            RowItem(Icons.Filled.CreditCard, (c.label.ifEmpty { "Kart" }) + " •••• ${c.last4}", "${c.holder} · ${c.exp}", trailing = {
                IconButton(onClick = { Cards.list.remove(c); Cards.save(ctx) }) { Icon(Icons.Filled.DeleteOutline, "Sil") }
            })
        }
        RowItem(Icons.Filled.Add, "Kart ekle", "Şifreli olarak sadece bu cihazda saklanır, CVV saklanmaz", onClick = { add = true })
    }
    if (add) {
        var num by remember { mutableStateOf("") }
        var holder by remember { mutableStateOf(Store.defaultPax()?.let { "${it.first} ${it.last}".uppercase() } ?: "") }
        var exp by remember { mutableStateOf("") }
        var label by remember { mutableStateOf("") }
        val digits = num.filter { it.isDigit() }
        val ok = Cards.luhn(digits) && Regex("^(0[1-9]|1[0-2])/\\d{2}$").matches(exp) && holder.isNotBlank()
        AlertDialog(
            onDismissRequest = { add = false },
            icon = { Icon(Icons.Filled.CreditCard, null) },
            title = { Text("Kart ekle") },
            text = {
                Column {
                    Field(num, "Kart numarası", Icons.Outlined.CreditCard, kb = KeyboardType.Number) { v -> num = v.filter { it.isDigit() }.take(19).chunked(4).joinToString(" ") }
                    if (digits.length >= 13 && !Cards.luhn(digits)) Text("Numara geçersiz görünüyor", color = BAD, style = MaterialTheme.typography.bodySmall)
                    Field(holder, "Kart üzerindeki ad", Icons.Outlined.Person) { holder = it.uppercase() }
                    Field(exp, "Son kullanma (AA/YY)", Icons.Outlined.Event, kb = KeyboardType.Number) { v ->
                        val d = v.filter { it.isDigit() }.take(4); exp = if (d.length > 2) d.take(2) + "/" + d.drop(2) else d
                    }
                    Field(label, "Etiket (isteğe bağlı)", Icons.Outlined.Label) { label = it }
                }
            },
            confirmButton = {
                Button(enabled = ok, onClick = {
                    Cards.list.add(PayCard(label = label.ifBlank { Cards.brand(digits) }, holder = holder.trim(), numEnc = Vault.enc(digits), last4 = digits.takeLast(4), exp = exp))
                    Cards.save(ctx); add = false
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { add = false }) { Text("Vazgeç") } }
        )
    }
}

/** Ödeme sayfasında: kart seç + CVV gir → alanları doldur. */
@Composable
fun PayFillDialog(onFill: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { Cards.init(ctx) }
    var sel by remember { mutableStateOf<PayCard?>(null) }
    var cvv by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.CreditCard, null) },
        title = { Text("Kartla doldur") },
        text = {
            Column {
                if (Cards.list.isEmpty()) Text("Kayıtlı kart yok. Hesap → Kartlarım'dan ekle.")
                Cards.list.forEach { c ->
                    RowItem(if (sel == c) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked, "${c.label} •••• ${c.last4}", c.exp, onClick = { sel = c })
                }
                if (sel != null) OutlinedTextField(cvv, { v -> cvv = v.filter { it.isDigit() }.take(4) }, label = { Text("CVV") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(16.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
                Text("Ödeme butonuna sen basarsın; 3D Secure onayı bankanın ekranında gelir.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            Button(enabled = sel != null && cvv.length >= 3, onClick = {
                val c = sel!!; val num = Vault.dec(c.numEnc)
                if (num != null) onFill(Cards.fillJs(num, c.holder, c.exp, cvv))
                onDismiss()
            }) { Text("Doldur") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}
