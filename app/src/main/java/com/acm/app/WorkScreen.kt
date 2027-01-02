@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Work queues: go through hundreds of accounts one by one without losing your place. */
@Composable
fun WorkScreen(vm: AppVM) {
    val presets by vm.presets.collectAsState()
    val tasks = remember(presets) { presets.mapNotNull { Meta.task(it) }.sortedByDescending { it.id } }
    val task = tasks.firstOrNull { it.id == vm.taskId }
    BackHandler { if (vm.taskId != 0L) vm.taskId = 0L else vm.screen = "" }
    if (task != null) TaskRun(vm, task) else TaskList(vm, tasks, presets)
}

@Composable
private fun TaskList(vm: AppVM, tasks: List<Task>, presets: List<FilterPreset>) {
    val recs by vm.index.collectAsState()
    val alive = remember(recs) { recs.map { it.id }.toHashSet() }
    var remove by remember { mutableStateOf<Task?>(null) }
    GlassPage("Work queues", { vm.screen = "" }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tasks.isEmpty()) item {
                Empty("No work queues yet", "Select accounts (or open Action Center) and choose Work through.")
            }
            items(tasks, key = { it.id }) { t ->
                val total = t.ids.count { it in alive }
                val done = t.done.count { it in alive }
                Panel(Modifier.clickable { vm.taskId = t.id }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, fontWeight = FontWeight.SemiBold)
                            Text("$done of $total done", style = MaterialTheme.typography.bodySmall)
                        }
                        Act(Lucide.Trash, "Delete task") { remove = t }
                    }
                    LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total },
                        modifier = Modifier.fillMaxWidth().height(6.dp))
                }
            }
        }
    }
    remove?.let { t ->
        ConfirmDialog("Delete \"${t.name}\"?", "Only the task is removed. Your accounts stay as they are.", "Delete", { remove = null }) {
            presets.firstOrNull { it.id == t.id }?.let { vm.deletePreset(it) }
        }
    }
}

@Composable
private fun TaskRun(vm: AppVM, t: Task) {
    val recs by vm.index.collectAsState()
    val values by vm.values.collectAsState()
    val cards by vm.allCards.collectAsState()
    val ctx = LocalContext.current
    val byId = remember(recs) { recs.associateBy { it.id } }
    val alive = t.ids.filter { it in byId }
    val waiting = alive.filter { it !in t.done && it !in t.skipped }
    var picked by rememberSaveable(t.id) { mutableStateOf(0L) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val currentId = if (picked in byId && picked in alive) picked else waiting.firstOrNull() ?: 0L
    val r = byId[currentId]
    val done = alive.count { it in t.done }

    fun finish(state: Int) {
        vm.markTask(t.id, currentId, state)
        // move on to the next waiting account after this one
        val at = alive.indexOf(currentId)
        val rest = waiting.filter { it != currentId }
        picked = rest.firstOrNull { alive.indexOf(it) > at } ?: rest.firstOrNull() ?: 0L
    }

    GlassPage(t.name, { vm.taskId = 0L }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                LinearProgressIndicator(progress = { if (alive.isEmpty()) 0f else done.toFloat() / alive.size },
                    modifier = Modifier.fillMaxWidth().height(8.dp))
                Text("$done done • ${waiting.size} waiting • ${alive.count { it in t.skipped }} skipped",
                    style = MaterialTheme.typography.labelMedium)
                if (t.note.isNotBlank()) Text(t.note, Modifier.padding(top = 6.dp), fontWeight = FontWeight.SemiBold)
            }
            if (r == null) item {
                Empty(if (done == alive.size) "All done" else "Nothing waiting", "Finished accounts are marked as reviewed.")
                if (alive.any { it in t.skipped }) Button({ vm.resetTaskSkips(t.id) }, Modifier.fillMaxWidth()) { Text("Bring back skipped") }
            } else item {
                val vals = values.filter { it.accountId == r.id }
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlatformIcon(r.platform, 56.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.a.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(r.platform + if (r.a.email.isNotEmpty()) "  •  ${r.a.email}" else "", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (r.gaps.isNotEmpty()) Text("Missing: ${r.gaps.joinToString(", ")}", color = Bad, style = MaterialTheme.typography.bodySmall)
                    if (r.a.notes.isNotBlank()) Text(r.a.notes, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val copies = listOf("email" to r.a.email, "username" to r.x(USER_CARD), "phone" to r.x(PHONE_CARD)) +
                            cardsFor(r.a.typeId, cards).filter { it.sensitive }
                                .map { c -> c.name to vals.filter { it.cardId == c.id }.joinToString(", ") { it.value } }
                        copies.filter { it.second.isNotBlank() }.forEach { (label, v) ->
                            AssistChip({ copySecret(ctx, v, "Copied $label") }, { Text("Copy $label") })
                        }
                        AssistChip({
                            (ctx as? MainActivity)?.skipLock = true
                            openWeb(ctx, r.x(URL_CARD).ifEmpty { Catalog.website(r.platform) })
                        }, { Text("Open website") })
                        AssistChip({ picked = r.id; vm.browse = alive; vm.openId = r.id }, { Text("Edit details") })
                    }
                    Text(if (r.id in t.done) "Already done" else if (r.id in t.skipped) "Skipped earlier" else "Waiting",
                        style = MaterialTheme.typography.labelSmall)
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton({ finish(2) }, Modifier.weight(1f).height(54.dp)) { Text("Skip") }
                    Button({ finish(1) }, Modifier.weight(2f).height(54.dp)) { Text("Done, next") }
                }
                if (r.id in t.done) TextButton({ vm.markTask(t.id, r.id, 0) }) { Text("Mark as not done") }
            }
            item { SectionHeader("All accounts (${alive.size})", if (showAll) "Hide" else "Show") { showAll = !showAll } }
            if (showAll) items(alive, key = { it }) { id ->
                val x = byId[id]
                if (x != null) Row(Modifier.fillMaxWidth().clickable { picked = id }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (id in t.done) "✓" else if (id in t.skipped) "↷" else "○", Modifier.width(26.dp),
                        color = if (id in t.done) Good else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(x.a.name + "  " + x.a.email, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (id == currentId) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
