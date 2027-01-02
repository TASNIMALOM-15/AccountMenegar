@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Every email and number in one place: where it is used, and one tap to use it again. */
@Composable
fun ContactsScreen(vm: AppVM, goAccounts: () -> Unit) {
    val recs by vm.index.collectAsState()
    val presets by vm.presets.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    val phone = vm.contactPhone
    val list = remember(recs, presets, phone) { Contacts.build(recs, savedContacts(presets, phone), phone) }
    val current = list.firstOrNull { it.value == vm.contactOpen }
    val ctx = LocalContext.current
    BackHandler { if (current != null) vm.contactOpen = "" else vm.screen = "" }

    if (current != null) {
        ContactPage(vm, current, phone, goAccounts) { vm.contactOpen = it }
        return
    }
    val shown = list.filter { it.value.contains(q.trim(), true) }
    GlassPage("Emails & numbers", { vm.screen = "" }) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item() {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!phone, { vm.contactPhone = false; q = "" }, { Text("Emails") })
            FilterChip(phone, { vm.contactPhone = true; q = "" }, { Text("Numbers") })
            Spacer(Modifier.weight(1f))
            Button({ adding = true }) { Text("Add") }
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Search ${list.size} ${if (phone) "numbers" else "emails"}") })
                }
            }
            if (shown.isEmpty()) item { Empty("Nothing here", "Tap Add, or save an account with ${if (phone) "a number" else "an email"}.") }
            items(shown, key = { it.value }) { c ->
                Panel(Modifier.clickable { vm.contactOpen = c.value }) {
                    Text(c.value, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${c.logins.size} logins • ${c.platforms.size} platforms • recovery for ${c.recovery.size}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (c.platforms.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        c.platforms.take(10).forEach { PlatformIcon(it, 22.dp) }
                    }
                }
            }
        }
    }
    if (adding) {
        var text by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { adding = false }, title = { Text(if (phone) "Add numbers" else "Add emails") },
            text = {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().height(160.dp),
                    label = { Text("One per line, or paste many") })
            },
            confirmButton = {
                TextButton({
                    vm.addContacts(text, phone) { Toast.makeText(ctx, "Added $it", Toast.LENGTH_SHORT).show() }
                    adding = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton({ adding = false }) { Text("Cancel") } })
    }
}

@Composable
private fun ContactPage(vm: AppVM, c: Contact, phone: Boolean, goAccounts: () -> Unit, go: (String) -> Unit) {
    val ctx = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val accounts = (c.logins + c.recovery).distinctBy { it.id }
    val ids = accounts.map { it.id }
    GlassPage(c.value, { go("") }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Panel {
                    Text("${c.logins.size} logins • recovery for ${c.recovery.size}", fontWeight = FontWeight.Bold)
                    Button({ creating = true }, Modifier.fillMaxWidth()) { Text("Create accounts with this ${if (phone) "number" else "email"}") }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip({ copySecret(ctx, c.value, "Copied") }, { Text("Copy") })
                        if (ids.isNotEmpty()) AssistChip({ vm.focusOn(c.value, ids); goAccounts() }, { Text("Show in Accounts") })
                        if (accounts.isNotEmpty()) AssistChip({ renaming = true }, { Text("Change everywhere") })
                        val saved = c.savedId
                        if (saved != null && accounts.isEmpty()) AssistChip({ vm.removeContact(saved); go("") }, { Text("Remove") })
                    }
                }
            }
            if (accounts.isNotEmpty()) item { Toolbar(vm, ids) }
            items(accounts, key = { it.id }) { AccountRow(it, vm, it.id in vm.selected, false, ids) }
        }
    }
    if (creating) PlatformMultiPicker(c.platforms, { creating = false }) { picked ->
        vm.createOnPlatforms(c, phone, picked) { added, skipped ->
            Toast.makeText(ctx, "Created $added" + if (skipped > 0) ", $skipped already existed" else "", Toast.LENGTH_SHORT).show()
        }
        creating = false
    }
    if (renaming) NameDialog(if (phone) "New number" else "New email", c.value, { renaming = false }) { new ->
        val ok = if (phone) looksLikePhone(new) else new.contains('@')
        if (!ok) "Enter a valid ${if (phone) "number" else "email"}" else {
            if (phone) vm.replaceContact(c.value, new.trim(), true) { Toast.makeText(ctx, "Updated $it accounts", Toast.LENGTH_SHORT).show() }
            else vm.migrateEmail(c.value, new) { l, r -> Toast.makeText(ctx, "Changed $l logins, $r recovery", Toast.LENGTH_SHORT).show() }
            c.savedId?.let { vm.removeContact(it) }
            vm.addContacts(new, phone) {}
            go("")
            null
        }
    }
}

/** Tick several platforms at once. */
@Composable
fun PlatformMultiPicker(
    already: List<String>, onDismiss: () -> Unit, initial: List<String> = emptyList(), first: List<String> = emptyList(),
    action: String = "Create", onDone: (List<String>) -> Unit
) {
    val picked = remember { mutableStateListOf<String>().apply { addAll(initial) } }
    var q by remember { mutableStateOf("") }
    val all = remember { (Catalog.all.map { it.name } + BrandStore.titles).distinctBy { Catalog.key(it) } }
    val have = already.map { Catalog.key(it) }.toHashSet()
    val s = q.trim()
    // the ones already in use come first, then the well-known ones
    val usual = remember(first) { (first + Catalog.all.map { it.name }).distinctBy { Catalog.key(it) } }
    val shown = (if (s.isEmpty()) usual else all.filter { it.contains(s, true) }
        .sortedBy { if (it.startsWith(s, true)) 0 else 1 }.take(100)).filter { Catalog.key(it) !in have }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Choose platforms (${picked.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search 8000+") })
                if (s.isNotEmpty() && all.none { it.equals(s, true) })
                    TextButton({ if (s !in picked) picked.add(s); q = "" }) { Text("Use \"$s\"") }
                LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.heightIn(max = 360.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items((if (s.isEmpty()) picked.toList() + shown else shown).distinctBy { it.lowercase() }, key = { it.lowercase() }) { p ->
                        PlatformTile(p, p in picked) { if (p in picked) picked.remove(p) else picked.add(p) }
                    }
                }
            }
        },
        confirmButton = { TextButton({ onDone(picked.toList()) }, enabled = picked.isNotEmpty()) { Text("$action ${picked.size}") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

/** One entry of the activity log with its own Undo button. */
@Composable
fun ActivityRow(vm: AppVM, log: ActivityLog, time: String) {
    var confirm by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(log.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (log.id in vm.revertible) TextButton({ confirm = true }) { Text("Undo") }
    }
    if (confirm) ConfirmDialog("Undo this?", "\"${log.text}\"\n\nOnly this change is reversed. Later edits are kept.", "Undo",
        { confirm = false }) { vm.revert(log) }
}
