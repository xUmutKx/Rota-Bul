package com.xumutkx.rota

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Release(val tag: String, val code: Int, val notes: String, val apk: String)

object Updater {
    const val REPO = "xUmutKx/Rota-Bul"
    var latest by mutableStateOf<Release?>(null)
    var progress by mutableFloatStateOf(-1f)
    var showNew by mutableStateOf(false)

    fun versionName(ctx: Context): String = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
    fun versionCode(ctx: Context): Long = runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }.getOrDefault(0)

    suspend fun check(ctx: Context): Release? {
        val body = Http.get("https://api.github.com/repos/$REPO/releases/latest") ?: return null
        return runCatching {
            val o = JSONObject(body)
            val tag = o.getString("tag_name")
            val code = Regex("(\\d+)$").find(tag.substringBefore('-').let { if (tag.contains('-')) tag.substringAfterLast('-') else it })?.value?.toInt() ?: 0
            val a = o.getJSONArray("assets"); var url = ""
            for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (x.optString("name").endsWith(".apk")) url = x.getString("browser_download_url") }
            Release(tag, code, o.optString("body"), url)
        }.getOrNull()?.also { r -> latest = if (r.code > versionCode(ctx) && r.apk.isNotEmpty()) r else null }
    }

    suspend fun install(ctx: Context, r: Release) {
        val f = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(ctx.cacheDir, "upd").apply { mkdirs() }
                val out = File(dir, "RotaBul.apk")
                var url = r.apk; var c: HttpURLConnection
                var hops = 0
                while (true) {
                    c = URL(url).openConnection() as HttpURLConnection
                    c.instanceFollowRedirects = false; c.connectTimeout = 15000; c.readTimeout = 30000
                    if (c.responseCode in 301..308 && hops++ < 5) { url = c.getHeaderField("Location"); c.disconnect(); continue }
                    break
                }
                val total = c.contentLengthLong.toFloat()
                c.inputStream.use { i -> out.outputStream().use { o ->
                    val buf = ByteArray(16384); var n: Int; var done = 0L
                    while (i.read(buf).also { n = it } > 0) { o.write(buf, 0, n); done += n; if (total > 0) progress = done / total }
                } }
                out
            }.getOrNull()
        }
        progress = -1f
        if (f == null) return
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** First launch after an update → show "Yenilikler". */
    fun markSeen(ctx: Context): Boolean {
        val sp = ctx.getSharedPreferences("rota", 0)
        val cur = versionCode(ctx); val last = sp.getLong("seenCode", 0)
        sp.edit().putLong("seenCode", cur).apply()
        return last in 1 until cur
    }
}

@Composable
fun UpdateDialogs() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val updated = Updater.markSeen(ctx)
        val r = Updater.check(ctx)
        if (updated) {
            val b = Http.get("https://api.github.com/repos/${Updater.REPO}/releases/tags/v${Updater.versionName(ctx)}")
            notes = runCatching { JSONObject(b ?: "{}").optString("body") }.getOrDefault("").ifEmpty { r?.notes ?: "" }
            Updater.showNew = true
        }
    }
    val r = Updater.latest
    if (r != null) {
        AlertDialog(
            onDismissRequest = { Updater.latest = null },
            icon = { Icon(Icons.Filled.NewReleases, null) },
            title = { Text("Güncelleme: ${r.tag}") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("Yüklü: v${Updater.versionName(ctx)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp)); Text(r.notes)
                    if (Updater.progress >= 0) LinearProgressIndicator(progress = { Updater.progress }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                }
            },
            confirmButton = { Button(onClick = { scope.launch { Updater.install(ctx, r) } }, enabled = Updater.progress < 0) { Text("İndir ve kur") } },
            dismissButton = { TextButton(onClick = { Updater.latest = null }) { Text("Sonra") } }
        )
    } else if (Updater.showNew) {
        AlertDialog(
            onDismissRequest = { Updater.showNew = false },
            icon = { Icon(Icons.Filled.NewReleases, null) },
            title = { Text("Yenilikler · v${Updater.versionName(ctx)}") },
            text = { Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) { Text(notes.ifEmpty { "Güncellendi." }) } },
            confirmButton = { Button(onClick = { Updater.showNew = false }) { Text("Tamam") } }
        )
    }
}
