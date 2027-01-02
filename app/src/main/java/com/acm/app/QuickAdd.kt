@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.foundation.background
import com.acm.app.perfectui.LocalNavInset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.delay
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A text box that offers the saved emails or numbers as soon as it is tapped.
 * Each suggestion shows how often it is used and warns if a picked platform already has it.
 */
@Composable
fun ContactField(
    label: String, value: String, onChange: (String) -> Unit, contacts: List<Contact>,
    phone: Boolean, platforms: List<String> = emptyList()
) {
    var focused by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var limit by remember { mutableIntStateOf(6) }
    val typed = Contacts.key(value, phone)
    val exact = contacts.any { it.value == typed }
    val matches = if (exact || typed.isEmpty()) contacts else contacts.filter { it.value.contains(typed) }
    val open = expanded || (focused && !exact)
    Column {
        OutlinedTextField(value, { onChange(it); limit = 6 }, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            label = { Text(label) }, singleLine = true,
            leadingIcon = { Icon(if (phone) Lucide.Phone else Lucide.Mail, null) },
            keyboardOptions = KeyboardOptions(keyboardType = if (phone) KeyboardType.Phone else KeyboardType.Email, imeAction = ImeAction.Next),
            trailingIcon = if (contacts.isNotEmpty()) ({
                IconButton({ expanded = !expanded }) { Icon(if (open) Lucide.ChevronUp else Lucide.ChevronDown, "Saved list") }
            }) else null)
        if (open && matches.isNotEmpty()) Panel {
            matches.take(limit).forEach { c ->
                val taken = c.platforms.filter { p -> platforms.any { it.equals(p, true) } }
                Column(Modifier.fillMaxWidth().clickable { onChange(c.value); expanded = false }.padding(vertical = 6.dp)) {
                    Text(c.value, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (taken.isNotEmpty()) "Already has ${taken.joinToString(", ")}"
                        else if (c.platforms.isEmpty()) "Not used for a login yet"
                        else "${c.platforms.size} platforms: ${c.platforms.take(4).joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (taken.isNotEmpty()) Warn else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (matches.size > limit) TextButton({ limit += 20 }) { Text("Show more (${matches.size - limit})") }
        }
    }
}

@Composable
fun QuickAdd(vm: AppVM) {
    val allTypes by vm.allTypes.collectAsState()
    val allCards by vm.allCards.collectAsState()
    val recs by vm.index.collectAsState()
    val presets by vm.presets.collectAsState()
    val emails = remember(recs, presets) { Contacts.build(recs, savedContacts(presets, false), false) }
    val phones = remember(recs, presets) { Contacts.build(recs, savedContacts(presets, true), true) }
    val common = remember(recs) { Analysis.tally(recs.map { it.platform }).map { it.first } }
    val purposes by vm.purposes.collectAsState()
    val tagPool = remember(recs) { Analysis.tally(recs.flatMap { it.tags }).map { it.first } }
    val domains = remember(emails) {
        (Analysis.tally(emails.map { it.value.substringAfter('@', "") }).map { it.first } +
            listOf("gmail.com", "outlook.com", "yahoo.com", "proton.me")).distinct().take(4)
    }

    var picking by remember { mutableStateOf(false) }
    var editLogin by remember { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    var generator by remember { mutableStateOf(false) }
    if (picking) PlatformMultiPicker(emptyList(), { picking = false }, initial = vm.platforms.toList(), first = common, action = "Select") {
        vm.platforms.clear()
        vm.platforms.addAll(it)
        picking = false
    }
    if (generator) GeneratorSheet { generator = false }

    val chosen = vm.platforms.toList()
    LaunchedEffect(chosen) { chosen.forEach { vm.preparePlatform(it) } }
    // the platform's name is offered, selected, so typing replaces it
    val defaultName = if (chosen.size == 1) chosen[0] else ""
    var nameValue by remember { mutableStateOf(TextFieldValue("")) }
    var nameFocused by remember { mutableStateOf(false) }
    LaunchedEffect(defaultName, vm.savedTick) { nameValue = TextFieldValue(vm.name.ifEmpty { defaultName }) }
    LaunchedEffect(nameFocused) {
        if (nameFocused && nameValue.text == defaultName) {
            delay(60) // after the tap has placed the cursor
            nameValue = nameValue.copy(selection = TextRange(0, nameValue.text.length))
        } else if (!nameFocused && nameValue.text.isBlank()) nameValue = TextFieldValue(defaultName)
    }
    // the boxes any of the picked platforms asks for
    val ways = chosen.map { loginWays(presets, it) }
    val useEmail = ways.isEmpty() || ways.any { it.email }
    val usePhone = ways.isEmpty() || ways.any { it.phone }
    val useUser = ways.any { it.user }
    if (editLogin) EditLoginDialog(vm, chosen) { editLogin = false }
    val login = if (useEmail) vm.email.trim().lowercase() else ""
    val dups = if (login.isEmpty()) emptyList()
        else chosen.filter { p -> recs.any { it.email == login && it.platform.equals(p, true) } }
    val next = KeyboardOptions(imeAction = ImeAction.Next)

    Box(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(extraBottom = 90.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${recs.size} accounts" + if (vm.addedCount > 0) " • ${vm.addedCount} added now" else "",
                        Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    if (recs.any { it.id == vm.lastAdded }) TextButton({ vm.browse = emptyList(); vm.openId = vm.lastAdded }) { Text("Open last") }
                    Act(Lucide.Undo, "Undo", vm.undoLabel != null) { vm.undo() }
                    Act(Lucide.Redo, "Redo", vm.redoLabel != null) { vm.redo() }
                }
            }
            item { SectionHeader("1. Platform", icon = Lucide.Grid) }
            item {
                if (chosen.isEmpty()) Button({ picking = true }, Modifier.fillMaxWidth().height(52.dp), shape = MaterialTheme.shapes.medium) {
                    Icon(Lucide.Grid, null)
                    Spacer(Modifier.width(10.dp))
                    Text("Select platform")
                } else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chosen.forEach { p ->
                        InputChip(true, { vm.platforms.removeAll { it.equals(p, true) } }, { Text(p) },
                            leadingIcon = { PlatformIcon(p, 20.dp) },
                            trailingIcon = { Icon(Lucide.X, "Remove $p", Modifier.size(16.dp)) })
                    }
                    AssistChip({ picking = true }, { Text("Change") }, leadingIcon = { Icon(Lucide.Pencil, null, Modifier.size(16.dp)) })
                }
            }
            item {
                SectionHeader("2. Login", if (chosen.isEmpty()) "" else "Edit login", Lucide.Key) { editLogin = true }
            }
            if (useEmail) item { ContactField(if (useUser) "Email / Username" else "Email", vm.email, { vm.email = it }, emails, false, chosen) }
            if (useEmail && vm.email.isNotBlank() && !looksLikePhone(vm.email) && !vm.email.substringAfter('@', "").contains('.')) item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    domains.forEach { d -> AssistChip({ vm.email = vm.email.substringBefore('@').trim() + "@" + d }, { Text("@$d") }) }
                }
            }
            if (dups.isNotEmpty()) item {
                Text("Possible duplicate: this email is already on ${dups.joinToString(", ")}", color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium)
            }
            linkTarget(recs, login, chosen)?.let { target ->
                item { SwitchRow("Link to the ${target.platform} mailbox", vm.linkAuto) { vm.linkAuto = it } }
            }
            if (usePhone) item { ContactField("Phone number", vm.extra[PHONE_CARD].orEmpty(), { vm.extra[PHONE_CARD] = it }, phones, true, chosen) }
            if (useUser) item {
                OutlinedTextField(vm.extra[USER_CARD].orEmpty(), { vm.extra[USER_CARD] = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Username") }, leadingIcon = { Icon(Lucide.User, null) }, keyboardOptions = next)
            }
            item {
                OutlinedTextField(nameValue, { nameValue = it; vm.name = if (it.text == defaultName) "" else it.text },
                    Modifier.fillMaxWidth().onFocusChanged { nameFocused = it.isFocused }, singleLine = true,
                    label = { Text("Account name") },
                    leadingIcon = { Icon(Lucide.Pencil, null) },
                    placeholder = { Text(if (chosen.size > 1) "Each gets its platform's name" else "") },
                    keyboardOptions = next)
            }
            item {
                TextButton({ more = !more }) { Text(if (more) "Hide extra fields" else "More: website, purpose, tags, folder, expiry…") }
                if (more) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(vm.purpose, { vm.purpose = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Purpose") }, keyboardOptions = next)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        purposes.filter { vm.purpose.isBlank() || (it.contains(vm.purpose, true) && it != vm.purpose) }
                            .take(6).forEach { p -> AssistChip({ vm.purpose = p }, { Text(p) }) }
                    }
                    OutlinedTextField(vm.tags, { vm.tags = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Tags (comma separated)") }, keyboardOptions = next)
                    val cur = vm.tags.split(",").map { it.trim().lowercase() }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tagPool.filter { it.lowercase() !in cur }.take(8).forEach { t -> AssistChip({ vm.tags = appendTag(vm.tags, t) }, { Text("#$t") }) }
                    }
                    listOf(URL_CARD to "Website", FOLDER_CARD to "Folder",
                        EXPIRY_CARD to "Expiry / renewal (YYYY-MM-DD)").forEach { (cid, label) ->
                        OutlinedTextField(vm.extra[cid].orEmpty(), { vm.extra[cid] = it }, Modifier.fillMaxWidth(),
                            label = { Text(label) }, singleLine = true, keyboardOptions = next)
                    }
                }
            }
            item { SectionHeader("3. Details", "Password generator", Lucide.List) { generator = true } }
            if (chosen.isEmpty()) item {
                Text("Pick a platform to see its fields", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            chosen.forEach { p ->
                val type = allTypes.firstOrNull { it.name.equals(p, true) } ?: return@forEach
                item(key = "head:$p") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlatformIcon(p, 22.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(p, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        TextButton({ vm.fieldsFor = type.id; vm.screen = "fields" }) { Text("Edit fields") }
                    }
                }
                items(cardsFor(type.id, allCards), key = { "field:$p:${it.id}" }) { CardInput(it, vm) }
            }
            item {
                SwitchRow("Keep login and details for the next one", vm.prefs.keepAfterAdd) { vm.prefs.putKeepAfterAdd(it) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = LocalNavInset.current)) {
        vm.error?.let { Text(it, Modifier.padding(horizontal = 16.dp).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(8.dp), color = MaterialTheme.colorScheme.error) }
        Button({ vm.save() }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(56.dp),
            shape = MaterialTheme.shapes.medium) {
            Icon(Lucide.Check, null)
            Spacer(Modifier.width(10.dp))
            Text(if (chosen.size > 1) "Create ${chosen.size} accounts" else "Save & Next")
        }
        }
    }
}
