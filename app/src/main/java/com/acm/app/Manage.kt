@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val INPUT_TYPES = listOf("TEXT" to "Text", "NUMBER" to "Number", "EMAIL" to "Email", "URL" to "URL",
    "DATE" to "Date", "TOGGLE" to "Toggle", "DROPDOWN" to "Dropdown", "MULTI" to "Multi-select", "LONGTEXT" to "Multi-line")

@Composable
fun Header(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Lucide.ArrowLeft, "Back") }
        Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun Act(icon: ImageVector, desc: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, desc) }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label); Switch(checked, onChange)
    }
}

@Composable
fun MenuRow(t: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically) { Text(t); Icon(Lucide.ChevronRight, null) }
    HorizontalDivider()
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> String?) {
    var v by remember { mutableStateOf(initial) }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(v, { v = it }, singleLine = true, label = { Text("Name") })
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ val e = onSave(v); if (e == null) onDismiss() else err = e }) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

@Composable
fun <T> ReorderPage(source: List<T>, keyOf: (T) -> Long, onCommit: (List<T>) -> Unit, modifier: Modifier = Modifier,
                    footer: LazyListScope.() -> Unit = {}, row: @Composable (T, Modifier, Boolean) -> Unit) {
    var local by remember(source) { mutableStateOf(source) }
    val ls = rememberLazyListState()
    val rs = rememberReorderableLazyListState(ls) { from, to ->
        val fi = local.indexOfFirst { keyOf(it) == from.key }
        val ti = local.indexOfFirst { keyOf(it) == to.key }
        if (fi >= 0 && ti >= 0) local = local.toMutableList().apply { add(ti, removeAt(fi)) }
    }
    LazyColumn(modifier, state = ls, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(local, key = { keyOf(it) }) { item ->
            ReorderableItem(rs, key = keyOf(item)) { dragging ->
                row(item, Modifier.longPressDraggableHandle(onDragStopped = { onCommit(local) }), dragging)
            }
        }
        footer()
    }
}

@Composable
fun ManageRow(handle: Modifier, dragging: Boolean, content: @Composable RowScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = if (dragging) 8.dp else 0.dp) {
        Row(handle.fillMaxWidth().padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
fun TypesManager(vm: AppVM, onBack: () -> Unit) {
    val all by vm.allTypes.collectAsState()
    val p = vm.prefs
    val active = all.filter { !it.archived }
    val arch = all.filter { it.archived }
    var renaming by remember { mutableStateOf<AccountType?>(null) }
    var iconFor by remember { mutableStateOf<AccountType?>(null) }
    var adding by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header("Account Types", onBack)
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({ adding = true }) { Icon(Lucide.Plus, null); Spacer(Modifier.width(6.dp)); Text("New type") }
            Text("Hold & drag to reorder. Tap icon to change it.", style = MaterialTheme.typography.labelSmall)
        }
        ReorderPage(active, { it.id }, { l -> vm.reorderTypes(l.map { it.id }) }, Modifier.weight(1f), footer = {
            if (arch.isNotEmpty()) {
                item { Text("Hidden", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge) }
                items(arch, key = { it.id }) { t ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TypeIcon(t, p, 28.dp); Spacer(Modifier.width(10.dp))
                        Text(t.name, Modifier.weight(1f))
                        Act(Lucide.EyeOff, "Show") { vm.setTypeArchived(t, false) }
                    }
                }
            }
        }) { t, handle, dragging ->
            ManageRow(handle, dragging) {
                Icon(Lucide.Grip, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.padding(horizontal = 10.dp).clickable { iconFor = t }) { TypeIcon(t, p, 30.dp) }
                Text(t.name, Modifier.weight(1f))
                Act(Lucide.Pencil, "Rename") { renaming = t }
                Act(Lucide.Eye, "Hide") { vm.setTypeArchived(t, true) }
            }
        }
    }
    if (adding) NewTypeDialog(vm, all.filter { !it.archived }) { adding = false }
    renaming?.let { t -> NameDialog("Rename account type", t.name, { renaming = null }) { vm.renameType(t, it) } }
    iconFor?.let { IconPickerDialog(it, p) { iconFor = null } }
}

private fun summary(c: InputCard) = listOfNotNull(
    INPUT_TYPES.firstOrNull { it.first == c.inputType }?.second,
    "Required".takeIf { c.required }, "Multiple".takeIf { c.multiple },
    "Sensitive".takeIf { c.sensitive }, "Not filterable".takeIf { !c.filterable }
).joinToString(" • ")

@Composable
fun CardsManager(vm: AppVM, onBack: () -> Unit) {
    val types by vm.types.collectAsState()
    val all by vm.allCards.collectAsState()
    var tid by remember { mutableLongStateOf(vm.typeId) }
    if (types.isNotEmpty() && types.none { it.id == tid }) tid = types.first().id
    val mine = all.filter { it.typeId == tid }
    val active = mine.filter { !it.archived }
    val arch = mine.filter { it.archived }
    var editing by remember { mutableStateOf<InputCard?>(null) }
    var copyDlg by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header("Input Cards", onBack)
        FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            types.forEach { t -> FilterChip(tid == t.id, { tid = t.id }, { Text(t.name) }, leadingIcon = { TypeIcon(t, vm.prefs, 18.dp) }) }
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({ editing = InputCard(typeId = tid, name = "") }) { Icon(Lucide.Plus, null); Spacer(Modifier.width(6.dp)); Text("New card") }
            OutlinedButton({ copyDlg = true }) { Text("Copy from…") }
            Text("Hold & drag", style = MaterialTheme.typography.labelSmall)
        }
        ReorderPage(active, { it.id }, { l -> vm.reorderCards(l.map { it.id }) }, Modifier.weight(1f), footer = {
            if (arch.isNotEmpty()) {
                item { Text("Hidden (data is kept)", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge) }
                items(arch, key = { it.id }) { c ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, Modifier.weight(1f))
                        Act(Lucide.EyeOff, "Show") { vm.setCardArchived(c, false) }
                    }
                }
            }
        }) { c, handle, dragging ->
            ManageRow(handle, dragging) {
                Icon(Lucide.Grip, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(c.name, fontWeight = FontWeight.Bold)
                    Text(summary(c), style = MaterialTheme.typography.labelSmall)
                }
                Act(Lucide.Pencil, "Edit") { editing = c }
                Act(Lucide.Eye, "Hide") { vm.setCardArchived(c, true) }
            }
        }
    }
    editing?.let { CardEditorDialog(it, vm) { editing = null } }
    if (copyDlg) AlertDialog(onDismissRequest = { copyDlg = false }, title = { Text("Copy cards from") },
        text = {
            Column { Text("Adds the other type's cards here (existing names are skipped).", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.filter { it.id != tid }.forEach { t ->
                        FilterChip(false, { vm.copyCards(t.id, tid); copyDlg = false }, { Text(t.name) }, leadingIcon = { TypeIcon(t, vm.prefs, 18.dp) })
                    }
                }
            }
        },
        confirmButton = { TextButton({ copyDlg = false }) { Text("Cancel") } })
}

@Composable
fun NewTypeDialog(vm: AppVM, types: List<AccountType>, onDismiss: () -> Unit) {
    var n by remember { mutableStateOf("") }
    var from by remember { mutableStateOf<Long?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("New account type") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(n, { n = it }, singleLine = true, label = { Text("Name") })
                Text("Copy input cards from (optional)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.forEach { t -> FilterChip(from == t.id, { from = if (from == t.id) null else t.id }, { Text(t.name) }, leadingIcon = { TypeIcon(t, vm.prefs, 18.dp) }) }
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ val e = vm.addType(n, from); if (e == null) onDismiss() else err = e }) { Text("Create") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

@Composable
fun CardEditorDialog(card: InputCard, vm: AppVM, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(card.name) }
    var type by remember { mutableStateOf(card.inputType) }
    var def by remember { mutableStateOf(card.defaultValue) }
    var req by remember { mutableStateOf(card.required) }
    var multi by remember { mutableStateOf(card.multiple) }
    var opts by remember { mutableStateOf(card.options) }
    var filt by remember { mutableStateOf(card.filterable) }
    var sens by remember { mutableStateOf(card.sensitive) }
    var scored by remember { mutableStateOf(card.scored) }
    var touched by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val isNew = card.id == 0L
    LaunchedEffect(name) { if (isNew && !touched) scored = isScoreName(name) }
    val canMulti = type in listOf("TEXT", "NUMBER", "EMAIL", "URL", "DATE")
    val hasOptions = type == "DROPDOWN" || type == "MULTI"
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New input card" else "Edit input card") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Card name") }, singleLine = true)
                if (isNew) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        INPUT_TYPES.forEach { (k, l) -> FilterChip(type == k, { type = k }, { Text(l) }) }
                    }
                } else Text("Input type: ${INPUT_TYPES.first { it.first == type }.second} (locked)",
                    style = MaterialTheme.typography.labelMedium)
                if (type == "TOGGLE") SwitchRow("On by default", def == "1") { def = if (it) "1" else "0" }
                else if (!hasOptions) OutlinedTextField(def, { def = it }, Modifier.fillMaxWidth(),
                    label = { Text("Default value") }, singleLine = true)
                if (hasOptions) OutlinedTextField(opts, { opts = it }, Modifier.fillMaxWidth(),
                    label = { Text("Options (comma separated)") })
                if (type != "TOGGLE") SwitchRow("Required", req) { req = it }
                if (canMulti) SwitchRow("Multiple values", multi) { multi = it }
                SwitchRow("Filterable", filt) { filt = it }
                SwitchRow("Sensitive", sens) { sens = it }
                SwitchRow("Counts toward health score", scored) { scored = it; touched = true }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton({
                val e = vm.saveCard(card.copy(name = name, inputType = type, defaultValue = def.trim(),
                    required = req && type != "TOGGLE", multiple = multi && canMulti,
                    options = opts, filterable = filt, sensitive = sens, scored = scored))
                if (e == null) onDismiss() else err = e
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}
