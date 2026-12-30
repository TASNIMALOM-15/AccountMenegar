@file:OptIn(ExperimentalMaterial3Api::class)
package com.acm.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.security.SecureRandom

private fun makePassword(len: Int, symbols: Boolean): String {
    val sets = listOf("abcdefghijkmnpqrstuvwxyz", "ABCDEFGHJKLMNPQRSTUVWXYZ", "23456789") +
        if (symbols) listOf("!@#$%&*?-_=+") else emptyList()
    val all = sets.joinToString("")
    val r = SecureRandom()
    while (true) {
        val s = String(CharArray(len) { all[r.nextInt(all.length)] })
        if (sets.all { set -> s.any { it in set } }) return s
    }
}

@Composable
fun GeneratorSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var len by remember { mutableIntStateOf(16) }
    var symbols by remember { mutableStateOf(true) }
    var seed by remember { mutableIntStateOf(0) }
    val pass = remember(len, symbols, seed) { makePassword(len, symbols) }
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Password generator", style = MaterialTheme.typography.titleLarge)
            Text(pass, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.headlineSmall)
            Text("Length $len")
            Slider(len.toFloat(), { len = it.toInt() }, valueRange = 8f..32f)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Include symbols"); Switch(symbols, { symbols = it })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton({ seed++ }, Modifier.weight(1f)) { Text("New password") }
                Button({
                    copySecret(ctx, pass, "Password copied")
                }, Modifier.weight(1f)) { Text("Copy") }
            }
        }
    }
}

fun copySecret(ctx: Context, text: String, done: String) {
    val clip = ClipData.newPlainText("Accora", text)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    Toast.makeText(ctx, done, Toast.LENGTH_SHORT).show()
}
