@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import com.acm.app.perfectui.BlurHeader
import com.acm.app.perfectui.LocalTopInset
import com.acm.app.perfectui.LocalNavInset
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val MODES = listOf("Emails", "Risks", "Platforms", "Table", "Compare", "Phones", "What's missing", "Change email", "Domains", "Tags")
/** Mode chips and help text, shown as the first item of whichever list is open. */
private val LocalListTop = compositionLocalOf<@Composable () -> Unit> { {} }

private val HELP = listOf(
    "Which accounts use each email. Tap an email to see them.",
    "Which email would hurt the most if you lost it.",
    "How many accounts you have on each platform.",
    "Emails down the side, platforms across: what exists where.",
    "Two emails side by side.",
    "Which accounts depend on each phone number.",
    "Which email does not have an account on a platform yet.",
    "Replace one email with another in every account.",
    "Accounts grouped by the part after @.",
    "Rename or remove tags.")

/** Cross management: how emails, phones and platforms depend on each other. */
@Composable
fun CrossScreen(vm: AppVM, goAccounts: () -> Unit) {
    val recs by vm.index.collectAsState()
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var focus by rememberSaveable { mutableStateOf("") }
    if (focus.isNotEmpty()) { IdentityPage(vm, recs, focus, { focus = it }) { focus = "" }; return }
    val chips = rememberScrollState()
    val top: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.horizontalScroll(chips), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MODES.forEachIndexed { i, l -> FilterChip(mode == i, { mode = i }, { Text(l) }) }
            }
            Text(HELP[mode], style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    BlurHeader(header = { ScreenTitle("Connections") }) {
        CompositionLocalProvider(LocalListTop provides top) {
            when (mode) {
                0 -> Emails(recs) { focus = it }
                1 -> Risks(recs) { focus = it }
                2 -> Platforms(vm, recs)
                3 -> Matrix(vm, recs) { focus = it }
                4 -> ComparePage(vm, recs)
                5 -> Phones(vm, recs)
                6 -> Gaps(vm, recs)
                7 -> MoveEmail(vm, recs)
                8 -> Domains(vm, recs, goAccounts)
                else -> Tags(vm, recs)
            }
        }
    }
}


@Composable
private fun Emails(recs: List<Rec>, open: (String) -> Unit) {
    val ids = remember(recs) { Cross.identities(recs) }
    var q by remember { mutableStateOf("") }
    val shown = ids.filter { it.email.contains(q.trim(), true) }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LocalListTop.current() }
        item { OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search ${ids.size} emails") }) }
        if (shown.isEmpty()) item { Empty("No emails", "Add accounts with an email to see the connections.") }
        items(shown, key = { it.email }) { i ->
            Panel(Modifier.clickable { open(i.email) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformIcon(Catalog.fromUrl("https://" + i.email.substringAfter('@')), 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(i.email, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${i.logins.size} logins • ${i.platforms} platforms • recovery for ${i.recoveryFor.size}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Lucide.ChevronRight, null)
                }
            }
        }
    }
}

@Composable
private fun IdentityPage(vm: AppVM, recs: List<Rec>, email: String, go: (String) -> Unit, back: () -> Unit) {
    BackHandler(onBack = back)
    val ctx = LocalContext.current
    val logins = remember(recs, email) { recs.filter { it.email == email } }
    val recovery = remember(recs, email) { recs.filter { email in it.recovery } }
    val impact = remember(recs, email) { Cross.impact(recs, email) }
    var task by remember { mutableStateOf<List<Long>>(emptyList()) }
    val dependsOn = logins.flatMap { it.recovery }.filter { it != email }.distinct()
    var rename by remember { mutableStateOf(false) }
    GlassPage(email, back) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Panel {
                    Text("If you lose this email", fontWeight = FontWeight.Bold)
                    Text("${impact.size} accounts are exposed, ${impact.count { it.second > 1 }} of them indirectly through recovery chains.",
                        color = if (impact.size > 10) Bad else MaterialTheme.colorScheme.onSurface)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip({ copySecret(ctx, email, "Copied") }, { Text("Copy") })
                        AssistChip({ vm.selected.clear(); vm.selected.addAll(impact.map { it.first.id }) }, { Text("Select all ${impact.size}") })
                        if (logins.isNotEmpty()) AssistChip({ rename = true }, { Text("Change email everywhere") })
                        if (impact.isNotEmpty()) AssistChip({ task = impact.map { it.first.id } }, { Text("Secure them one by one") })
                    }
                }
            }
            item { Toolbar(vm, impact.map { it.first.id }) }
            if (dependsOn.isNotEmpty()) item {
                Panel {
                    Text("This email is recovered by", fontWeight = FontWeight.Bold)
                    dependsOn.forEach { e -> TextButton({ go(e) }) { Text("$e →") } }
                }
            }
            if (logins.isNotEmpty()) item { SectionTitle("Signs in with it (${logins.size})") }
            items(logins, key = { "l${it.id}" }) { AccountRow(it, vm, it.id in vm.selected, false) }
            if (recovery.isNotEmpty()) item { SectionTitle("Uses it for recovery (${recovery.size})") }
            items(recovery, key = { "r${it.id}" }) { AccountRow(it, vm, it.id in vm.selected, false) }
        }
    }
    if (task.isNotEmpty()) TaskDialog(vm, task, "Secure $email", "Check recovery and 2FA") { task = emptyList() }
    if (rename) NameDialog("New email for ${logins.size} accounts", email, { rename = false }) {
        if (!it.contains('@')) "Enter a valid email" else {
            vm.replaceEmail(logins.map { r -> r.id }, it); go(it.trim().lowercase()); null
        }
    }
}

/** Emails down the side, platforms across: see at a glance what exists and what is missing. */
@Composable
private fun Matrix(vm: AppVM, recs: List<Rec>, open: (String) -> Unit) {
    val platforms = remember(recs) {
        recs.filter { it.email.isNotEmpty() }.groupBy { it.platform.lowercase() }.values.sortedByDescending { it.size }.take(20).map { it[0].platform }
    }
    val rows = remember(recs) { recs.filter { it.email.isNotEmpty() }.groupBy { it.email }.entries.sortedByDescending { it.value.size }.map { it.key to it.value } }
    val scroll = rememberScrollState()
    var create by remember { mutableStateOf<Pair<String, String>?>(null) }
    val cell = 48.dp
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(12.dp)) {
        item { LocalListTop.current() }
        if (rows.isEmpty()) item { Empty("Nothing to map", "Accounts with an email appear here.") }
        else item {
            Column {
        Text("Tap ✓ to open, tap · to create. Top ${platforms.size} platforms.", style = MaterialTheme.typography.labelSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(128.dp))
            Row(Modifier.horizontalScroll(scroll)) {
                platforms.forEach { p -> Box(Modifier.size(cell), Alignment.Center) { PlatformIcon(p, 30.dp) } }
            }
        }
            }
        }
            items(rows, key = { it.first }) { (email, list) ->
                val by = list.groupBy { it.platform.lowercase() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(email, Modifier.width(128.dp).clickable { open(email) }.padding(end = 6.dp), maxLines = 2,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.horizontalScroll(scroll)) {
                        platforms.forEach { p ->
                            val hit = by[p.lowercase()]
                            Box(Modifier.size(cell).clickable { if (hit != null) vm.openId = hit[0].id else create = email to p }, Alignment.Center) {
                                Text(if (hit == null) "·" else if (hit.size > 1) "✓${hit.size}" else "✓",
                                    color = if (hit == null) MaterialTheme.colorScheme.outline else Good, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    create?.let { (email, p) -> CreateFor(vm, listOf(email), p) { create = null } }
}

/** Creates an account on [platform] for each email. */
@Composable
private fun CreateFor(vm: AppVM, emails: List<String>, platform: String, done: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = done, title = { Text("Add ${emails.size} $platform account(s)") },
        text = { Text(if (emails.size == 1) emails[0] else "One for every email in the list.", style = MaterialTheme.typography.bodySmall) },
        confirmButton = {
            TextButton({
                vm.addRows(emails.map { ImportRow(platform, it, extra = mapOf(PLATFORM_CARD to platform)) }, platform, "Add $platform") { n, _ ->
                    Toast.makeText(ctx, "Added $n", Toast.LENGTH_SHORT).show()
                }
                done()
            }) { Text("Create") }
        },
        dismissButton = { TextButton(done) { Text("Cancel") } })
}

@Composable
private fun Phones(vm: AppVM, recs: List<Rec>) {
    val list = remember(recs) { Cross.phones(recs) }
    var open by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LocalListTop.current() }
        if (list.isEmpty()) item { Empty("No phone numbers", "Add a phone or recovery mobile to an account.") }
        items(list, key = { it.first }) { (phone, accounts) ->
            Panel(Modifier.clickable { open = if (open == phone) "" else phone }) {
                Row {
                    Text(phone, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${accounts.size} accounts", color = MaterialTheme.colorScheme.primary)
                }
                if (open == phone) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip({ copySecret(ctx, phone, "Copied") }, { Text("Copy") })
                        AssistChip({ replace = phone }, { Text("Replace number everywhere") })
                        AssistChip({ vm.selected.clear(); vm.query = "phone:$phone" }, { Text("Set as search") })
                    }
                    accounts.forEach { r -> TextButton({ vm.openId = r.id }) { Text("${r.platform} • ${r.a.name}") } }
                }
            }
        }
    }
    replace?.let { old ->
        NameDialog("Replace $old with", "", { replace = null }) { new ->
            if (normalizePhone(new).length < 6) "Enter a phone number"
            else { vm.replaceContact(old, new, true) { Toast.makeText(ctx, "Updated $it accounts", Toast.LENGTH_SHORT).show() }; null }
        }
    }
}

@Composable
private fun Gaps(vm: AppVM, recs: List<Rec>) {
    val platforms = remember(recs) { recs.groupBy { it.platform.lowercase() }.values.sortedByDescending { it.size }.map { it[0].platform } }
    var has by remember { mutableStateOf("") }
    var missing by remember { mutableStateOf("") }
    var pickHas by remember { mutableStateOf(false) }
    var pickMissing by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val result = remember(recs, has, missing) { if (has.isEmpty() || missing.isEmpty()) emptyList() else Cross.gaps(recs, has, missing) }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LocalListTop.current() }
        item { Text("Find emails that have one platform but not another, e.g. Google but no MEGA.", style = MaterialTheme.typography.bodySmall) }
        item { Choice("Has: ", platforms, platforms.indexOf(has), Modifier.fillMaxWidth()) { has = platforms[it] } }
        item { OutlinedButton({ pickHas = true }, Modifier.fillMaxWidth()) { Text("…or search platform to have") } }
        item { OutlinedButton({ pickMissing = true }, Modifier.fillMaxWidth()) { Text(if (missing.isEmpty()) "Missing: choose platform" else "Missing: $missing") } }
        if (has.isNotEmpty() && missing.isNotEmpty()) {
            item {
                Text("${result.size} emails are missing $missing", fontWeight = FontWeight.Bold)
                if (result.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ create = true }) { Text("Create all") }
                    OutlinedButton({ copySecret(ctx, result.joinToString("\n"), "Copied list") }) { Text("Copy list") }
                }
            }
            items(result) { Text(it) }
        }
    }
    if (pickHas) PlatformPicker({ pickHas = false }) { n, _ -> has = n; pickHas = false }
    if (pickMissing) PlatformPicker({ pickMissing = false }) { n, _ -> missing = n; pickMissing = false }
    if (create) CreateFor(vm, result, missing) { create = false }
}

@Composable
private fun Tags(vm: AppVM, recs: List<Rec>) {
    val groups = remember(recs) {
        recs.flatMap { r -> r.tags.map { it to r } }.groupBy({ it.first.lowercase() }, { it })
            .values.map { g -> g[0].first to g.map { it.second } }.sortedByDescending { it.second.size }
    }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LocalListTop.current() }
        if (groups.isEmpty()) item { Empty("No tags yet", "Select accounts and use Edit → Tags.") }
        items(groups, key = { it.first.lowercase() }) { (tag, list) ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("#$tag", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${list.size}", color = MaterialTheme.colorScheme.primary)
                    TextButton({ vm.selected.clear(); vm.selected.addAll(list.map { it.id }) }) { Text("Select") }
                }
                Text(list.take(8).joinToString(", ") { it.a.name }, style = MaterialTheme.typography.bodySmall)
            }
        }
        item { Toolbar(vm, recs.filter { it.tags.isNotEmpty() }.map { it.id }) }
    }
}

/** Where one lost mailbox would hurt the most. */
@Composable
private fun Risks(recs: List<Rec>, open: (String) -> Unit) {
    val top = remember(recs) {
        Analysis.hubs(recs).take(15).map { (email, n) -> Triple(email, n, Cross.impact(recs, email).size) }
            .sortedByDescending { it.third }
    }
    val loops = remember(recs) { Analysis.loops(recs) }
    val untracked = remember(recs) { Analysis.untracked(recs) }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LocalListTop.current() }
        if (top.isEmpty()) item { Empty("No recovery data", "Add recovery emails to see which mailboxes matter most.") }
        if (top.isNotEmpty()) item { SectionHeader("Master mailboxes") }
        items(top, key = { "h" + it.first }) { (email, direct, total) ->
            Panel(Modifier.clickable { open(email) }) {
                Text(email, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Recovers $direct accounts • $total exposed if lost", style = MaterialTheme.typography.bodySmall,
                    color = if (total >= 5) Bad else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (loops.isNotEmpty()) item { SectionHeader("Recovery loops (${loops.size})") }
        items(loops, key = { "c" + it.first + " " + it.second }) { (a, b) ->
            Panel(Modifier.clickable { open(a) }) {
                Text("$a  ⇄  $b", fontWeight = FontWeight.SemiBold)
                Text("They only recover each other. Add a phone or a third mailbox.", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (untracked.isNotEmpty()) item { SectionHeader("Recovery mailboxes you have not added (${untracked.size})") }
        items(untracked, key = { "u" + it.first }) { (email, n) ->
            Panel(Modifier.clickable { open(email) }) {
                Text(email, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Recovers $n accounts, but its own security is unknown.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Which of your emails have each platform, and which do not yet. */
@Composable
private fun Platforms(vm: AppVM, recs: List<Rec>) {
    val list = remember(recs) { Analysis.coverage(recs) }
    var q by remember { mutableStateOf("") }
    var open by remember { mutableStateOf("") }
    var create by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    val ctx = LocalContext.current
    val shown = list.filter { it.platform.contains(q.trim(), true) }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LocalListTop.current() }
        item { OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search ${list.size} platforms") }) }
        if (shown.isEmpty()) item { Empty("No platforms", "Add accounts to see coverage.") }
        items(shown, key = { it.platform.lowercase() }) { c ->
            Panel(Modifier.clickable { open = if (open == c.platform) "" else c.platform }) {
                val all = c.have.size + c.missing.size
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformIcon(c.platform, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.platform, fontWeight = FontWeight.SemiBold)
                        Text("${c.accounts} accounts • ${c.have.size} of $all emails", style = MaterialTheme.typography.bodySmall)
                    }
                }
                LinearProgressIndicator(progress = { if (all == 0) 0f else c.have.size.toFloat() / all },
                    modifier = Modifier.fillMaxWidth().height(6.dp))
                if (open == c.platform && c.missing.isNotEmpty()) {
                    Text("Missing on ${c.missing.size} emails", fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip({ create = c.platform to c.missing }, { Text("Create all") })
                        AssistChip({ copySecret(ctx, c.missing.joinToString("\n"), "Copied list") }, { Text("Copy list") })
                    }
                    c.missing.take(30).forEach { e ->
                        TextButton({ create = c.platform to listOf(e) }) { Text("+ $e", maxLines = 1) }
                    }
                    if (c.missing.size > 30) Text("+ ${c.missing.size - 30} more", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    create?.let { (platform, emails) -> CreateFor(vm, emails, platform) { create = null } }
}

@Composable
private fun EmailField(label: String, value: String, emails: List<String>, onChange: (String) -> Unit) {
    Column {
        OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) })
        val typed = value.trim().lowercase()
        if (typed !in emails) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            emails.filter { it.contains(typed) }.take(5).forEach { e -> AssistChip({ onChange(e) }, { Text(e) }) }
        }
    }
}

@Composable
private fun ComparePage(vm: AppVM, recs: List<Rec>) {
    val emails = remember(recs) { Cross.identities(recs).filter { it.logins.isNotEmpty() }.map { it.email } }
    var a by rememberSaveable { mutableStateOf("") }
    var b by rememberSaveable { mutableStateOf("") }
    var create by remember { mutableStateOf<Pair<String, String>?>(null) }
    val x = a.trim().lowercase()
    val y = b.trim().lowercase()
    val ready = x in emails && y in emails && x != y
    val result = remember(recs, x, y) { Analysis.compare(recs, x, y) }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LocalListTop.current() }
        item { Text("Pick two emails to see what one has and the other does not.", style = MaterialTheme.typography.bodySmall) }
        item { EmailField("First email", a, emails) { a = it } }
        item { EmailField("Second email", b, emails) { b = it } }
        if (ready) {
            item { CompareList("On both (${result.both.size})", result.both, "") {} }
            item { CompareList("Only on $x (${result.onlyA.size})", result.onlyA, "Add to second") { create = y to it } }
            item { CompareList("Only on $y (${result.onlyB.size})", result.onlyB, "Add to first") { create = x to it } }
        }
    }
    create?.let { (email, platform) -> CreateFor(vm, listOf(email), platform) { create = null } }
}

@Composable
private fun CompareList(title: String, platforms: List<String>, action: String, onAdd: (String) -> Unit) {
    Panel {
        Text(title, fontWeight = FontWeight.Bold)
        if (platforms.isEmpty()) Text("Nothing", style = MaterialTheme.typography.bodySmall)
        platforms.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlatformIcon(p, 26.dp)
                Spacer(Modifier.width(10.dp))
                Text(p, Modifier.weight(1f))
                if (action.isNotEmpty()) TextButton({ onAdd(p) }) { Text(action) }
            }
        }
    }
}

/** Replace a mailbox everywhere: as a login and as a recovery address. */
@Composable
private fun MoveEmail(vm: AppVM, recs: List<Rec>) {
    val emails = remember(recs) { Cross.identities(recs).map { it.email } }
    var old by rememberSaveable { mutableStateOf("") }
    var new by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val from = old.trim().lowercase()
    val logins = recs.count { it.email == from }
    val recovery = recs.count { from in it.recovery }
    val ready = from in emails && new.trim().contains('@') && !new.trim().equals(from, true)
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { LocalListTop.current() }
        item { Text("Use this when a mailbox is replaced, lost or renamed.", style = MaterialTheme.typography.bodySmall) }
        item { EmailField("Old email", old, emails) { old = it } }
        item { OutlinedTextField(new, { new = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("New email") }) }
        if (from in emails) item { Text("$logins logins and $recovery recovery entries will change.", fontWeight = FontWeight.Bold) }
        item { Button({ confirm = true }, Modifier.fillMaxWidth(), enabled = ready) { Text("Move everything") } }
    }
    if (confirm) ConfirmDialog("Move $from to ${new.trim()}?", "$logins logins and $recovery recovery entries. You can undo this.",
        "Move", { confirm = false }) {
        vm.migrateEmail(from, new) { l, r -> Toast.makeText(ctx, "Changed $l logins and $r recovery entries", Toast.LENGTH_LONG).show() }
        old = ""; new = ""
    }
}

@Composable
private fun Domains(vm: AppVM, recs: List<Rec>, goAccounts: () -> Unit) {
    val list = remember(recs) { Analysis.domains(recs) }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { LocalListTop.current() }
        if (list.isEmpty()) item { Empty("No domains", "Add accounts with an email.") }
        items(list, key = { it.name }) { d ->
            Panel {
                BarRow("${d.name}  (${d.emails} emails)", d.accounts, list[0].accounts, MaterialTheme.colorScheme.primary) {
                    vm.focusOn(d.name, recs.filter { it.domain == d.name }.map { it.id })
                    goAccounts()
                }
            }
        }
    }
}
