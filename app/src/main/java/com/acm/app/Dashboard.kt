@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import com.acm.app.perfectui.BlurHeader
import com.acm.app.perfectui.GlassIconButton
import com.acm.app.perfectui.LocalTopInset
import com.acm.app.perfectui.LocalNavInset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class Miss(val label: String, val count: Int, val conds: List<Cond>)

private class Tile(val count: Int, val label: String, val color: Color, val token: String, val icon: ImageVector)

@Composable
private fun StartStep(number: String, title: String, hint: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(number, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(hint, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Lucide.ChevronRight, null)
        }
    }
}

@Composable
private fun AccountLine(r: Rec, extra: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        PlatformIcon(r.platform, 30.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(r.a.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (r.a.email.isNotEmpty()) Text(r.a.email, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun Home(vm: AppVM, goAccounts: () -> Unit, goFilters: () -> Unit, onAdd: () -> Unit) {
    val logs by vm.logs.collectAsState()
    val stamp = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val recs by vm.index.collectAsState()
    fun search(q: String) { vm.focus = null; vm.query = q; vm.groupMode = 0; goAccounts() }
    fun browseBy(group: Int) { vm.focus = null; vm.query = ""; vm.groupMode = group; goAccounts() }
    fun openAccount(r: Rec) { vm.browse = emptyList(); vm.openId = r.id; vm.markUsed(r.id) }
    val accounts by vm.accounts.collectAsState()
    val types by vm.allTypes.collectAsState()
    val cards by vm.allCards.collectAsState()
    val values by vm.values.collectAsState()
    val presets by vm.presets.collectAsState()
    val cs = MaterialTheme.colorScheme
    var generator by remember { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    if (generator) GeneratorSheet { generator = false }

    val issues = remember(recs) { Audit.run(recs) }
    val score = remember(recs, issues) { Audit.score(recs, issues) }
    val alive = remember(recs) { recs.map { it.id }.toHashSet() }
    val tasks = remember(presets, alive) {
        presets.mapNotNull { Meta.task(it) }.filter { t -> t.ids.any { it in alive && it !in t.done && it !in t.skipped } }
    }
    val missing = remember(accounts, types, cards, values) {
        val has = values.map { it.accountId to it.cardId }.toHashSet()
        val l = mutableListOf<Miss>()
        val byType = accounts.groupBy { it.typeId }
        types.filter { !it.archived }.forEach { t ->
            val accs = byType[t.id].orEmpty()
            if (accs.isNotEmpty()) cardsFor(t.id, cards).forEach { c ->
                val n = accs.count { (it.id to c.id) !in has }
                if (n > 0) l += Miss("${t.name} · ${c.name}", n,
                    listOf(Cond("type", "is", t.id.toString()), Cond("card:${c.id}", "missing")))
            }
        }
        accounts.count { it.email.isBlank() }.let { if (it > 0) l += Miss("Email / Username", it, listOf(Cond("email", "missing"))) }
        accounts.count { it.purpose.isBlank() }.let { if (it > 0) l += Miss("Purpose", it, listOf(Cond("purpose", "missing"))) }
        l.sortedByDescending { it.count }.take(6)
    }
    fun apply(l: List<Cond>) { vm.conds.clear(); vm.conds.addAll(l); vm.matchAll = true; goFilters() }
    val total = recs.size
    val platforms = remember(recs) { groupRecs(recs, 1) }
    val categories = remember(recs) { groupRecs(recs, 2) }
    val emails = remember(recs) { recs.map { it.email }.filter { it.isNotEmpty() }.distinct().size }
    val months = remember(recs) { Analysis.addedPerMonth(recs, 6, System.currentTimeMillis()) }
    val recent = remember(recs) { recs.filter { it.a.lastUsedAt > 0 }.sortedByDescending { it.a.lastUsedAt }.take(5) }
    val added = remember(recs) { recs.sortedByDescending { it.a.createdAt }.take(5) }
    val frequent = remember(recs) { recs.filter { it.a.useCount > 0 }.sortedByDescending { it.a.useCount }.take(5) }
    val lastSaved = maxOf(vm.prefs.lastBackup, vm.prefs.lastExport)
    val needsBackup = total >= 10 && System.currentTimeMillis() - lastSaved > 7 * 86_400_000L

    BlurHeader(header = {
                Row(Modifier.fillMaxWidth().height(72.dp).padding(start = 18.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AccoraLogo(48.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Accora", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Account Management", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    GlassIconButton({ generator = true }) { Icon(Lucide.Shield, "Password generator") }
                    GlassIconButton({ search("") }) { Icon(Lucide.Search, "Search") }
                }
    }) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp,
            top = LocalTopInset.current + 8.dp, bottom = LocalNavInset.current + 80.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (total == 0) item {
                Panel {
                    Text("Start here", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Three easy steps. Only the second one is required.", style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant)
                    StartStep("1", "Save your emails and numbers", "Then pick them with one tap") { vm.screen = "contacts" }
                    StartStep("2", "Add an account", "Pick a platform, pick an email, save", onAdd)
                    StartStep("3", "Already have a backup?", "Bring everything back") { vm.screen = "backup" }
                }
            }
            if (total > 0) item {
                val ac = ACCENTS[vm.prefs.accent.coerceIn(0, ACCENTS.lastIndex)]
                val shownTotal by animateIntAsState(total, tween(700), label = "total")
                val shownScore by animateIntAsState(score, tween(900), label = "score")
                val white = Color.White
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(lerp(ac.seed, Color.Black, .35f), ac.seed, lerp(ac.seed, ac.tint, .7f))))
                    .clickable { vm.screen = "audit" }
                    .padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$shownTotal", color = white, fontSize = 52.sp, fontWeight = FontWeight.Bold)
                        Text(if (total == 1) "account, stored offline" else "accounts, stored offline", color = white.copy(alpha = .85f))
                        Text("${platforms.size} platforms • $emails emails", color = white.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
                    }
                    ScoreRing(shownScore, white, white.copy(alpha = .2f), white)
                }
            }
            if (needsBackup) item {
                Surface(onClick = { vm.screen = "backup" }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                    color = Warn.copy(alpha = .16f)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(if (lastSaved == 0L) "You have no backup yet" else "Your last backup is over a week old",
                            fontWeight = FontWeight.Bold, color = Warn)
                        Text("These $total accounts exist only on this phone. Tap to back up.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (total > 0) item {
                // only what actually needs a look
                val tiles = listOf(
                    Tile(recs.count { it.remindDue }, "Reminders", Bad, "is:due", Lucide.Bell),
                    Tile(recs.count { it.expiring }, "Expiring", Bad, "is:expiring", Lucide.Clock),
                    Tile(recs.count { it.weak }, "Weak", Warn, "is:weak", Lucide.Shield),
                    Tile(recs.count { it.duplicate }, "Duplicates", Warn, "is:dup", Lucide.Copy),
                    Tile(recs.count { it.fav }, "Favorites", cs.primary, "is:fav", Lucide.Star)
                ).filter { it.count > 0 }
                if (tiles.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tiles.forEach { t -> StatTile("${t.count}", t.label, t.color, Modifier.width(110.dp), t.icon) { search(t.token) } }
                }
            }
            if (total > 0) item {
                FilledTonalButton({ vm.screen = "contacts" }, Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Lucide.Mail, null); Spacer(Modifier.width(10.dp)); Text("Emails & numbers ($emails)")
                }
            }
            if (logs.isNotEmpty()) item {
                Panel {
                    SectionHeader("Recent activity", "All", Lucide.Undo) { vm.screen = "activity" }
                    logs.take(5).forEach { l -> ActivityRow(vm, l, stamp.format(Date(l.ts))) }
                }
            }
            if (total > 0) {
                item { SectionHeader("Action Center", "See all", Lucide.Shield) { vm.screen = "audit" } }
                if (issues.isEmpty()) item { Text("All clear. No problems found.", style = MaterialTheme.typography.bodySmall) }
                items(issues.take(4), key = { "i" + it.key }) { IssueRow(it) { vm.focusOn(it.title, it.ids); goAccounts() } }
            }
            if (tasks.isNotEmpty()) {
                item { SectionHeader("Continue working", "All tasks", Lucide.Target) { vm.taskId = 0L; vm.screen = "work" } }
                items(tasks.take(3), key = { "t${it.id}" }) { t ->
                    val n = t.ids.count { it in alive }
                    val done = t.done.count { it in alive }
                    Panel(Modifier.clickable { vm.taskId = t.id; vm.screen = "work" }) {
                        Row {
                            Text(t.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("$done / $n", color = cs.primary)
                        }
                        LinearProgressIndicator(progress = { if (n == 0) 0f else done.toFloat() / n },
                            modifier = Modifier.fillMaxWidth().height(6.dp))
                    }
                }
            }
            if (platforms.isNotEmpty() && total > 0) item {
                Panel {
                    SectionHeader("Top platforms", "All", Lucide.Grid) { vm.allKind = ALL_PLATFORMS; vm.screen = "all" }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        platforms.take(12).forEach { (name, list) ->
                            Column(Modifier.width(64.dp).clickable { search("platform:\"$name\"") }, horizontalAlignment = Alignment.CenterHorizontally) {
                                PlatformIcon(name, 46.dp)
                                Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                Text("${list.size}", style = MaterialTheme.typography.labelSmall, color = cs.primary)
                            }
                        }
                    }
                }
            }
            if (total > 0) item {
                TextButton({ details = !details }, Modifier.fillMaxWidth()) { Text(if (details) "Show less" else "Show statistics and more") }
            }
            if (details && categories.isNotEmpty() && total > 0) item {
                Panel {
                    SectionHeader("By category", icon = Lucide.Layers)
                    categories.take(8).forEach { (name, list) ->
                        BarRow(name, list.size, categories[0].second.size, cs.primary) { search("category:\"$name\"") }
                    }
                }
            }
            if (details && total > 0) item {
                Panel {
                    SectionHeader("Added in the last 6 months", icon = Lucide.Clock)
                    MonthBars(months)
                }
            }
            if (details && missing.isNotEmpty()) item {
                Panel {
                    SectionHeader("Missing information", icon = Lucide.Search)
                    missing.forEach { m ->
                        Row(Modifier.fillMaxWidth().clickable { apply(m.conds) }.padding(vertical = 6.dp)) {
                            Text(m.label, Modifier.weight(1f)); Text("${m.count}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (recent.isNotEmpty()) item {
                Panel {
                    SectionHeader("Recently opened", "All", Lucide.Clock) { vm.allKind = ALL_OPENED; vm.screen = "all" }
                    recent.forEach { r -> AccountLine(r, "") { openAccount(r) } }
                }
            }
            if (details && frequent.isNotEmpty()) item {
                Panel {
                    SectionHeader("Frequently used", "All", Lucide.Star) { vm.allKind = ALL_FREQUENT; vm.screen = "all" }
                    frequent.forEach { r -> AccountLine(r, "${r.a.useCount}×") { openAccount(r) } }
                }
            }
            if (details && added.isNotEmpty()) item {
                Panel {
                    SectionHeader("Recently added", "All", Lucide.Plus) { vm.allKind = ALL_ADDED; vm.screen = "all" }
                    added.forEach { r -> AccountLine(r, "") { openAccount(r) } }
                }
            }
        }
        Button(onAdd, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = LocalNavInset.current).padding(horizontal = 16.dp, vertical = 8.dp).height(56.dp),
            shape = RoundedCornerShape(20.dp)) {
            Icon(Lucide.Plus, null); Spacer(Modifier.width(10.dp)); Text("Add account", fontWeight = FontWeight.SemiBold)
        }
    }
    }
}
