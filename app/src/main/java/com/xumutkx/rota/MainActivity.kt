@file:OptIn(ExperimentalMaterial3Api::class)

package com.xumutkx.rota

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed class Screen {
    data class Results(val q: Query) : Screen()
    data class Web(val url: String, val title: String) : Screen()
    data object Passengers : Screen()
    data object Tickets : Screen()
    data object Alarms : Screen()
    data object Accounts : Screen()
    data object SettingsS : Screen()
    data object SourcesS : Screen()
    data object All : Screen()
}

object Nav {
    val stack = mutableStateListOf<Screen>()
    var tab by mutableIntStateOf(0)
    var pending by mutableStateOf<Query?>(null)
    fun go(s: Screen) { stack.add(s) }
    fun back(): Boolean { if (stack.isEmpty()) return false; stack.removeAt(stack.lastIndex); return true }
    fun web(url: String, title: String) { go(Screen.Web(url, title)) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && Store.alarms.isNotEmpty())
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (intent?.hasExtra("alarm") == true) Nav.stack.add(Screen.Alarms)
        setContent { RotaTheme { Root() } }
        WebEngine.host = java.lang.ref.WeakReference(window.decorView as android.view.ViewGroup)
    }

    override fun onPause() { super.onPause(); Store.save() }
}

fun accentOn(c: Color) = if (c.luminance() > 0.5f) Color.Black else Color.White

@Composable
fun RotaTheme(content: @Composable () -> Unit) {
    val s = Store.settings
    val sys = isSystemInDarkTheme()
    val dark = when (s.theme) { 0, 1 -> true; 2 -> false; else -> sys }
    val amoled = s.theme == 0 || (s.theme == 3 && sys)
    val ctx = LocalContext.current
    var acc = Color(s.accent)
    val scheme = if (s.dynamic && Build.VERSION.SDK_INT >= 31) {
        val d = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        if (amoled) d.copy(background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black) else d
    } else if (dark) {
        val bg = if (amoled) Color.Black else Color(0xFF121212)
        val c1 = if (amoled) Color(0xFF0C0C0C) else Color(0xFF1B1B1B)
        val c2 = if (amoled) Color(0xFF141414) else Color(0xFF232323)
        val c3 = if (amoled) Color(0xFF1C1C1C) else Color(0xFF2B2B2B)
        darkColorScheme(
            primary = acc, onPrimary = accentOn(acc),
            primaryContainer = acc.copy(alpha = 0.22f).compositeOver(bg), onPrimaryContainer = acc,
            secondary = acc, onSecondary = accentOn(acc),
            secondaryContainer = acc.copy(alpha = 0.16f).compositeOver(bg), onSecondaryContainer = acc,
            tertiary = acc, background = bg, onBackground = Color(0xFFEDEDED), surface = bg, onSurface = Color(0xFFEDEDED),
            surfaceVariant = c2, onSurfaceVariant = Color(0xFF9E9E9E), outline = Color(0xFF3A3A3A), outlineVariant = Color(0xFF242424),
            surfaceContainerLowest = bg, surfaceContainerLow = c1, surfaceContainer = c1, surfaceContainerHigh = c2, surfaceContainerHighest = c3,
            surfaceTint = Color.Transparent, inverseSurface = Color(0xFFEDEDED), inverseOnSurface = Color.Black
        )
    } else {
        if (acc.luminance() > 0.8f) acc = Color(0xFF111111)
        lightColorScheme(
            primary = acc, onPrimary = accentOn(acc), primaryContainer = acc.copy(alpha = 0.14f).compositeOver(Color.White), onPrimaryContainer = acc,
            secondary = acc, secondaryContainer = acc.copy(alpha = 0.12f).compositeOver(Color.White), onSecondaryContainer = acc,
            background = Color(0xFFFAFAFA), surface = Color(0xFFFAFAFA), surfaceContainerLow = Color(0xFFF3F3F3), surfaceContainer = Color(0xFFF0F0F0),
            surfaceContainerHigh = Color(0xFFEAEAEA), surfaceContainerHighest = Color(0xFFE2E2E2), surfaceTint = Color.Transparent
        )
    }
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}

val GOOD = Color(0xFF5BD68A)
val BAD = Color(0xFFFF6B6B)

@Composable
fun Root() {
    val top = Nav.stack.lastOrNull()
    BackHandler(enabled = Nav.stack.isNotEmpty()) { Nav.back() }
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { AlarmJob.schedule(ctx) }
    UpdateDialogs()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                if (Store.settings.anim) (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 6 }) togetherWith fadeOut(tween(160))
                else fadeIn(snap()) togetherWith fadeOut(snap())
            },
            label = "nav"
        ) { s ->
            when (s) {
                null -> Tabs()
                is Screen.Results -> ResultsScreen(s.q)
                is Screen.Web -> WebScreen(s.url, s.title)
                Screen.Passengers -> PassengersScreen()
                Screen.Tickets -> TicketsScreen()
                Screen.Alarms -> AlarmsScreen()
                Screen.Accounts -> AccountsScreen()
                Screen.SettingsS -> SettingsScreen()
                Screen.SourcesS -> SourcesScreen()
                Screen.All -> AllScreen()
            }
        }
    }
}


data class TabDef(val label: String, val on: ImageVector, val off: ImageVector)

val TABS = listOf(
    TabDef("Uçak", Icons.Filled.Flight, Icons.Outlined.Flight),
    TabDef("Otobüs", Icons.Filled.DirectionsBus, Icons.Outlined.DirectionsBus),
    TabDef("Otel", Icons.Filled.Hotel, Icons.Outlined.Hotel),
    TabDef("Hesap", Icons.Filled.Person, Icons.Outlined.Person)
)

@Composable
fun Tabs() {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
                TABS.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = Nav.tab == i, onClick = { Nav.tab = i },
                        icon = { Icon(if (Nav.tab == i) t.on else t.off, null) },
                        label = { Text(t.label, fontWeight = if (Nav.tab == i) FontWeight.SemiBold else FontWeight.Normal) }
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            AnimatedContent(Nav.tab, transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                if (Store.settings.anim) (fadeIn(tween(200)) + slideInHorizontally(tween(240)) { dir * it / 8 }) togetherWith fadeOut(tween(120))
                else fadeIn(snap()) togetherWith fadeOut(snap())
            }, label = "tab") { t ->
                when (t) {
                    0 -> SearchScreen(Mode.FLIGHT)
                    1 -> SearchScreen(Mode.BUS)
                    2 -> SearchScreen(Mode.HOTEL)
                    else -> AccountScreen()
                }
            }
        }
    }
}

// ---------------------------------------------------------------- shared UI

@Composable
fun Logo(size: Int = 28) {
    val c = MaterialTheme.colorScheme.onBackground
    androidx.compose.foundation.Canvas(Modifier.size(size.dp)) {
        val w = this.size.width; val k = w / 48f
        val cx = 24f * k; val cy = 27f * k
        for (a in listOf(210.0, 240.0, 270.0, 300.0, 330.0)) {
            val r = Math.toRadians(a)
            drawLine(c, Offset(cx + (7 * k * Math.cos(r)).toFloat(), cy + (7 * k * Math.sin(r)).toFloat()),
                Offset(cx + (13 * k * Math.cos(r)).toFloat(), cy + (13 * k * Math.sin(r)).toFloat()), strokeWidth = 3f * k, cap = StrokeCap.Round)
        }
        val p = Path().apply { moveTo(9 * k, 34 * k); quadraticBezierTo(24 * k, 26 * k, 39 * k, 34 * k); quadraticBezierTo(24 * k, 30.5f * k, 9 * k, 34 * k); close() }
        drawPath(p, c)
    }
}

@Composable
fun TopTitle(title: String, back: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) {
    CenterAlignedTopAppBar(
        title = { Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { if (back) IconButton(onClick = { Nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
        actions = actions,
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}

@Composable
fun Card2(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(16.dp)
    Column(m, content = content)
}

@Composable
fun RowItem(icon: ImageVector, title: String, sub: String = "", trailing: @Composable (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing() else if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SectionLabel(t: String) {
    Text(t.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 8.dp, top = 18.dp, bottom = 6.dp))
}

@Composable
fun Empty(icon: ImageVector, text: String) {
    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun Field(value: String, label: String, icon: ImageVector? = null, modifier: Modifier = Modifier, kb: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        leadingIcon = if (icon != null) { { Icon(icon, null) } } else null,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = kb),
        shape = RoundedCornerShape(16.dp), modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
fun Toggle(icon: ImageVector, title: String, sub: String = "", checked: Boolean, onChange: (Boolean) -> Unit) {
    RowItem(icon, title, sub, trailing = { Switch(checked, onChange) }, onClick = { onChange(!checked) })
}
