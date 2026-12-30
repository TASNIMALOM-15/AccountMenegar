@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class Miss(val label: String, val count: Int, val conds: List<Cond>)

@Composable
private fun Sec(t: String) {
    Text(t, Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
}

private fun LazyListScope.simple(title: String, lines: List<String>) {
    if (lines.isEmpty()) return
    item {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun TypeCard(t: AccountType, n: Int, p: Prefs, mod: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = mod, shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TypeIcon(t, p, 34.dp)
            Text(t.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("$n accounts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Home(vm: AppVM, goAccounts: () -> Unit, goFilters: () -> Unit, onAdd: () -> Unit, onEditQuick: () -> Unit) {
    val accounts by vm.accounts.collectAsState()
    val types by vm.allTypes.collectAsState()
    val cards by vm.allCards.collectAsState()
    val values by vm.values.collectAsState()
    val logs by vm.logs.collectAsState()
    val tname = types.associate { it.id to it.name }
    val cs = MaterialTheme.colorScheme
    var generator by remember { mutableStateOf(false) }
    if (generator) GeneratorSheet { generator = false }

    val counts = remember(accounts, types) {
        types.filter { !it.archived }.map { it to accounts.count { a -> a.typeId == it.id } }.sortedByDescending { it.second }
    }
    val missing = remember(accounts, types, cards, values) {
        val has = values.map { it.accountId to it.cardId }.toSet()
        val l = mutableListOf<Miss>()
        types.filter { !it.archived }.forEach { t ->
            val accs = accounts.filter { it.typeId == t.id }
            if (accs.isNotEmpty()) cards.filter { it.typeId == t.id && !it.archived }.forEach { c ->
                val n = accs.count { (it.id to c.id) !in has }
                if (n > 0) l += Miss("${t.name} · ${c.name}", n,
                    listOf(Cond("type", "is", t.id.toString()), Cond("card:${c.id}", "missing")))
            }
        }
        accounts.count { it.email.isBlank() }.let { if (it > 0) l += Miss("Email / Username", it, listOf(Cond("email", "missing"))) }
        accounts.count { it.purpose.isBlank() }.let { if (it > 0) l += Miss("Purpose", it, listOf(Cond("purpose", "missing"))) }
        l.sortedByDescending { it.count }.take(10)
    }
    val dups = remember(accounts) {
        val g = accounts.groupBy { it.typeId to it.email.trim().lowercase() }.filter { it.key.second.isNotEmpty() && it.value.size > 1 }.values +
            accounts.groupBy { it.typeId to it.name.trim().lowercase() }.filter { it.value.size > 1 }.values
        g.distinctBy { l -> l.map { it.id }.sorted() }
    }
    fun apply(l: List<Cond>) { vm.conds.clear(); vm.conds.addAll(l); vm.matchAll = true; goFilters() }
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val total = accounts.size
    val top1 = counts.getOrNull(0); val top2 = counts.getOrNull(1)
    val quick = if (vm.prefs.quickAuto) counts.take(4) else vm.prefs.quick.mapNotNull { id -> counts.firstOrNull { it.first.id == id } }
    val byId = remember(cards) { cards.associateBy { it.id } }
    val vmap = remember(values) { values.groupBy { it.accountId to it.cardId }.mapValues { e -> e.value.map { it.value } } }
    val scores = remember(accounts, byId, vmap) { accounts.mapNotNull { a -> health(a, byId, vmap)?.let { a to it.first } } }
    val avg = if (scores.isEmpty()) -1 else scores.sumOf { it.second } / scores.size
    val weak = scores.filter { it.second < 50 }
    val staleDays = (if (vm.prefs.reviewMonths > 0) vm.prefs.reviewMonths else 6) * 30
    val nowMs = remember { System.currentTimeMillis() }
    val stale = accounts.filter { nowMs - lastTouch(it) > staleDays * 86_400_000L }.sortedBy { lastTouch(it) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccoraLogo(48.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Accora", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Account Management", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    IconButton(goAccounts) { Icon(Lucide.Search, "Search") }
                }
            }
            item {
                val ac = ACCENTS[vm.prefs.accent.coerceIn(0, ACCENTS.lastIndex)]
                val shownTotal by animateIntAsState(total, tween(700), label = "total")
                val ring by animateFloatAsState(if (avg < 0) 0f else avg / 100f, tween(900), label = "ring")
                val white = Color.White
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(lerp(ac.seed, Color.Black, .35f), ac.seed, lerp(ac.seed, ac.tint, .7f))))
                    .padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$shownTotal", color = white, fontSize = 52.sp, fontWeight = FontWeight.Bold)
                        Text(if (total == 1) "account secured offline" else "accounts secured offline", color = white.copy(alpha = .85f))
                        if (top1 != null && total > 0) Text("Most used type: ${top1.first.name}", color = white.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
                    }
                    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(progress = { ring }, Modifier.fillMaxSize(), color = white,
                            strokeWidth = 8.dp, trackColor = white.copy(alpha = .2f), strokeCap = StrokeCap.Round)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (avg < 0) "–" else "$avg%", color = white, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text("health", color = white.copy(alpha = .75f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilledTonalButton({ generator = true }, Modifier.weight(1f).height(52.dp)) { Text("Generate password") }
                    if (weak.isNotEmpty()) OutlinedButton({ apply(listOf(Cond("score", "lt", "50"))) }, Modifier.weight(1f).height(52.dp)) { Text("Fix ${weak.size} weak") }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Quick Access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Act(Lucide.Pencil, "Edit quick access") { onEditQuick() }
                        TextButton(goAccounts) { Text("View all →") }
                    }
                }
            }
            items(quick.chunked(2)) { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (t, n) ->
                        TypeCard(t, n, vm.prefs, Modifier.weight(1f)) { apply(listOf(Cond("type", "is", t.id.toString()))) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item { Sec("Due for review") }
            if (stale.isEmpty()) item { Text("Everything was checked recently", style = MaterialTheme.typography.bodySmall) }
            else {
                items(stale.take(4)) { a ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text(a.name, style = MaterialTheme.typography.bodySmall)
                        Text("${(nowMs - lastTouch(a)) / 86_400_000L} days", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                item { TextButton({ apply(listOf(Cond("stale", "gt", staleDays.toString()))) }) { Text("Show all ${stale.size} →") } }
            }
            item { Sec("Missing information") }
            if (missing.isEmpty()) item { Text("Nothing missing", style = MaterialTheme.typography.bodySmall) }
            items(missing) { m ->
                Row(Modifier.fillMaxWidth().clickable { apply(m.conds) }.padding(vertical = 4.dp),
                    Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(m.label); Text("${m.count}", fontWeight = FontWeight.Bold)
                }
            }
            item { Sec("Possible duplicates") }
            if (dups.isEmpty()) item { Text("None", style = MaterialTheme.typography.bodySmall) }
            dups.forEach { g ->
                item {
                    Column {
                        Text("${tname[g[0].typeId] ?: ""} · ${g[0].email.ifBlank { g[0].name }}", style = MaterialTheme.typography.labelMedium)
                        g.forEach { a ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${a.name}  ${a.email}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                TextButton({ vm.bulkArchive(listOf(a.id)) }) { Text("Archive") }
                                TextButton({ vm.bulkDelete(listOf(a.id)) }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
            simple("Recently added", accounts.sortedByDescending { it.createdAt }.take(5).map { "${it.name}  ${it.email}" })
            simple("Recently used", accounts.filter { it.lastUsedAt > 0 }.sortedByDescending { it.lastUsedAt }.take(5).map { it.name })
            simple("Frequently used", accounts.filter { it.useCount > 0 }.sortedByDescending { it.useCount }.take(5).map { "${it.name} (${it.useCount})" })
            simple("Recent activity", logs.map { "${fmt.format(Date(it.ts))}  ${it.text}" })
        }
        Button(onAdd, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(56.dp),
            shape = RoundedCornerShape(20.dp)) {
            Icon(Lucide.Plus, null); Spacer(Modifier.width(10.dp)); Text("Quick Add Account", fontWeight = FontWeight.SemiBold)
        }
    }
}
