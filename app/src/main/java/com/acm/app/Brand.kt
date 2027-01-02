@file:OptIn(ExperimentalLayoutApi::class)
package com.acm.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val BRAND_KEYS = listOf("google", "microsoft", "facebook", "instagram", "youtube", "github", "x", "linkedin",
    "telegram", "cloud", "bank", "game", "mail", "social", "other")

/** Picks an icon key from the account type name. */
fun brandOf(name: String): String {
    val s = name.lowercase().trim()
    return when {
        "google" in s || "gmail" in s -> "google"
        "microsoft" in s || "outlook" in s || "hotmail" in s -> "microsoft"
        "facebook" in s || s == "meta" -> "facebook"
        "instagram" in s -> "instagram"
        "youtube" in s -> "youtube"
        "github" in s -> "github"
        "twitter" in s || s == "x" -> "x"
        "linkedin" in s -> "linkedin"
        "telegram" in s -> "telegram"
        "cloud" in s || "drive" in s || "storage" in s -> "cloud"
        "bank" in s || "finance" in s || "payment" in s || "wallet" in s -> "bank"
        "game" in s || "gaming" in s || "steam" in s -> "game"
        "mail" in s -> "mail"
        "social" in s -> "social"
        else -> "other"
    }
}

@Composable
private fun Tile(size: Dp, brush: Brush, icon: ImageVector, round: Boolean = false) {
    Box(Modifier.size(size).clip(if (round) CircleShape else RoundedCornerShape(size * 0.28f)).background(brush), Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.58f), tint = Color.White)
    }
}

@Composable
fun BrandIcon(key: String, size: Dp = 28.dp) {
    fun solid(c: Long) = SolidColor(Color(c))
    // real logos for brand keys; the drawn versions remain only as a fallback while the library loads
    val logoKeys = setOf("google", "microsoft", "facebook", "instagram", "youtube", "github", "x", "linkedin", "telegram")
    if (key in logoKeys && BrandStore.ready) { PlatformIcon(key, size); return }
    when (key) {
        "google" -> Canvas(Modifier.size(size)) {
            val w = this.size.width; val th = w * 0.2f
            val tl = Offset(th / 2, th / 2); val box = Size(w - th, w - th)
            fun arc(c: Color, start: Float, sweep: Float) = drawArc(c, start, sweep, false, tl, box, style = Stroke(th))
            arc(Color(0xFFEA4335), 215f, 105f); arc(Color(0xFFFBBC05), 135f, 80f)
            arc(Color(0xFF34A853), 45f, 90f); arc(Color(0xFF4285F4), 0f, 45f)
            drawRect(Color(0xFF4285F4), Offset(w / 2, w / 2 - th / 2), Size(w / 2, th))
        }
        "microsoft" -> Canvas(Modifier.size(size)) {
            val w = this.size.width; val g = w * 0.08f; val q = (w - g) / 2
            drawRect(Color(0xFFF25022), Offset(0f, 0f), Size(q, q)); drawRect(Color(0xFF7FBA00), Offset(q + g, 0f), Size(q, q))
            drawRect(Color(0xFF00A4EF), Offset(0f, q + g), Size(q, q)); drawRect(Color(0xFFFFB900), Offset(q + g, q + g), Size(q, q))
        }
        "facebook" -> Tile(size, solid(0xFF1877F2), Lucide.Facebook, true)
        "instagram" -> Tile(size, Brush.linearGradient(
            listOf(Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976), Color(0xFF962FBF), Color(0xFF4F5BD5)),
            start = Offset(0f, Float.POSITIVE_INFINITY), end = Offset(Float.POSITIVE_INFINITY, 0f)), Lucide.Instagram)
        "youtube" -> Tile(size, solid(0xFFE62117), Lucide.Youtube)
        "github" -> Tile(size, solid(0xFF24292F), Lucide.Github)
        "x" -> Tile(size, solid(0xFF111111), Lucide.XLogo)
        "linkedin" -> Tile(size, solid(0xFF0A66C2), Lucide.Linkedin)
        "telegram" -> Tile(size, solid(0xFF26A5E4), Lucide.Send)
        "cloud" -> Tile(size, solid(0xFF4F8FE8), Lucide.Cloud)
        "bank" -> Tile(size, solid(0xFF2F6B3B), Lucide.Landmark)
        "game" -> Tile(size, solid(0xFF7B4FD1), Lucide.Gamepad)
        "mail" -> Tile(size, solid(0xFF5B7CFA), Lucide.Mail)
        "social" -> Tile(size, solid(0xFFE0708C), Lucide.Users)
        else -> Tile(size, SolidColor(MaterialTheme.colorScheme.primary), Lucide.Layers)
    }
}

@Composable
fun TypeIcon(t: AccountType?, p: Prefs, size: Dp = 28.dp) {
    // a manual choice wins; otherwise a real logo for the type name; otherwise the generic tile
    val chosen = if (t == null) null else p.icons[t.id]
    if (t != null && chosen == null && BrandStore.ready && BrandStore.find(t.name) != null) PlatformIcon(t.name, size)
    else BrandIcon(chosen ?: if (t == null) "other" else brandOf(t.name), size)
}

@Composable
fun IconPickerDialog(t: AccountType, p: Prefs, onDismiss: () -> Unit) {
    val cur = p.icons[t.id]
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Icon for ${t.name}") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BRAND_KEYS.forEach { k ->
                    Box(Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (cur == k) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable { p.putIcon(t.id, k); onDismiss() }.padding(6.dp)) { BrandIcon(k, 38.dp) }
                }
            }
        },
        confirmButton = { TextButton({ p.putIcon(t.id, null); onDismiss() }) { Text("Auto") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

private val MarkVec: ImageVector by lazy {
    ImageVector.Builder("accora-mark", 108.dp, 108.dp, 108f, 108f).apply {
        val gold = SolidColor(Color(0xFFE8CF9B))
        fun line(d: String, w: Float, a: Float = 1f) = runCatching {
            addPath(addPathNodes(d), fill = null, stroke = gold, strokeAlpha = a, strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        line("M30 80V50A24 24 0 0 1 78 50V80", 5f)
        line("M38 63V50A16 16 0 0 1 70 50V63", 2.5f, .55f)
        line("M30 66H78", 5f)
        runCatching { addPath(addPathNodes("M54 42L61 49L54 56L47 49Z"), fill = gold) }
    }.build()
}

/** Accora brand mark: gold arch-monogram with a gem, on deep navy. */
@Composable
fun AccoraLogo(size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f))
        .background(Brush.linearGradient(listOf(Color(0xFF0E1A2B), Color(0xFF1D3352)))), Alignment.Center) {
        Icon(MarkVec, null, Modifier.fillMaxSize(0.82f), tint = Color.Unspecified)
    }
}
