@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun Toolbar(vm: AppVM, visibleIds: List<Long>) {
    var bulk by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        if (vm.selected.isEmpty()) {
            TextButton({ vm.selected.addAll(visibleIds) }) { Text("Select all") }
        } else {
            Text("${vm.selected.size} selected", style = MaterialTheme.typography.labelMedium)
            TextButton({ vm.selected.clear(); vm.selected.addAll(visibleIds) }) { Text("All") }
            TextButton({ bulk = true }) { Text("Edit") }
            Act(Lucide.X, "Clear selection") { vm.selected.clear() }
        }
    }
    if (bulk) BulkDialog(vm) { bulk = false }
}

@Composable
fun BulkDialog(vm: AppVM, onDismiss: () -> Unit) {
    val accounts by vm.accounts.collectAsState()
    val cards by vm.cards.collectAsState()
    val ids = vm.selected.toList()
    val typeIds = accounts.filter { it.id in ids }.map { it.typeId }.toSet()
    val usable = cards.filter { it.typeId in typeIds }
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ vm.markReviewed(ids); onDismiss() }) { Text("Mark reviewed") }
                    OutlinedButton({ vm.bulkArchive(ids); onDismiss() }) { Text("Archive") }
                    OutlinedButton({ confirmDelete = true }) { Text("Delete") }
                }
                if (confirmDelete) {
                    Text("Delete ${ids.size} accounts permanently? You can undo right after.", color = MaterialTheme.colorScheme.error)
                    Button({ vm.bulkDelete(ids); onDismiss() }) { Text("Confirm delete") }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } })
}
