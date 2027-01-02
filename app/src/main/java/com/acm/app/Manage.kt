@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.ui.graphics.Color
import com.acm.app.perfectui.SettingsTopBar
import com.acm.app.perfectui.LocalIsDark
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
fun Header(title: String, onBack: () -> Unit) = SettingsTopBar(title, onBack)

@Composable
fun Act(icon: ImageVector, desc: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, desc) }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp)); Switch(checked, onChange, colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White, checkedTrackColor = Color(0xFFCCFF00), checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
            uncheckedTrackColor = if (LocalIsDark.current) Color(0xFF3A3A40) else Color(0xFFC9CCD2)))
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
                    footer: LazyListScope.() -> Unit = {}, header: LazyListScope.() -> Unit = {},
                    padding: PaddingValues = PaddingValues(12.dp), row: @Composable (T, Modifier, Boolean) -> Unit) {
    var local by remember(source) { mutableStateOf(source) }
    val ls = rememberLazyListState()
    val rs = rememberReorderableLazyListState(ls) { from, to ->
        val fi = local.indexOfFirst { keyOf(it) == from.key }
        val ti = local.indexOfFirst { keyOf(it) == to.key }
        if (fi >= 0 && ti >= 0) local = local.toMutableList().apply { add(ti, removeAt(fi)) }
    }
    LazyColumn(modifier, state = ls, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        header()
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

private fun summary(c: InputCard) = listOfNotNull(
    INPUT_TYPES.firstOrNull { it.first == c.inputType }?.second,
    "Required".takeIf { c.required }, "Multiple".takeIf { c.multiple },
    "Sensitive".takeIf { c.sensitive }, "Not filterable".takeIf { !c.filterable }
).joinToString(" • ")

@Composable
fun CardsManager(vm: AppVM, onBack: () -> Unit) {
    val types by vm.types.collectAsState()
    val all by vm.allCards.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val used = remember(types, accounts, vm.fieldsFor) {
        val ids = accounts.map { it.typeId }.toHashSet()
        types.filter { it.id in ids || it.id == vm.fieldsFor }
    }
    val current = types.firstOrNull { it.id == vm.fieldsFor }
    LaunchedEffect(used, current == null) { if (current == null) used.firstOrNull()?.let { vm.fieldsFor = it.id } }
    val tid = current?.id ?: 0L
    val mine = all.filter { it.typeId == tid && tid != 0L }
    val active = mine.filter { !it.archived }
    val arch = mine.filter { it.archived }
    var editing by remember { mutableStateOf<InputCard?>(null) }
    var copyDlg by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    if (picking) PlatformPicker({ picking = false }) { n, _ ->
        vm.preparePlatform(n) { vm.fieldsFor = it }
        picking = false
    }
    GlassPage("Fields of each platform", onBack) {
        ReorderPage(active, { it.id }, { l -> vm.reorderCards(l.map { it.id }) }, Modifier.fillMaxSize().imePadding(), padding = pagePadding(12.dp), header = {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip({ picking = true }, { Text("Search platform") }, leadingIcon = { Icon(Lucide.Plus, null) })
            used.forEach { t -> FilterChip(tid == t.id, { vm.fieldsFor = t.id }, { Text(t.name) }, leadingIcon = { PlatformIcon(t.name, 18.dp) }) }
        }
        if (current == null) Text("Search and pick a platform to set its fields.", Modifier.padding(4.dp))
        else {
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({ editing = InputCard(typeId = tid, name = "") }) { Icon(Lucide.Plus, null); Spacer(Modifier.width(6.dp)); Text("New field") }
            OutlinedButton({ copyDlg = true }) { Text("Copy from…") }
        }
        val names = mine.map { it.name.lowercase() }.toHashSet()
        val more = Fields.library.filter { it.name.lowercase() !in names }
        if (more.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            more.forEach { f ->
                AssistChip({
                    vm.saveCard(InputCard(typeId = tid, name = f.name, inputType = f.type, multiple = f.multiple,
                        sensitive = f.sensitive, scored = isScoreName(f.name),
                        sortOrder = (mine.maxOfOrNull { it.sortOrder } ?: -1) + 1))
                }, { Text("+ ${f.name}") })
            }
        }
        val presets by vm.presets.collectAsState()
        Column(Modifier) {
            Text("Log in with", style = MaterialTheme.typography.labelMedium)
            LoginChips(vm, current.name, presets)
        }
        Text("Tap the eye to remove a field, hold and drag to reorder", Modifier,
            style = MaterialTheme.typography.labelSmall)
        }
                }
            }
        }, footer = {
            if (arch.isNotEmpty()) {
                item { Text("Removed (data is kept, tap to bring back)", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge) }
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
                    if (c.inputType != "TOGGLE" && c.inputType != "DROPDOWN" && c.inputType != "MULTI")
                        Text("You write: e.g. " + fieldExample(c.name, c.inputType), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Act(Lucide.Pencil, "Edit") { editing = c }
                Act(Lucide.Eye, "Hide") { vm.setCardArchived(c, true) }
            }
        }
    }
    editing?.let { CardEditorDialog(it, vm) { editing = null } }
    if (copyDlg) AlertDialog(onDismissRequest = { copyDlg = false }, title = { Text("Copy fields from") },
        text = {
            Column { Text("Adds the other platform's fields here (existing names are skipped).", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    used.filter { it.id != tid }.forEach { t ->
                        FilterChip(false, { vm.copyCards(t.id, tid); copyDlg = false }, { Text(t.name) }, leadingIcon = { PlatformIcon(t.name, 18.dp) })
                    }
                }
            }
        },
        confirmButton = { TextButton({ copyDlg = false }) { Text("Cancel") } })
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
    var advanced by remember { mutableStateOf(false) }
    val isNew = card.id == 0L
    LaunchedEffect(name) { if (isNew && !touched) scored = isScoreName(name) }
    val canMulti = type in listOf("TEXT", "NUMBER", "EMAIL", "URL", "DATE")
    val hasOptions = type == "DROPDOWN" || type == "MULTI"
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New field" else "Edit field") },
        text = {
            val draft = card.copy(name = name, inputType = type, defaultValue = def, required = req && type != "TOGGLE",
                multiple = multi && canMulti, options = opts, filterable = filt, sensitive = sens, scored = scored)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // stays in view while the settings under it scroll
                Column(Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())) { FieldPreview(draft, vm) }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Field name") }, singleLine = true)
                    if (isNew) {
                        Text("What will you write in it?", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            INPUT_TYPES.forEach { (k, l) -> FilterChip(type == k, { if (type != k) { type = k; def = "" } }, { Text(l) }) }
                        }
                    } else Text("Input type: ${INPUT_TYPES.first { it.first == type }.second} (locked)",
                        style = MaterialTheme.typography.labelMedium)
                    Text(typeHelp(type), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (hasOptions) OutlinedTextField(opts, { opts = it }, Modifier.fillMaxWidth(),
                        label = { Text("Options (comma separated)") })
                    if (type != "TOGGLE") OptionRow("Required", "Cannot save while empty", req) { req = it }
                    if (canMulti) OptionRow("Multiple values", "Several values, separated by commas", multi) { multi = it }
                    OptionRow("Sensitive", "Hide it like a password", sens) { sens = it }
                    TextButton({ advanced = !advanced }) { Text(if (advanced) "Fewer options" else "More options") }
                    if (advanced) {
                        if (type == "TOGGLE") OptionRow("On by default", "Starts switched on", def == "1") { def = if (it) "1" else "0" }
                        else if (!hasOptions) OutlinedTextField(def, { def = it }, Modifier.fillMaxWidth(),
                            label = { Text("Default value (filled in for you)") }, singleLine = true)
                        OptionRow("Filterable", "Offer it in Filters", filt) { filt = it }
                        OptionRow("Counts toward health score", "Missing value marks the account weaker", scored) { scored = it; touched = true }
                    }
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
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

private fun typeHelp(type: String) = when (type) {
    "TEXT" -> "Short text, such as a player ID or a hint"
    "NUMBER" -> "Digits only, such as storage in GB"
    "EMAIL" -> "An email address, checked before saving"
    "URL" -> "A web address"
    "DATE" -> "A date written as YYYY-MM-DD"
    "TOGGLE" -> "A simple on / off switch, such as 2FA"
    "DROPDOWN" -> "Pick one from your own list"
    "MULTI" -> "Pick several from your own list"
    else -> "Long text on many lines, such as notes"
}

@Composable
private fun OptionRow(label: String, help: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label)
            Text(help, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}
