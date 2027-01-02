package com.acm.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File

/** 8000+ offline logos in their original colours (theSVG, SVG Logos, Simple Icons), plus user-supplied icons. */
object BrandStore {
    /** flag: 0 = logo on a light tile, 1 = pale logo on a dark tile, 2 = full-bleed app icon. */
    class Brand(val title: String, val pack: Int, val offset: Int, val length: Int, val flag: Int)

    /** Brand colours for popular names that have no bundled logo. */
    private val COLORS: Map<String, Long> = mapOf(
        "bkash" to 0xFFE2136E, "nagad" to 0xFFEC1C24, "rocket" to 0xFF8C3494, "upay" to 0xFF005BAC, "terabox" to 0xFF2F8CFF,
        "daraz" to 0xFFF85606, "grameenphone" to 0xFF19AAF8, "robi" to 0xFFE2231A, "banglalink" to 0xFFF26522, "teletalk" to 0xFF6FB43F,
        "pcloud" to 0xFF17BED0, "degoo" to 0xFF1B9AAA, "payoneer" to 0xFFFF4800, "imo" to 0xFF2F80ED, "hoichoi" to 0xFFE31E26,
        "chorki" to 0xFFE50F4E, "bdjobs" to 0xFF9B2C8E, "rokomari" to 0xFF2B7FC3, "chaldal" to 0xFFF4C20D
    )

    @Volatile private var map: Map<String, Brand>? = null
    var titles: List<String> = emptyList(); private set
    var ready by mutableStateOf(false); private set
    /** Bumped when a custom icon changes so tiles reload. */
    var version by mutableIntStateOf(0); private set
    private val custom = HashMap<String, ImageBitmap?>()
    private val cache = LinkedHashMap<Int, ImageBitmap?>(512, 0.75f, true)

    suspend fun load(ctx: Context) {
        if (map != null) return
        val names = ArrayList<String>(9000)
        val m = withContext(Dispatchers.IO) {
            val out = HashMap<String, Brand>(16000)
            runCatching {
                ctx.assets.open("logos.idx").bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val p = line.split('\t')
                        if (p.size == 6) {
                            val b = Brand(p[0], p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt())
                            names.add(b.title)
                            p[5].split(' ').forEach { out[it] = b }
                        }
                    }
                }
            }
            out
        }
        titles = names
        map = m
        ready = true
    }

    /** Exact name first, then its leading words, so "Gmail work 2" still gets the Gmail logo. */
    fun find(name: String): Brand? {
        val m = map ?: return null
        m[Catalog.key(name)]?.let { return it }
        val words = name.trim().split(' ', '-', '_', '.', '(', '#').filter { it.isNotEmpty() }
        for (n in words.size - 1 downTo 1) {
            val k = Catalog.key(words.take(n).joinToString(""))
            if (k.length >= 4) m[k]?.let { return it }
        }
        return null
    }

    fun logo(ctx: Context, b: Brand): ImageBitmap? {
        val id = b.pack * 100_000_000 + b.offset
        cache[id]?.let { return it }
        val image = runCatching {
            val bytes = ByteArray(b.length)
            DataInputStream(ctx.assets.open("logos${b.pack}.bin")).use { s ->
                var left = b.offset.toLong()
                while (left > 0) {
                    val n = s.skip(left)
                    check(n > 0)
                    left -= n
                }
                s.readFully(bytes)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
        cache[id] = image
        if (cache.size > 400) cache.remove(cache.keys.first())
        return image
    }

    fun colorFor(name: String): Color {
        val k = Catalog.key(name)
        COLORS[k]?.let { return Color(it) }
        val hue = ((k.hashCode() % 360) + 360) % 360
        return Color.hsv(hue.toFloat(), .62f, .66f)
    }

    private fun file(ctx: Context, name: String) = File(File(ctx.filesDir, "icons"), Catalog.key(name) + ".png")

    fun customIcon(ctx: Context, name: String): ImageBitmap? {
        val k = Catalog.key(name)
        if (k.isEmpty()) return null
        if (k in custom) return custom[k]
        val f = file(ctx, name)
        val b = if (f.exists()) BitmapFactory.decodeFile(f.path)?.asImageBitmap() else null
        custom[k] = b
        return b
    }

    fun setCustom(ctx: Context, name: String, uri: Uri?): Boolean {
        val f = file(ctx, name)
        var ok = true
        if (uri == null) f.delete() else ok = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
            val opts = BitmapFactory.Options()
            var s = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / s > 512) s *= 2
            opts.inSampleSize = s
            val src = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }!!
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val out = Bitmap.createScaledBitmap(square, 128, 128, true)
            f.parentFile?.mkdirs()
            f.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        custom.remove(Catalog.key(name))
        version++
        return ok
    }
}

/** The icon for any platform name: your own image, else a real logo, else a coloured monogram. */
@Composable
fun PlatformIcon(name: String, size: Dp = 40.dp) {
    val ctx = LocalContext.current
    val ready = BrandStore.ready
    val v = BrandStore.version
    val shape = RoundedCornerShape(size * 0.28f)
    val own = remember(name, v) { BrandStore.customIcon(ctx, name) }
    if (own != null) {
        Image(own, name, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
        return
    }
    val hit = remember(name, ready) { BrandStore.find(name) }
    val logo = remember(hit) { hit?.let { BrandStore.logo(ctx, it) } }
    if (hit != null && logo != null) {
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val tile = when { dark -> Color(0xFF111318); hit.flag == 1 -> Color(0xFF1B1F27); else -> Color.White }
        // a black logo would vanish on a black tile, so it is drawn in white there
        val whiten = if (dark && hit.flag == 0) remember(logo) { isInk(logo) } else false
        Box(Modifier.size(size).clip(shape).background(tile).border(1.dp, if (dark) Color(0x2EFFFFFF) else Color(0x1F000000), shape), Alignment.Center) {
            Image(logo, name, Modifier.size(if (hit.flag == 2) size else size * 0.68f), contentScale = ContentScale.Fit,
                colorFilter = if (whiten) ColorFilter.tint(Color.White) else null)
        }
        return
    }
    val bg = BrandStore.colorFor(name)
    val fg = if (bg.luminance() > 0.55f) Color(0xFF111111) else Color.White
    Box(Modifier.size(size).clip(shape).background(bg), Alignment.Center) {
        Text(initials(name), color = fg, fontWeight = FontWeight.Bold,
            style = if (size < 32.dp) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleSmall)
    }
}

/** True for logos drawn almost entirely in very dark colour, with no light details of their own. */
private fun isInk(image: ImageBitmap): Boolean = runCatching {
    val px = image.toPixelMap()
    var solid = 0
    var dark = 0
    var light = 0
    val step = maxOf(1, minOf(px.width, px.height) / 24)
    for (x in 0 until px.width step step) for (y in 0 until px.height step step) {
        val c = px[x, y]
        if (c.alpha < 0.4f) continue
        solid++
        val l = c.luminance()
        if (l < 0.065f) dark++ else if (l > 0.35f) light++
    }
    solid > 0 && dark > solid * 0.7f && light < solid * 0.05f
}.getOrDefault(false)

fun initials(name: String): String {
    val w = name.split(" ", ".", "@", "-", "_").filter { it.isNotBlank() }
    return (if (w.size > 1) w[0].take(1) + w[1].take(1) else name.trim().take(2)).uppercase()
}

/** Search thousands of platforms, or use exactly what was typed. */
@Composable
fun PlatformPicker(onClose: () -> Unit, onPick: (String, String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val ready = BrandStore.ready
    val all = remember(ready) {
        val curated = Catalog.all.map { it.name to it.category }
        val have = curated.map { Catalog.key(it.first) }.toHashSet()
        curated + BrandStore.titles.filter { Catalog.key(it) !in have }.map { it to "Brand" }
    }
    val shown = remember(q, all) {
        val s = q.trim()
        if (s.isEmpty()) all else all.filter { it.first.contains(s, true) || it.second.contains(s, true) }
            .sortedBy { if (it.first.startsWith(s, true)) 0 else 1 }
    }
    AlertDialog(onDismissRequest = onClose, title = { Text("Choose from ${all.size}+ platforms") },
        confirmButton = { TextButton(onClose) { Text("Cancel") } },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search name or category") }, singleLine = true)
                if (q.isNotBlank() && shown.none { it.first.equals(q.trim(), true) })
                    TextButton({ onPick(q.trim(), "Other") }) { Text("Use \"${q.trim()}\"") }
                LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.heightIn(max = 420.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(shown) { (n, c) -> PlatformTile(n, false) { onPick(n, c) } }
                }
            }
        })
}
