@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.acm.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.security.SecureRandom
import kotlin.random.asKotlinRandom

private val SYMBOLS = PassOptions().symbolSet

private fun pack(o: PassOptions): String = JSONObject().put("mode", o.mode).put("len", o.length).put("lower", o.lower)
    .put("upper", o.upper).put("digits", o.digits).put("symbols", o.symbols).put("set", o.symbolSet)
    .put("look", o.avoidLookAlike).put("norep", o.noRepeat).put("start", o.startLetter).put("ex", o.exclude)
    .put("words", o.words).put("sep", o.separator).put("cap", o.capitalize).put("num", o.addNumber)
    .put("pre", o.prefix).put("suf", o.suffix).toString()

private fun unpack(s: String): PassOptions = runCatching {
    val j = JSONObject(s)
    PassOptions(j.optInt("mode"), j.optInt("len", 16), j.optBoolean("lower", true), j.optBoolean("upper", true),
        j.optBoolean("digits", true), j.optBoolean("symbols", true), j.optString("set", SYMBOLS), j.optBoolean("look", true),
        j.optBoolean("norep"), j.optBoolean("start"), j.optString("ex"), j.optInt("words", 3), j.optString("sep", "-"),
        j.optBoolean("cap", true), j.optBoolean("num", true), j.optString("pre"), j.optString("suf"))
}.getOrDefault(PassOptions())

private fun PassOptions.with(
    mode: Int = this.mode, length: Int = this.length, lower: Boolean = this.lower, upper: Boolean = this.upper,
    digits: Boolean = this.digits, symbols: Boolean = this.symbols, symbolSet: String = this.symbolSet,
    avoidLookAlike: Boolean = this.avoidLookAlike, noRepeat: Boolean = this.noRepeat, startLetter: Boolean = this.startLetter,
    exclude: String = this.exclude, words: Int = this.words, separator: String = this.separator,
    capitalize: Boolean = this.capitalize, addNumber: Boolean = this.addNumber, prefix: String = this.prefix,
    suffix: String = this.suffix
) = PassOptions(mode, length, lower, upper, digits, symbols, symbolSet, avoidLookAlike, noRepeat, startLetter, exclude,
    words, separator, capitalize, addNumber, prefix, suffix)

/** Only the settings are remembered, never a generated password. */
@Composable
fun GeneratorSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { ctx.getSharedPreferences("accora", Context.MODE_PRIVATE) }
    var o by remember { mutableStateOf(unpack(store.getString("passgen", "") ?: "")) }
    var seed by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(1) }
    var more by remember { mutableStateOf(false) }
    fun set(n: PassOptions) { o = n; store.edit().putString("passgen", pack(n)).apply() }
    val key = pack(o)
    val list = remember(key, seed, count) {
        val r = SecureRandom().asKotlinRandom()
        (1..count).map { PassGen.make(o, r) }
    }
    val bits = PassGen.bits(o)

    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Password generator", style = MaterialTheme.typography.titleLarge)
            list.forEach { pass ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(pass.ifEmpty { "Turn on at least one kind of character" }, Modifier.weight(1f),
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
                    if (pass.isNotEmpty()) TextButton({ copySecret(ctx, pass, "Password copied") }) { Text("Copy") }
                }
            }
            LinearProgressIndicator(progress = { (bits / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp))
            Text("${PassGen.strength(bits)} • about $bits bits", style = MaterialTheme.typography.labelMedium,
                color = if (bits < 45) MaterialTheme.colorScheme.error else if (bits < 65) Warn else MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ seed++ }, Modifier.weight(1f)) { Text("New") }
                OutlinedButton({ count = if (count == 1) 5 else 1 }, Modifier.weight(1f)) { Text(if (count == 1) "Show 5" else "Show 1") }
            }

            Text("Ready-made", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip({ set(PassOptions(length = 16)) }, { Text("Strong") })
                AssistChip({ set(PassOptions(length = 32, avoidLookAlike = false)) }, { Text("Maximum") })
                AssistChip({ set(PassOptions(length = 12, symbols = false, startLetter = true)) }, { Text("Letters and numbers") })
                AssistChip({ set(PassOptions(mode = 1)) }, { Text("Easy to remember") })
                AssistChip({ set(PassOptions(length = 16, symbols = false)) }, { Text("Wi-Fi") })
                AssistChip({ set(PassOptions(mode = 2, length = 6)) }, { Text("PIN") })
            }

            Text("Type", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Random", "Easy to say", "PIN").forEachIndexed { i, name ->
                    FilterChip(o.mode == i, { set(o.with(mode = i, length = if (i == 2) 6 else maxOf(o.length, 16))) }, { Text(name) })
                }
            }

            if (o.mode == 1) {
                Stepper("Words", o.words, 2, 8) { set(o.with(words = it)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("-" to "Dash", "." to "Dot", "_" to "Underscore", " " to "Space", "" to "None").forEach { (sep, name) ->
                        FilterChip(o.separator == sep, { set(o.with(separator = sep)) }, { Text(name) })
                    }
                }
                Toggle("Capital first letters", o.capitalize) { set(o.with(capitalize = it)) }
                Toggle("Add a number", o.addNumber) { set(o.with(addNumber = it)) }
            } else {
                val max = if (o.mode == 2) 12 else 64
                Stepper("Length", o.length, 4, max) { set(o.with(length = it)) }
                Slider(o.length.toFloat().coerceIn(4f, max.toFloat()), { set(o.with(length = it.toInt())) }, valueRange = 4f..max.toFloat())
            }
            if (o.mode == 0) {
                Toggle("Small letters (a-z)", o.lower) { set(o.with(lower = it)) }
                Toggle("Capital letters (A-Z)", o.upper) { set(o.with(upper = it)) }
                Toggle("Numbers (0-9)", o.digits) { set(o.with(digits = it)) }
                Toggle("Symbols", o.symbols) { set(o.with(symbols = it)) }
            }

            TextButton({ more = !more }) { Text(if (more) "Fewer options" else "More options") }
            if (more) {
                if (o.mode == 0) {
                    Toggle("Avoid look-alikes (l 1 I O 0)", o.avoidLookAlike) { set(o.with(avoidLookAlike = it)) }
                    Toggle("No character twice", o.noRepeat) { set(o.with(noRepeat = it)) }
                    Toggle("Start with a letter", o.startLetter) { set(o.with(startLetter = it)) }
                    if (o.symbols) OutlinedTextField(o.symbolSet, { set(o.with(symbolSet = it)) }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("Which symbols") })
                    OutlinedTextField(o.exclude, { set(o.with(exclude = it)) }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("Never use these characters") })
                }
                OutlinedTextField(o.prefix, { set(o.with(prefix = it)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Always start with") })
                OutlinedTextField(o.suffix, { set(o.with(suffix = it)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Always end with") })
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(checked, onChange)
    }
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$label: $value", Modifier.weight(1f))
        OutlinedButton({ onChange((value - 1).coerceAtLeast(min)) }) { Text("−") }
        Spacer(Modifier.width(8.dp))
        OutlinedButton({ onChange((value + 1).coerceAtMost(max)) }) { Text("+") }
    }
}

fun copySecret(ctx: Context, text: String, done: String) {
    val clip = ClipData.newPlainText("Accora", text)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    Toast.makeText(ctx, done, Toast.LENGTH_SHORT).show()
}
