@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.foundation.background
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
    item { Sec(title) }
    if (lines.isEmpty()) item { Text("-", style = MaterialTheme.typography.bodySmall) }
    else items(lines) { Text(it, style = MaterialTheme.typography.bodySmall) }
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
                Surface(shape = RoundedCornerShape(24.dp), color = cs.primaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("YOUR ACCOUNTS", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("$total", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                            Text("Total Accounts", Modifier.padding(bottom = 8.dp), color = cs.onSurfaceVariant)
                        }
                        val a = top1?.second ?: 0; val b = top2?.second ?: 0; val c = (total - a - b).coerceAtLeast(0)
                        Row(Modifier.fillMaxWidth().height(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.weight(a.coerceAtLeast(1).toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(cs.primary))
                            Box(Modifier.weight(b.coerceAtLeast(1).toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(cs.primary.copy(alpha = .55f)))
                            Box(Modifier.weight(c.coerceAtLeast(1).toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(cs.primary.copy(alpha = .25f)))
                        }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text(if (top1 != null && total > 0) "${top1.first.name} ${top1.second}" else "No accounts yet",
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            if (top1 != null && total > 0) Text("Others ${total - top1.second}",
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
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
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = cs.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("SECURITY HEALTH", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        if (avg < 0) Text("Turn on \"Counts toward health score\" for security cards in Input Cards.", style = MaterialTheme.typography.bodySmall)
                        else {
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("$avg%", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                                Text("average", Modifier.padding(bottom = 6.dp), color = cs.onSurfaceVariant)
                            }
                            LinearProgressIndicator(progress = { avg / 100f }, Modifier.fillMaxWidth())
                            if (weak.isNotEmpty()) TextButton({ apply(listOf(Cond("score", "lt", "50"))) }) { Text("${weak.size} weak accounts →") }
                        }
                    }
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
