@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Toolbar(vm: AppVM, visibleIds: List<Long>) {
    var bulk by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var task by remember { mutableStateOf<List<Long>>(emptyList()) }
    var trash by remember { mutableStateOf<List<Long>>(emptyList()) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    fun picked(): List<Rec> {
        val ids = vm.selected.toHashSet()
        return vm.index.value.filter { it.id in ids }
    }
    fun copy(mode: Int) {
        val text = Analysis.asText(picked(), mode)
        if (text.length > 200_000) Toast.makeText(ctx, "Too large to copy. Use Export CSV instead.", Toast.LENGTH_LONG).show()
        else copySecret(ctx, text, "Copied ${vm.selected.size} accounts")
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val csv = Csv.export(picked())
            val ok = runCatching {
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(csv.toByteArray()) } }
            }.isSuccess
            Toast.makeText(ctx, if (ok) "Exported" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }

    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        if (vm.selected.isEmpty()) {
            TextButton({ vm.selected.addAll(visibleIds) }, enabled = visibleIds.isNotEmpty()) { Text("Select all") }
        } else {
            Text("${vm.selected.size} selected", style = MaterialTheme.typography.labelMedium)
            TextButton({ bulk = true }) { Text("Edit") }
            Box {
                Act(Lucide.More, "More actions") { menu = true }
                GlassDropdown(menu, { menu = false }) {
                    fun close(block: () -> Unit): () -> Unit = { menu = false; block() }
                    GlassItem("Select all shown (${visibleIds.size})", onClick = close {
                        val have = vm.selected.toHashSet()
                        vm.selected.addAll(visibleIds.filter { it !in have })
                    })
                    GlassItem("Invert selection", onClick = close {
                        val have = vm.selected.toHashSet()
                        vm.selected.clear()
                        vm.selected.addAll(visibleIds.filter { it !in have })
                    })
                    GlassItem("Work through one by one", onClick = close { task = vm.selected.toList() })
                    GlassItem("Add to favorites", onClick = close { vm.setMeta(vm.selected.toList(), FAV_CARD, "1", "Favorite") })
                    GlassDivider()
                    GlassItem("Copy emails", onClick = close { copy(0) })
                    GlassItem("Copy logins", onClick = close { copy(1) })
                    GlassItem("Copy full lines", onClick = close { copy(2) })
                    GlassItem("Share as text", onClick = close { shareText(ctx, Analysis.asText(picked(), 2)) })
                    GlassItem("Export CSV", onClick = close {
                        (ctx as? MainActivity)?.skipLock = true
                        export.launch("accora-selected.csv")
                    })
                    GlassDivider()
                    GlassItem("Archive", onClick = close { vm.bulkArchive(vm.selected.toList()) })
                    GlassItem("Move to Trash", color = Bad, onClick = close { trash = vm.selected.toList() })
                }
            }
            Act(Lucide.X, "Clear selection") { vm.selected.clear() }
        }
    }
    if (bulk) BulkDialog(vm) { bulk = false }
    if (task.isNotEmpty()) TaskDialog(vm, task, "Task " + dateAfter(0), "") { task = emptyList() }
    if (trash.isNotEmpty()) ConfirmDialog("Move ${trash.size} to Trash?", "You can restore them for $TRASH_DAYS days.", "Move to Trash",
        { trash = emptyList() }) {
        val ids = trash
        vm.bulkDelete(ids)
    }
}

@Composable
fun BulkDialog(vm: AppVM, onDismiss: () -> Unit) {
    val accounts by vm.accounts.collectAsState()
    val cards by vm.cards.collectAsState()
    val ids = vm.selected.toList()
    val idSet = ids.toHashSet()
    val typeIds = accounts.filter { it.id in idSet }.map { it.typeId }.toSet()
    val usable = cards.filter { it.typeId in typeIds || it.typeId == COMMON_TYPE }
    var field by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var append by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val card = usable.firstOrNull { "card:${it.id}" == field }
    val choice = card != null && (card.inputType == "DROPDOWN" || card.inputType == "MULTI")
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Edit ${ids.size} accounts") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(field == "purpose", { field = "purpose"; value = ""; append = false }, { Text("Purpose") })
                    FilterChip(field == "tags", { field = "tags"; value = ""; append = true }, { Text("Tags") })
                    usable.forEach { c ->
                        FilterChip(field == "card:${c.id}", {
                            field = "card:${c.id}"; value = if (c.inputType == "TOGGLE") "1" else ""; append = false
                        }, { Text(c.name) })
                    }
                }
                if (field.isNotEmpty()) {
                    when {
                        card?.inputType == "TOGGLE" -> SwitchRow("On", value == "1") { value = if (it) "1" else "0" }
                        choice -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val cur = value.split(",").filter { it.isNotEmpty() }
                            card!!.options.split(",").filter { it.isNotEmpty() }.forEach { o ->
                                FilterChip(o in cur, {
                                    value = if (card.inputType == "MULTI") (if (o in cur) cur - o else cur + o).joinToString(",")
                                    else if (o in cur) "" else o
                                }, { Text(o) })
                            }
                        }
                        else -> OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(if (card == null) (if (field == "tags") "Tags (comma separated)" else "Purpose") else card.name + if (card.multiple) " (comma separated)" else "") })
                    }
                    if (field == "tags" || (card != null && (card.multiple || card.inputType == "MULTI"))) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(!append, { append = false }, { Text("Replace") })
                        FilterChip(append, { append = true }, { Text("Add to existing") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ err = vm.bulkSet(ids, field, value, append); if (err == null) onDismiss() }) { Text("Apply") }
                        OutlinedButton({ err = vm.bulkSet(ids, field, "", false, true); if (err == null) onDismiss() }) { Text("Clear value") }
                    }
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                HorizontalDivider()
                Text("Organise", style = MaterialTheme.typography.labelLarge)
                BulkMeta(vm, ids) { onDismiss() }
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ vm.markReviewed(ids); onDismiss() }) { Text("Mark reviewed") }
                    OutlinedButton({ vm.bulkArchive(ids); onDismiss() }) { Text("Archive") }
                    OutlinedButton({ confirmDelete = true }) { Text("Trash", color = Bad) }
                }
                if (confirmDelete) {
                    Text("Move ${ids.size} accounts to Trash? You can restore them for $TRASH_DAYS days.", color = MaterialTheme.colorScheme.error)
                    Button({ vm.bulkDelete(ids); onDismiss() }) { Text("Confirm") }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } })
}

/** Favorite, status, priority, folder, platform and type for many accounts at once. */
@Composable
fun BulkMeta(vm: AppVM, ids: List<Long>, done: () -> Unit) {
    var text by remember { mutableStateOf("") }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip({ vm.setMeta(ids, FAV_CARD, "1", "Favorite"); done() }, { Text("★ Favorite") })
        AssistChip({ vm.setMeta(ids, FAV_CARD, "", "Unfavorite"); done() }, { Text("Unfavorite") })
    }
    Text("Status", style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        STATUSES.forEach { s -> AssistChip({ vm.setMeta(ids, STATUS_CARD, if (s == "Active") "" else s, "Status $s"); done() }, { Text(s) }) }
    }
    Text("Priority", style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PRIORITIES.forEach { s -> AssistChip({ vm.setMeta(ids, PRIORITY_CARD, if (s == "Normal") "" else s, "Priority $s"); done() }, { Text(s) }) }
    }
    Text("Remind me", style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Tomorrow" to 1, "In 1 week" to 7, "In 1 month" to 30, "In 3 months" to 90).forEach { (l, d) ->
            AssistChip({ vm.setReminder(ids, dateAfter(d), ""); done() }, { Text(l) })
        }
        AssistChip({ vm.setReminder(ids, "", ""); done() }, { Text("Clear") })
    }
    var picking by remember { mutableStateOf(false) }
    OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) { Text("Move to a platform…") }
    if (picking) PlatformPicker({ picking = false }) { n, _ -> vm.setPlatform(ids, n, "Platform $n"); picking = false; done() }
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Folder or platform name") })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ vm.setMeta(ids, FOLDER_CARD, text, "Folder"); done() }) { Text("Set folder") }
        OutlinedButton({ vm.setPlatform(ids, text, "Platform"); done() }, enabled = text.isNotBlank()) { Text("Set platform") }
    }
}
