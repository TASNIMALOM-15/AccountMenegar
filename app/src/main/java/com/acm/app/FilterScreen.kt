@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.ui.unit.sp
import com.acm.app.perfectui.GlassIconButton
import com.acm.app.perfectui.BlurHeader
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

private val BASIC = setOf("name", "email", "purpose")

@Composable
fun FilterScreen(vm: AppVM, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val accounts by vm.accounts.collectAsState()
    val values by vm.values.collectAsState()
    val allCards by vm.allCards.collectAsState()
    val types by vm.allTypes.collectAsState()
    val vals = remember(values) {
        values.sortedBy { it.position }.groupBy { it.accountId to it.cardId }.mapValues { e -> e.value.map { it.value } }
    }
    val byId = remember(allCards) { allCards.associateBy { it.id } }
    val res = accounts.filter { FilterEngine.matches(it, vm.conds, vm.matchAll, byId, vals) }
    val refCards = vm.conds.filter { it.field.startsWith("card:") }
        .mapNotNull { byId[it.field.substring(5).toLongOrNull()] }.distinct()
    val refBasic = vm.conds.map { it.field }.filter { it in BASIC }.distinct()
    var adding by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }

    fun label(c: Cond): String {
        val f = when (c.field) { "type" -> "Platform"; "name" -> "Name"; "email" -> "Email"; "purpose" -> "Purpose"; "tag" -> "Tag"; "folder" -> "Folder"; "status" -> "Status"; "score" -> "Health score"; "stale" -> "Days since review"
            else -> byId[c.field.substring(5).toLongOrNull()]?.name ?: "?" }
        val v = if (c.field == "type") types.firstOrNull { it.id.toString() == c.value }?.name ?: c.value else c.value
        return "$f ${OP_LABEL[c.op] ?: c.op}" + if (v.isNotEmpty()) " $v" else ""
    }

    BlurHeader(header = {
        Row(Modifier.fillMaxWidth().height(72.dp).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(onBack) { Icon(Lucide.ArrowLeft, "Back") }
            if (vm.selected.isEmpty()) Text("Advanced filters", Modifier.padding(start = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Box(Modifier.weight(1f)) { Toolbar(vm, res.map { it.id }) }
        }
    }) {
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            fun quick(c: Cond) { vm.conds.clear(); vm.conds.add(c); vm.matchAll = true }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Weak security" to Cond("score", "lt", "50"), "Not checked 6 months" to Cond("stale", "gt", "180"),
                    "No email" to Cond("email", "missing")).forEach { (t, c) -> ElevatedAssistChip({ quick(c) }, { Text(t) }) }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(vm.matchAll, { vm.matchAll = true }, { Text("Match ALL") })
                FilterChip(!vm.matchAll, { vm.matchAll = false }, { Text("Match ANY") })
            }
        }
        itemsIndexed(vm.conds.toList()) { i, c ->
            AssistChip({ vm.conds.removeAt(i) }, { Text(label(c)) },
                trailingIcon = { Icon(Lucide.X, "Remove condition", Modifier.size(16.dp)) })
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                Button({ adding = true }) { Icon(Lucide.Plus, null); Spacer(Modifier.width(4.dp)); Text("Condition") }
                if (vm.conds.isNotEmpty()) {
                    TextButton({ vm.conds.clear() }) { Text("Clear") }
                    TextButton({ saving = true }) { Text("Save preset") }
                }
                TextButton({ showPresets = true }) { Text("Presets") }
            }
        }
        item { Text("${res.size} of ${accounts.size} accounts", style = MaterialTheme.typography.labelLarge) }
        if (res.isEmpty()) item { Text("No accounts match. Remove a condition or try Match ANY.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(res, key = { it.id }) { a ->
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Checkbox(vm.selected.contains(a.id), { vm.toggleSel(a.id) })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${a.name}  •  ${types.firstOrNull { it.id == a.typeId }?.name ?: ""}", fontWeight = FontWeight.Bold)
                if (refBasic.isEmpty()) {
                    if (a.email.isNotEmpty()) Text(a.email, style = MaterialTheme.typography.bodySmall)
                    if (a.purpose.isNotEmpty()) Text(a.purpose, style = MaterialTheme.typography.bodySmall)
                }
                refBasic.forEach { f ->
                    InlineText(f.replaceFirstChar { it.uppercase() },
                        when (f) { "name" -> a.name; "email" -> a.email; else -> a.purpose }) { vm.updateBasics(a, f, it) }
                }
                refCards.filter { it.typeId == a.typeId || it.typeId == COMMON_TYPE }.forEach { InlineCard(it, a, vals[a.id to it.id] ?: emptyList(), vm) }
                if (refBasic.isEmpty() && refCards.isEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    cardsFor(a.typeId, allCards).filter { it.inputType == "TOGGLE" }.forEach { c ->
                        val on = vals[a.id to c.id]?.contains("1") == true
                        Text("${c.name} ${if (on) "✓" else "✗"}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            }
            }
        }
    }
    }
    if (adding) AddCondDialog(vm) { adding = false }
    if (saving) NameDialog("Save filter preset", "", { saving = false }) { vm.savePreset(it) }
    if (showPresets) {
        val allPresets by vm.presets.collectAsState()
        val presets = allPresets.filter { Meta.kind(it).isEmpty() }
        AlertDialog(onDismissRequest = { showPresets = false }, title = { Text("Saved presets") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (presets.isEmpty()) Text("No presets yet")
                    presets.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ vm.applyPreset(p); showPresets = false }, Modifier.weight(1f)) { Text(p.name) }
                            Act(Lucide.X, "Delete") { vm.deletePreset(p) }
                        }
                    }
                }
            },
            confirmButton = { TextButton({ showPresets = false }) { Text("Close") } })
    }
}

@Composable
fun InlineText(label: String, initial: String, sensitive: Boolean = false, lines: Int = 1, onSave: (String) -> String?) {
    var t by remember(initial) { mutableStateOf(initial) }
    val ctx = LocalContext.current
    val typed by rememberUpdatedState(t)
    val stored by rememberUpdatedState(initial)
    val save by rememberUpdatedState(onSave)
    DisposableEffect(Unit) {
        onDispose {
            if (typed != stored) save(typed)?.let { Toast.makeText(ctx, "$label not saved: $it", Toast.LENGTH_LONG).show() }
        }
    }
    var err by remember { mutableStateOf<String?>(null) }
    var reveal by remember { mutableStateOf(false) }
    OutlinedTextField(t, { t = it; err = null }, Modifier.fillMaxWidth(), label = { Text(label) },
        singleLine = lines == 1, minLines = lines, isError = err != null, supportingText = err?.let { { Text(it) } },
        visualTransformation = if (sensitive && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (t != initial || sensitive) ({
            Row {
                if (sensitive) IconButton({ reveal = !reveal }) { Icon(if (reveal) Lucide.EyeOff else Lucide.Eye, "Show or hide") }
                if (t != initial) IconButton({ err = onSave(t) }) { Icon(Lucide.Check, "Save") }
            }
        }) else null)
}

@Composable
fun InlineCard(c: InputCard, a: Account, cur: List<String>, vm: AppVM) {
    when (c.inputType) {
        "TOGGLE" -> SwitchRow(c.name, cur.contains("1")) { vm.setValues(a.id, c, if (it) "1" else "0") }
        "DROPDOWN", "MULTI" -> Column {
            Text(c.name, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                c.options.split(",").filter { it.isNotEmpty() }.forEach { o ->
                    FilterChip(o in cur, {
                        val n = if (c.inputType == "MULTI") (if (o in cur) cur - o else cur + o)
                        else if (o in cur) emptyList() else listOf(o)
                        vm.setValues(a.id, c, n.joinToString(","))
                    }, { Text(o) })
                }
            }
        }
        else -> InlineText(c.name + if (c.multiple) " (comma separated)" else "", cur.joinToString(", "), c.sensitive) { vm.setValues(a.id, c, it) }
    }
}

@Composable
fun AddCondDialog(vm: AppVM, onDismiss: () -> Unit) {
    val types by vm.types.collectAsState()
    val cards by vm.cards.collectAsState()
    val allValues by vm.values.collectAsState()
    val tagPool = remember(allValues) { allValues.filter { it.cardId == TAG_CARD }.map { it.value }.distinct().sorted() }
    var field by remember { mutableStateOf("") }
    var op by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    val card = if (field.startsWith("card:")) cards.firstOrNull { it.id == field.substring(5).toLongOrNull() } else null
    val choiceTypes = listOf("DROPDOWN", "MULTI")
    val ops = when {
        field.isEmpty() -> emptyList()
        field == "type" -> listOf("is")
        field == "tag" || field == "folder" -> listOf("has", "missing", "is")
        field == "status" -> listOf("is")
        field == "score" || field == "stale" -> listOf("lt", "gt")
        card == null -> listOf("has", "missing", "is", "contains")
        card.inputType == "TOGGLE" -> listOf("on", "off")
        card.inputType == "NUMBER" -> listOf("has", "missing", "is", "gt", "lt")
        card.inputType in choiceTypes -> listOf("has", "missing", "is")
        else -> listOf("has", "missing", "is", "contains")
    }
    val needsValue = op in setOf("is", "contains", "gt", "lt")
    val choices: List<Pair<String, String>>? = when {
        field == "type" -> types.filter { t -> vm.accounts.value.any { it.typeId == t.id } }.map { it.id.toString() to it.name }
        field == "tag" -> tagPool.map { it to it }
        field == "folder" -> allValues.filter { it.cardId == FOLDER_CARD }.map { it.value }.distinct().sorted().map { it to it }
        field == "status" -> STATUSES.map { it to it }
        card != null && card.inputType in choiceTypes ->
            card.options.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { it to it }
        else -> null
    }
    val ready = field.isNotEmpty() && op.isNotEmpty() && (!needsValue || value.isNotBlank())
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add condition") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("type" to "Platform", "name" to "Name", "email" to "Email", "purpose" to "Purpose", "tag" to "Tag", "folder" to "Folder", "status" to "Status", "score" to "Health score", "stale" to "Days since review").forEach { (k, l) ->
                        FilterChip(field == k, { field = k; op = if (k == "type") "is" else ""; value = "" }, { Text(l) })
                    }
                    cards.filter { it.filterable }.forEach { c ->
                        val k = "card:${c.id}"
                        FilterChip(field == k, { field = k; op = if (c.inputType == "TOGGLE") "on" else ""; value = "" },
                            { Text("${c.name} · ${types.firstOrNull { it.id == c.typeId }?.name ?: "All"}") })
                    }
                }
                if (ops.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ops.forEach { o -> FilterChip(op == o, { op = o; value = "" }, { Text(OP_LABEL[o] ?: o) }) }
                }
                if (needsValue) {
                    if (choices != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.forEach { (k, l) -> FilterChip(value == k, { value = k }, { Text(l) }) }
                    } else OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), label = { Text("Value") },
                        singleLine = true, keyboardOptions = KeyboardOptions(
                            keyboardType = if (card?.inputType == "NUMBER" || field == "score" || field == "stale") KeyboardType.Number else KeyboardType.Text))
                }
            }
        },
        confirmButton = {
            TextButton({ vm.conds.add(Cond(field, op, value.trim())); onDismiss() }, enabled = ready) { Text("Add") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}
