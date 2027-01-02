@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Rename, merge and remove folders, tags and platforms across every account. */
@Composable
fun OrganizeScreen(vm: AppVM, goAccounts: () -> Unit) {
    BackHandler { vm.screen = "" }
    val recs by vm.index.collectAsState()
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var q by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    val kinds = listOf("Folders", "Tags", "Platforms")
    val items = remember(recs, mode) {
        Analysis.tally(when (mode) {
            0 -> recs.map { it.folder }
            1 -> recs.flatMap { it.tags }
            else -> recs.map { it.platform }
        })
    }
    val shown = items.filter { it.first.contains(q.trim(), true) }

    fun rename(old: String, new: String) {
        when (mode) {
            0 -> vm.renameEverywhere(FOLDER_CARD, old, new)
            1 -> vm.renameEverywhere(TAG_CARD, old, new)
            else -> vm.setPlatform(recs.filter { it.platform.equals(old, true) }.map { it.id }, new, "Rename platform \"$old\"")
        }
    }

    GlassPage("Organize", { vm.screen = "" }) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item() {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(Modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            kinds.forEachIndexed { i, l -> FilterChip(mode == i, { mode = i; q = "" }, { Text(l) }) }
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Search ${items.size} ${kinds[mode].lowercase()}") })
                }
            }
            if (shown.isEmpty()) item {
                Empty("Nothing here", if (mode == 2) "Add accounts first." else "Select accounts and use Edit to add ${kinds[mode].lowercase()}.")
            }
            items(shown, key = { it.first.lowercase() }) { (name, count) ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (mode == 2) { PlatformIcon(name, 30.dp); Spacer(Modifier.width(10.dp)) }
                        Text(if (mode == 1) "#$name" else name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$count", color = MaterialTheme.colorScheme.primary)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip({
                            val key = if (mode == 0) "folder" else if (mode == 1) "tag" else "platform"
                            val ids = recs.filter {
                                if (mode == 0) it.folder.equals(name, true)
                                else if (mode == 1) it.tags.any { t -> t.equals(name, true) }
                                else it.platform.equals(name, true)
                            }.map { it.id }
                            vm.focusOn("$key: $name", ids); goAccounts()
                        }, { Text("View") })
                        AssistChip({ renaming = name }, { Text("Rename / merge") })
                        if (mode != 2) AssistChip({ removing = name }, { Text("Remove") })
                    }
                }
            }
        }
    }
    renaming?.let { old ->
        NameDialog("Rename \"$old\" (use an existing name to merge)", old, { renaming = null }) { new ->
            if (new.isBlank()) "Name is required" else { if (new.trim() != old) rename(old, new.trim()); null }
        }
    }
    removing?.let { old ->
        ConfirmDialog("Remove \"$old\"?", "It is taken off every account. The accounts themselves stay. You can undo this.",
            "Remove", { removing = null }) { rename(old, "") }
    }
}

@Composable
fun TrashPage(vm: AppVM, onBack: () -> Unit) {
    val archived by vm.archived.collectAsState()
    val values by vm.values.collectAsState()
    val deletedAt = remember(values) {
        values.filter { it.cardId == TRASH_CARD }.associate { it.accountId to (it.value.toLongOrNull() ?: 0L) }
    }
    val list = archived.filter { it.id in deletedAt }.sortedByDescending { deletedAt[it.id] }
    var forever by remember { mutableStateOf<List<Long>>(emptyList()) }
    val now = remember { System.currentTimeMillis() }
    GlassPage("Trash (${list.size})", onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item() {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Items are deleted for good after $TRASH_DAYS days.", Modifier,
            style = MaterialTheme.typography.bodySmall)
        if (list.isNotEmpty()) Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ vm.restoreAccounts(list.map { it.id }) }) { Text("Restore all") }
            OutlinedButton({ forever = list.map { it.id } }) { Text("Empty trash", color = Bad) }
        }
        if (list.isEmpty()) Empty("Trash is empty", "Deleted accounts appear here.")
                }
            }
            items(list, key = { it.id }) { a ->
                val left = TRASH_DAYS - ((now - (deletedAt[a.id] ?: now)) / 86_400_000L)
                Panel {
                    Text(a.name, fontWeight = FontWeight.Bold)
                    if (a.email.isNotEmpty()) Text(a.email, style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${left.coerceAtLeast(0)} days left", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                        TextButton({ vm.restoreAccounts(listOf(a.id)) }) { Text("Restore") }
                        TextButton({ forever = listOf(a.id) }) { Text("Delete forever", color = Bad) }
                    }
                }
            }
        }
    }
    if (forever.isNotEmpty()) ConfirmDialog("Delete ${forever.size} forever?", "This cannot be undone.", "Delete forever",
        { forever = emptyList() }) {
        val ids = forever
        vm.deleteForever(ids)
    }
}

@Composable
fun ActivityPage(vm: AppVM, onBack: () -> Unit) {
    val logs by vm.allLogs.collectAsState()
    var q by remember { mutableStateOf("") }
    var clear by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("MMM d, yyyy  HH:mm", Locale.getDefault()) }
    val shown = logs.filter { it.text.contains(q.trim(), true) }
    GlassPage("Activity log", onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item() {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier, verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, label = { Text("Search activity") })
            TextButton({ clear = true }, enabled = logs.isNotEmpty()) { Text("Clear") }
        }
        if (shown.isEmpty()) Empty("No activity", "Changes you make are listed here.")
                }
            }
            items(shown, key = { it.id }) { l -> ActivityRow(vm, l, fmt.format(Date(l.ts))) }
        }
    }
    if (clear) ConfirmDialog("Clear activity log?", "Only the history list is removed. Your accounts stay.", "Clear",
        { clear = false }) { vm.clearActivity() }
}
