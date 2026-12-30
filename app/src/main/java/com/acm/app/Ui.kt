@file:OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppRoot(vm: AppVM) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var morePage by rememberSaveable { mutableIntStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(vm.prefs.startAdd) }
    var lastBack by remember { mutableLongStateOf(0L) }
    LaunchedEffect(vm.requestAdd) { if (vm.requestAdd) { adding = true; vm.requestAdd = false } }
    val ctx = LocalContext.current
    BackHandler {
        when {
            adding -> adding = false
            tab != 0 -> tab = 0
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000) (ctx as? Activity)?.finish()
                else { lastBack = now; Toast.makeText(ctx, "Press back again to exit", Toast.LENGTH_SHORT).show() }
            }
        }
    }
    val icons = listOf(Lucide.Home to "Home", Lucide.Layers to "Accounts", Lucide.Filter to "Filters", Lucide.Users to "Hub", Lucide.Settings to "Settings")
    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
        if (!adding) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            icons.forEachIndexed { i, (ic, d) -> NavigationBarItem(tab == i, { tab = i }, { Icon(ic, d) }, label = { Text(d) }) }
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (adding) Column(Modifier.fillMaxSize()) {
                Header("Quick Add") { adding = false }
                Box(Modifier.weight(1f)) { QuickAdd(vm) }
            } else when (tab) {
                0 -> Home(vm, { tab = 1 }, { tab = 2 }, { adding = true }) { morePage = 7; tab = 4 }
                1 -> AccountList(vm)
                2 -> FilterScreen(vm)
                3 -> Hub(vm)
                else -> MoreScreen(vm, morePage) { morePage = it }
            }
        }
    }
}

@Composable
fun QuickAdd(vm: AppVM) {
    val types by vm.types.collectAsState()
    val allCards by vm.cards.collectAsState()
    val purposes by vm.purposes.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val allValues by vm.values.collectAsState()
    val tagPool = remember(allValues) {
        allValues.filter { it.cardId == TAG_CARD }.groupingBy { it.value }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val linkMatch = findLink(accounts, vm.typeId, vm.email)
    val cards = allCards.filter { it.typeId == vm.typeId }
    val dup = accounts.firstOrNull { a -> a.typeId == vm.typeId &&
        ((vm.email.isNotBlank() && a.email.equals(vm.email.trim(), true)) || (vm.name.isNotBlank() && a.name.equals(vm.name.trim(), true))) }
    val fr = remember { FocusRequester() }
    var editing by remember { mutableStateOf<InputCard?>(null) }
    LaunchedEffect(vm.savedTick, types.isNotEmpty()) { runCatching { fr.requestFocus() } }
    val next = KeyboardOptions(imeAction = ImeAction.Next)

    var picking by remember { mutableStateOf(false) }
    if (picking) PlatformPicker({ picking = false }) { n, c -> vm.name = n; vm.tags = appendTag(vm.tags, c); picking = false }
    var generator by remember { mutableStateOf(false) }
    if (generator) GeneratorSheet { generator = false }
    Column(Modifier.fillMaxSize().imePadding()) {
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${accounts.size} accounts", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Act(Lucide.Undo, "Undo", vm.undoLabel != null) { vm.undo() }
                Act(Lucide.Redo, "Redo", vm.redoLabel != null) { vm.redo() }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                types.forEach { t ->
                    FilterChip(vm.typeId == t.id, { vm.selectType(t.id) }, { Text(t.name) },
                        leadingIcon = { TypeIcon(t, vm.prefs, 18.dp) })
                }
            }
        }
        item { Text("Account", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
        item { OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) { Text("Pick from platform list") } }
        item {
            OutlinedTextField(vm.name, { vm.name = it }, Modifier.fillMaxWidth().focusRequester(fr),
                label = { Text("Account name") }, singleLine = true, keyboardOptions = next)
        }
        item {
            OutlinedTextField(vm.email, { vm.email = it }, Modifier.fillMaxWidth(),
                label = { Text("Email / Username") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
        }
        if (dup != null) item {
            Text("Possible duplicate: ${dup.name} ${dup.email}", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall)
        }
        item {
            OutlinedTextField(vm.purpose, { vm.purpose = it }, Modifier.fillMaxWidth(),
                label = { Text("Purpose") }, singleLine = true, keyboardOptions = next)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                purposes.filter { vm.purpose.isBlank() || (it.contains(vm.purpose, true) && it != vm.purpose) }
                    .take(6).forEach { p -> AssistChip({ vm.purpose = p }, { Text(p) }) }
            }
        }
        item {
            OutlinedTextField(vm.tags, { vm.tags = it }, Modifier.fillMaxWidth(),
                label = { Text("Tags (comma separated)") }, singleLine = true, keyboardOptions = next)
            val cur = vm.tags.split(",").map { it.trim().lowercase() }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tagPool.filter { it.lowercase() !in cur }.take(8).forEach { t -> AssistChip({ vm.tags = appendTag(vm.tags, t) }, { Text("#$t") }) }
            }
        }
        if (linkMatch != null) item { SwitchRow("Link to ${linkMatch.name}", vm.linkAuto) { vm.linkAuto = it } }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Details", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                TextButton({ generator = true }) { Text("Generate password") }
            }
        }
        items(cards, key = { it.id }) { CardInput(it, vm) }
        item {
            TextButton({ editing = InputCard(typeId = vm.typeId, name = "") }) {
                Icon(Lucide.Plus, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add input card")
            }
        }
    }
    vm.error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
    Button({ vm.save() }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(56.dp),
        shape = MaterialTheme.shapes.medium) { Text("Save & Next") }
    }
    editing?.let { CardEditorDialog(it, vm) { editing = null } }
}

@Composable
fun CardInput(c: InputCard, vm: AppVM) {
    when (c.inputType) {
        "TOGGLE" -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(c.name)
            Switch((vm.fields[c.id] ?: c.defaultValue) == "1", { vm.fields[c.id] = if (it) "1" else "0" })
        }
        "DROPDOWN", "MULTI" -> Column {
            Text(c.name + if (c.required) " *" else "", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                c.options.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { o ->
                    FilterChip(o in (vm.fields[c.id] ?: "").split(","), { vm.toggleOption(c, o) }, { Text(o) })
                }
            }
        }
        else -> {
            var reveal by remember { mutableStateOf(false) }
            OutlinedTextField(
                vm.fields[c.id] ?: c.defaultValue, { vm.fields[c.id] = it }, Modifier.fillMaxWidth(),
                label = { Text(c.name + (if (c.required) " *" else "") + if (c.multiple) " (comma separated)" else "") },
                placeholder = if (c.inputType == "DATE") ({ Text("YYYY-MM-DD") }) else null,
                singleLine = c.inputType != "LONGTEXT",
                visualTransformation = if (c.sensitive && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
                trailingIcon = if (c.sensitive) ({
                    IconButton({ reveal = !reveal }) { Icon(if (reveal) Lucide.EyeOff else Lucide.Eye, "Show or hide") }
                }) else null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = when (c.inputType) {
                        "NUMBER" -> KeyboardType.Number; "EMAIL" -> KeyboardType.Email
                        "URL" -> KeyboardType.Uri; else -> KeyboardType.Text
                    }, imeAction = ImeAction.Next))
        }
    }
}

@Composable
fun AccountList(vm: AppVM) {
    val accounts by vm.accounts.collectAsState()
    val types by vm.allTypes.collectAsState()
    val cards by vm.allCards.collectAsState()
    val values by vm.values.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf(setOf<Long>()) }
    val valMap = remember(values) {
        values.sortedBy { it.position }.groupBy { it.accountId to it.cardId }.mapValues { e -> e.value.map { it.value } }
    }
    val byId = remember(cards) { cards.associateBy { it.id } }
    val sens = remember(cards) { cards.filter { it.sensitive }.map { it.id }.toSet() }
    val byAcc = remember(values, sens) {
        values.filter { it.cardId !in sens && it.cardId != LINK_CARD }.groupBy { it.accountId }.mapValues { e -> e.value.map { it.value } }
    }
    val ctx = LocalContext.current
    var typeSel by rememberSaveable { mutableLongStateOf(0L) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(vm.selected.isNotEmpty()) { vm.selected.clear() }
    val found = if (q.isBlank()) accounts else accounts.filter { a ->
        listOf(a.name, a.email, a.purpose).any { it.contains(q, true) } || byAcc[a.id]?.any { it.contains(q, true) } == true
    }
    val typed = if (typeSel == 0L) found else found.filter { it.typeId == typeSel }
    val shown = when (sort) {
        1 -> typed.sortedBy { it.name.lowercase() }
        2 -> typed.sortedBy { health(it, byId, valMap)?.first ?: 101 }
        else -> typed
    }
    val fmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), singleLine = true, shape = RoundedCornerShape(28.dp),
            placeholder = { Text("Search accounts, emails, values, tags") },
            leadingIcon = { Icon(Lucide.Search, null) },
            trailingIcon = if (q.isNotEmpty()) ({ IconButton({ q = "" }) { Icon(Lucide.X, "Clear") } }) else null)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(typeSel == 0L, { typeSel = 0L }, { Text("All ${accounts.size}") })
            types.filter { !it.archived }.forEach { t -> FilterChip(typeSel == t.id, { typeSel = t.id }, { Text(t.name) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ sort = (sort + 1) % 3 }, Modifier.padding(start = 8.dp)) { Text("Sort: " + listOf("default", "name", "weakest first")[sort]) }
            Box(Modifier.weight(1f)) { Toolbar(vm, shown.map { it.id }) }
        }
        if (shown.isEmpty()) Text(if (accounts.isEmpty()) "No accounts yet. Add one from Home." else "No matches. Change the search or type.",
            Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.weight(1f).imePadding(), contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { a ->
                val h = health(a, byId, valMap)
                val tagList = valMap[a.id to TAG_CARD].orEmpty()
                Surface(shape = RoundedCornerShape(20.dp), color = if (vm.selected.contains(a.id)) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLowest) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    if (vm.selected.isNotEmpty()) Checkbox(vm.selected.contains(a.id), { vm.toggleSel(a.id) })
                    Box(Modifier.padding(top = 4.dp, end = 12.dp)) { Monogram(a.name) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Column(Modifier.fillMaxWidth().combinedClickable(onLongClick = { vm.toggleSel(a.id) }) {
                            if (vm.selected.isNotEmpty()) vm.toggleSel(a.id)
                            else if (a.id in open) open = open - a.id else { open = open + a.id; vm.markUsed(a.id) }
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${a.name}  •  ${types.firstOrNull { it.id == a.typeId }?.name ?: ""}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                h?.let {
                                    Text("${it.first}%", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
                                        color = if (it.first < 50) Color(0xFFD32F2F) else if (it.first < 100) Color(0xFFB7791F) else Color(0xFF2E7D32))
                                }
                            }
                            if (a.email.isNotEmpty()) Text(a.email, style = MaterialTheme.typography.bodySmall)
                            if (a.purpose.isNotEmpty()) Text(a.purpose, style = MaterialTheme.typography.bodySmall)
                            if (tagList.isNotEmpty()) Text(tagList.joinToString("  ") { "#$it" }, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                cards.filter { it.typeId == a.typeId && !it.archived && it.inputType == "TOGGLE" }.forEach { c ->
                                    val on = valMap[a.id to c.id]?.contains("1") == true
                                    Text("${c.name} ${if (on) "✓" else "✗"}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (a.id in open) {
                            h?.second?.takeIf { it.isNotEmpty() }?.let {
                                Text("Needs: ${it.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val copies = listOf("email" to a.email) + cards.filter { it.typeId == a.typeId && !it.archived && it.sensitive }
                                    .map { it.name to valMap[a.id to it.id].orEmpty().joinToString(", ") }
                                copies.filter { it.second.isNotBlank() }.forEach { (label, v) ->
                                    AssistChip({ copySecret(ctx, v, "Copied $label"); vm.markUsed(a.id) }, { Text("Copy $label") })
                                }
                            }
                            InlineText("Name", a.name) { vm.updateBasics(a, "name", it) }
                            InlineText("Email / Username", a.email) { vm.updateBasics(a, "email", it) }
                            InlineText("Purpose", a.purpose) { vm.updateBasics(a, "purpose", it) }
                            InlineText("Tags (comma separated)", tagList.joinToString(", ")) { vm.setTags(a.id, it) }
                            cards.filter { it.typeId == a.typeId && !it.archived }.forEach { InlineCard(it, a, valMap[a.id to it.id] ?: emptyList(), vm) }
                            LinkSection(a, accounts, values, vm)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Last checked ${fmt.format(Date(lastTouch(a)))}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                                TextButton({ vm.markReviewed(listOf(a.id)) }) { Text("Mark reviewed") }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}
