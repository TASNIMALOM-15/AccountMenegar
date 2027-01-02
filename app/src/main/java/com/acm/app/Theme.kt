package com.acm.app

import com.acm.app.perfectui.LocalIsDark
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class Prefs private constructor(c: Context) {
    private val sp = c.getSharedPreferences("accora", Context.MODE_PRIVATE)
    var mode by mutableIntStateOf(sp.getInt("mode", 0)); private set
    var accent by mutableIntStateOf(sp.getInt("accent", 0)); private set
    var font by mutableIntStateOf(sp.getInt("font", 0)); private set
    var lock by mutableStateOf(sp.getBoolean("lock", false)); private set
    var secure by mutableStateOf(sp.getBoolean("secure", false)); private set
    var startAdd by mutableStateOf(sp.getBoolean("startAdd", false)); private set
    var compact by mutableStateOf(sp.getBoolean("compact", false)); private set
    fun putCompact(v: Boolean) { compact = v; sp.edit().putBoolean("compact", v).apply() }
    var keepAfterAdd by mutableStateOf(sp.getBoolean("keepAfterAdd", false)); private set
    fun putKeepAfterAdd(v: Boolean) { keepAfterAdd = v; sp.edit().putBoolean("keepAfterAdd", v).apply() }
    var fieldsReady by mutableStateOf(sp.getBoolean("fieldsReady", false)); private set
    fun putFieldsReady() { fieldsReady = true; sp.edit().putBoolean("fieldsReady", true).apply() }
    var dueAlerts by mutableStateOf(sp.getBoolean("dueAlerts", false)); private set
    fun putDueAlerts(v: Boolean) { dueAlerts = v; sp.edit().putBoolean("dueAlerts", v).apply() }
    var lastExport by mutableLongStateOf(sp.getLong("lastExport", 0L)); private set
    fun putLastExport(v: Long) { lastExport = v; sp.edit().putLong("lastExport", v).apply() }
    var quickAuto by mutableStateOf(sp.getBoolean("quickAuto", true)); private set
    val quick = mutableStateListOf<Long>().apply { addAll((sp.getString("quick", "") ?: "").split(",").mapNotNull { it.toLongOrNull() }) }
    val icons = mutableStateMapOf<Long, String>().apply {
        (sp.getString("icons", "") ?: "").split(";").forEach { e ->
            val q = e.split(":"); if (q.size == 2) q[0].toLongOrNull()?.let { put(it, q[1]) }
        }
    }
    var reviewMonths by mutableIntStateOf(sp.getInt("reviewMonths", 0)); private set
    var backupFreq by mutableIntStateOf(sp.getInt("backupFreq", 0)); private set
    var backupUri by mutableStateOf(sp.getString("backupUri", "") ?: ""); private set
    var lastBackup by mutableLongStateOf(sp.getLong("lastBackup", 0L)); private set
    var lastNotify by mutableLongStateOf(sp.getLong("lastNotify", 0L)); private set
    fun putReviewMonths(v: Int) { reviewMonths = v; sp.edit().putInt("reviewMonths", v).apply() }
    fun putBackupFreq(v: Int) { backupFreq = v; sp.edit().putInt("backupFreq", v).apply() }
    fun putBackupUri(v: String) { backupUri = v; sp.edit().putString("backupUri", v).apply() }
    fun putLastBackup(v: Long) { lastBackup = v; sp.edit().putLong("lastBackup", v).apply() }
    fun putLastNotify(v: Long) { lastNotify = v; sp.edit().putLong("lastNotify", v).apply() }
    fun putQuickAuto(v: Boolean) { quickAuto = v; sp.edit().putBoolean("quickAuto", v).apply() }
    fun putQuick(l: List<Long>) { quick.clear(); quick.addAll(l); sp.edit().putString("quick", l.joinToString(",")).apply() }
    fun putIcon(id: Long, key: String?) {
        if (key == null) icons.remove(id) else icons[id] = key
        sp.edit().putString("icons", icons.entries.joinToString(";") { "${it.key}:${it.value}" }).apply()
    }
    fun putMode(v: Int) { mode = v; sp.edit().putInt("mode", v).apply() }
    fun putAccent(v: Int) { accent = v; sp.edit().putInt("accent", v).apply() }
    fun putFont(v: Int) { font = v; sp.edit().putInt("font", v).apply() }
    fun putLock(v: Boolean) { lock = v; sp.edit().putBoolean("lock", v).apply() }
    fun putSecure(v: Boolean) { secure = v; sp.edit().putBoolean("secure", v).apply() }
    fun putStartAdd(v: Boolean) { startAdd = v; sp.edit().putBoolean("startAdd", v).apply() }
    companion object {
        @Volatile private var inst: Prefs? = null
        fun get(c: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(c.applicationContext).also { inst = it } }
    }
}

class Accent(val name: String, val seed: Color, val tint: Color)

val ACCENTS = listOf(
    Accent("Slate", Color(0xFF3B4F60), Color(0xFF6C95D0)),
    Accent("Blue", Color(0xFF2F5FA8), Color(0xFF4F8FE8)),
    Accent("Teal", Color(0xFF1F6F6B), Color(0xFF3FB5AE)),
    Accent("Green", Color(0xFF2F6B3B), Color(0xFF5DB56F)),
    Accent("Purple", Color(0xFF5B4B8A), Color(0xFF9275D6)),
    Accent("Rose", Color(0xFF9B3A55), Color(0xFFE0708C)),
    Accent("Amber", Color(0xFF8A5A12), Color(0xFFE0A234)),
    Accent("Indigo", Color(0xFF3730A3), Color(0xFF7C7CF5)),
    Accent("Gold", Color(0xFF6F5211), Color(0xFFD4AF37)),
    Accent("Emerald", Color(0xFF046C4E), Color(0xFF34D399)),
    Accent("Ocean", Color(0xFF075985), Color(0xFF38BDF8)),
    Accent("Crimson", Color(0xFF991B1B), Color(0xFFF87171)),
)
val FONTS = listOf("Default" to FontFamily.Default, "Serif" to FontFamily.Serif, "Mono" to FontFamily.Monospace)

private val Ink = Color(0xFF1F2A37)

fun mainColor(a: Accent, dark: Boolean): Color = if (dark) lerp(a.tint, Color.White, .35f) else a.seed

private fun scheme(a: Accent, dark: Boolean, black: Boolean): ColorScheme {
    val w = Color.White; val k = Color.Black
    val base = if (black) Color.Black else if (dark) Color(0xFF0D0D0F) else Color(0xFFF2F3F5)
    val card = if (dark) Color(0xFF1C1C1F) else Color.White
    val chip = if (dark) Color(0xFF2C2C30) else Color(0xFFE9EBEE)
    val main = mainColor(a, dark)
    val box = if (dark) lerp(a.seed, k, .35f) else lerp(a.tint, w, .82f)
    val onBox = if (dark) lerp(a.tint, w, .8f) else a.seed
    val text = if (dark) Color(0xFFECEFF4) else Color(0xFF111418)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = main, onPrimary = if (dark) lerp(a.seed, k, .7f) else w,
        primaryContainer = box, onPrimaryContainer = onBox,
        secondary = main, secondaryContainer = box, onSecondaryContainer = onBox,
        background = base, onBackground = text, surface = base, onSurface = text,
        surfaceVariant = chip, onSurfaceVariant = if (dark) Color(0xFFB4BAC6) else Color(0xFF4A505C),
        outline = lerp(a.tint, base, .4f), outlineVariant = if (dark) Color(0x33FFFFFF) else Color(0x22000000),
        surfaceContainerLowest = card, surfaceContainerLow = card, surfaceContainer = card,
        surfaceContainerHigh = card, surfaceContainerHighest = chip)
}

private fun Typography.withFont(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f), headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f), bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f))

@Composable
fun AccoraTheme(dark: Boolean, accent: Int, font: Int, black: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = scheme(ACCENTS[accent.coerceIn(0, ACCENTS.lastIndex)], dark, black && dark),
        typography = Typography().withFont(FONTS[font.coerceIn(0, FONTS.lastIndex)].second).let {
            it.copy(titleLarge = it.titleLarge.copy(fontWeight = FontWeight.Bold), titleMedium = it.titleMedium.copy(fontWeight = FontWeight.SemiBold)) },
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(20.dp))) {
        CompositionLocalProvider(LocalIsDark provides dark, content = content)
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(Modifier.fillMaxSize().systemBarsPadding(), Arrangement.Center, Alignment.CenterHorizontally) {
        AccoraLogo(72.dp)
        Text("Accora", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Button(onUnlock) { Text("Unlock") }
    }
}
