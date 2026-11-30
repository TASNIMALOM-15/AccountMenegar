package com.acm.app

import android.content.Context
import androidx.compose.foundation.layout.*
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

    private var modeState by mutableIntStateOf(sp.getInt("mode", 0))
    val mode: Int get() = modeState

    private var accentState by mutableIntStateOf(sp.getInt("accent", 0))
    val accent: Int get() = accentState

    private var fontState by mutableIntStateOf(sp.getInt("font", 0))
    val font: Int get() = fontState

    private var lockState by mutableStateOf(sp.getBoolean("lock", false))
    val lock: Boolean get() = lockState

    private var secureState by mutableStateOf(sp.getBoolean("secure", false))
    val secure: Boolean get() = secureState

    private var startAddState by mutableStateOf(sp.getBoolean("startAdd", false))
    val startAdd: Boolean get() = startAddState

    private var quickAutoState by mutableStateOf(sp.getBoolean("quickAuto", true))
    val quickAuto: Boolean get() = quickAutoState

    val quick = mutableStateListOf<Long>().apply {
        addAll((sp.getString("quick", "") ?: "").split(",").mapNotNull { it.toLongOrNull() })
    }

    val icons = mutableStateMapOf<Long, String>().apply {
        (sp.getString("icons", "") ?: "").split(";").forEach { e ->
            val q = e.split(":")
            if (q.size == 2) q[0].toLongOrNull()?.let { put(it, q[1]) }
        }
    }

    private var reviewMonthsState by mutableIntStateOf(sp.getInt("reviewMonths", 0))
    val reviewMonths: Int get() = reviewMonthsState

    private var backupFreqState by mutableIntStateOf(sp.getInt("backupFreq", 0))
    val backupFreq: Int get() = backupFreqState

    private var backupUriState by mutableStateOf(sp.getString("backupUri", "") ?: "")
    val backupUri: String get() = backupUriState

    private var lastBackupState by mutableLongStateOf(sp.getLong("lastBackup", 0L))
    val lastBackup: Long get() = lastBackupState

    private var lastNotifyState by mutableLongStateOf(sp.getLong("lastNotify", 0L))
    val lastNotify: Long get() = lastNotifyState

    fun setReviewMonths(v: Int) {
        reviewMonthsState = v
        sp.edit().putInt("reviewMonths", v).apply()
    }

    fun setBackupFreq(v: Int) {
        backupFreqState = v
        sp.edit().putInt("backupFreq", v).apply()
    }

    fun setBackupUri(v: String) {
        backupUriState = v
        sp.edit().putString("backupUri", v).apply()
    }

    fun setLastBackup(v: Long) {
        lastBackupState = v
        sp.edit().putLong("lastBackup", v).apply()
    }

    fun setLastNotify(v: Long) {
        lastNotifyState = v
        sp.edit().putLong("lastNotify", v).apply()
    }

    fun setQuickAuto(v: Boolean) {
        quickAutoState = v
        sp.edit().putBoolean("quickAuto", v).apply()
    }

    fun setQuick(l: List<Long>) {
        quick.clear()
        quick.addAll(l)
        sp.edit().putString("quick", l.joinToString(",")).apply()
    }

    fun setIcon(id: Long, key: String?) {
        if (key == null) icons.remove(id) else icons[id] = key
        sp.edit().putString(
            "icons",
            icons.entries.joinToString(";") { "${it.key}:${it.value}" }
        ).apply()
    }

    fun setMode(v: Int) {
        modeState = v
        sp.edit().putInt("mode", v).apply()
    }

    fun setAccent(v: Int) {
        accentState = v
        sp.edit().putInt("accent", v).apply()
    }

    fun setFont(v: Int) {
        fontState = v
        sp.edit().putInt("font", v).apply()
    }

    fun setLock(v: Boolean) {
        lockState = v
        sp.edit().putBoolean("lock", v).apply()
    }

    fun setSecure(v: Boolean) {
        secureState = v
        sp.edit().putBoolean("secure", v).apply()
    }

    fun setStartAdd(v: Boolean) {
        startAddState = v
        sp.edit().putBoolean("startAdd", v).apply()
    }

    companion object {
        @Volatile private var inst: Prefs? = null

        fun get(c: Context): Prefs =
            inst ?: synchronized(this) {
                inst ?: Prefs(c.applicationContext).also { inst = it }
            }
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
)

val FONTS = listOf(
    "Default" to FontFamily.Default,
    "Serif" to FontFamily.Serif,
    "Mono" to FontFamily.Monospace
)

private val Ink = Color(0xFF1F2A37)

private fun scheme(a: Accent, dark: Boolean): ColorScheme {
    val w = Color.White
    val k = Color.Black

    return if (!dark) {
        lightColorScheme(
            primary = a.seed,
            onPrimary = w,
            primaryContainer = lerp(a.tint, w, .72f),
            onPrimaryContainer = a.seed,
            secondary = a.seed,
            onSecondary = w,
            secondaryContainer = lerp(a.tint, w, .72f),
            onSecondaryContainer = a.seed,
            background = lerp(a.tint, w, .85f),
            onBackground = Ink,
            surface = lerp(a.tint, w, .85f),
            onSurface = Ink,
            surfaceVariant = lerp(a.tint, w, .72f),
            onSurfaceVariant = Color(0xFF5F6E7F),
            outline = lerp(a.tint, Ink, .3f),
            outlineVariant = lerp(a.tint, w, .6f),
            surfaceContainerLowest = lerp(a.tint, w, .97f),
            surfaceContainerLow = lerp(a.tint, w, .93f),
            surfaceContainer = lerp(a.tint, w, .9f),
            surfaceContainerHigh = lerp(a.tint, w, .94f),
            surfaceContainerHighest = lerp(a.tint, w, .8f)
        )
    } else {
        darkColorScheme(
            primary = lerp(a.tint, w, .4f),
            onPrimary = lerp(a.seed, k, .7f),
            primaryContainer = lerp(a.seed, k, .45f),
            onPrimaryContainer = lerp(a.tint, w, .8f),
            secondary = lerp(a.tint, w, .4f),
            onSecondary = lerp(a.seed, k, .7f),
            secondaryContainer = lerp(a.seed, k, .45f),
            onSecondaryContainer = lerp(a.tint, w, .8f),
            background = lerp(a.seed, k, .8f),
            onBackground = Color(0xFFE4EAF2),
            surface = lerp(a.seed, k, .8f),
            onSurface = Color(0xFFE4EAF2),
            surfaceVariant = lerp(a.seed, k, .5f),
            onSurfaceVariant = Color(0xFF9FB0C3),
            outline = lerp(a.tint, k, .45f),
            outlineVariant = lerp(a.seed, k, .4f),
            surfaceContainerLowest = lerp(a.seed, k, .7f),
            surfaceContainerLow = lerp(a.seed, k, .66f),
            surfaceContainer = lerp(a.seed, k, .62f),
            surfaceContainerHigh = lerp(a.seed, k, .58f),
            surfaceContainerHighest = lerp(a.seed, k, .52f)
        )
    }
}

private fun Typography.withFont(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f),
    displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f),
    headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f),
    titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f),
    bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f),
    labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f)
)

@Composable
fun AccoraTheme(
    dark: Boolean,
    accent: Int,
    font: Int,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = scheme(ACCENTS[accent.coerceIn(0, ACCENTS.lastIndex)], dark),
        typography = Typography().withFont(FONTS[font.coerceIn(0, FONTS.lastIndex)].second),
        content = content
    )
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }

    Column(
        Modifier.fillMaxSize().systemBarsPadding(),
        Arrangement.Center,
        Alignment.CenterHorizontally
    ) {
        AccoraLogo(72.dp)
        Text(
            "Accora",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        Button(onUnlock) {
            Text("Unlock")
        }
    }
}
