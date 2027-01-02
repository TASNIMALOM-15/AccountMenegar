@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import com.acm.app.perfectui.BlurHeader
import com.acm.app.perfectui.LocalTopInset
import com.acm.app.perfectui.LocalNavInset
import com.acm.app.perfectui.SettingsGroup
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun toast(ctx: android.content.Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()

@Composable
fun ToolsScreen(vm: AppVM, onFilters: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var generator by remember { mutableStateOf(false) }
    if (generator) GeneratorSheet { generator = false }
    BackHandler(page != 0) { page = 0 }
    val back = { page = 0 }
    if (page != 0) Box(Modifier.fillMaxSize()) {
        when (page) {
            1 -> ImportPage(vm, back)
            2 -> SeriesPage(vm, back)
            3 -> DuplicatesPage(vm, back)
            4 -> ReplacePage(vm, back)
            5 -> RenewalsPage(vm, back)
        }
    }
    else BlurHeader(header = { ScreenTitle("Tools") }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = LocalTopInset.current, bottom = LocalNavInset.current)
            .padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsGroup {
                navRow(AIcon.Plus, "Import accounts", "Paste or open CSV, browser exports, email lists") { page = 1 }
                navRow(AIcon.Layers, "Bulk creator", "Make hundreds of numbered accounts at once") { page = 2 }
            }
            SettingsGroup {
                navRow(AIcon.Mail, "Emails & numbers", "Your saved logins, and where each one is used") { vm.screen = "contacts" }
                navRow(AIcon.Shield, "Problems to fix", "Everything that needs attention, worst first") { vm.screen = "audit" }
                navRow(AIcon.Target, "To-do lists", "Go through many accounts one by one") { vm.taskId = 0L; vm.screen = "work" }
                navRow(AIcon.Undo, "Renewals & expiry", "What runs out next, and monthly cost") { page = 5 }
            }
            SettingsGroup {
                navRow(AIcon.Folder, "Organize", "Rename and merge folders, tags, platforms") { vm.screen = "organize" }
                navRow(AIcon.Users, "Duplicate merger", "Find and combine repeated accounts") { page = 3 }
                navRow(AIcon.Pencil, "Find, replace & clean", "Fix text and email typos everywhere") { page = 4 }
            }
            SettingsGroup {
                navRow(AIcon.Filter, "Advanced filters", "Combine conditions and save presets", onFilters)
                navRow(AIcon.Eye, "Password generator", "Strong random passwords") { generator = true }
            }
        }
    }
}

/** Platform for rows that do not name one themselves. */
@Composable
private fun PlatformChoice(selected: String, label: String, onSelect: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) {
        if (selected.isNotEmpty()) { PlatformIcon(selected, 22.dp); Spacer(Modifier.width(8.dp)) }
        Text(if (selected.isEmpty()) label else selected)
    }
    if (picking) PlatformPicker({ picking = false }) { n, _ -> onSelect(n); picking = false }
}

@Composable
private fun Page(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    GlassPage(title, back) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(pagePadding()),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun ImportPage(vm: AppVM, back: () -> Unit) {
    val ctx = LocalContext.current
    val act = ctx as? MainActivity
    val scope = rememberCoroutineScope()
    var fallback by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var fileText by remember { mutableStateOf<String?>(null) }
    val source = fileText ?: text
    val parsed = remember(source) { Csv.read(source) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            fileText = runCatching {
                withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
            }.getOrNull()
            if (fileText == null) toast(ctx, "Could not read the file")
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) scope.launch {
            val csv = Csv.export(vm.index.value)
            val ok = runCatching {
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(csv.toByteArray()) } }
            }.isSuccess
            toast(ctx, if (ok) "Exported" else "Export failed")
        }
    }
    Page("Import & CSV export", back) {
        Text("Columns are detected from a header row (name, email, username, url, folder, tags, phone, notes…). " +
            "Without a header: name, email, purpose, tags. A plain list of emails also works. Passwords are never imported.",
            style = MaterialTheme.typography.bodySmall)
        PlatformChoice(fallback, "Platform for rows without one (optional)") { fallback = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ act?.skipLock = true; open.launch(arrayOf("text/*", "application/octet-stream", "*/*")) }) { Text("Open file") }
            OutlinedButton({ act?.skipLock = true; save.launch("accora-accounts.csv") }) { Text("Export CSV") }
        }
        if (fileText == null) OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().height(200.dp), label = { Text("Or paste here") })
        else TextButton({ fileText = null }) { Text("Remove opened file") }
        if (parsed.rows.isNotEmpty()) Panel {
            Text("${parsed.rows.size} accounts found", fontWeight = FontWeight.Bold)
            parsed.rows.take(5).forEach { r ->
                Text(listOf(r.name, r.email, r.extra[PLATFORM_CARD].orEmpty()).filter { it.isNotEmpty() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall)
            }
            if (parsed.skippedSecrets) Text("Password / 2FA secret columns were skipped. Delete that file when you are done.", color = Warn,
                style = MaterialTheme.typography.bodySmall)
        }
        Button({
            vm.addRows(parsed.rows, fallback, "Import") { added, skipped -> toast(ctx, "Added $added, skipped $skipped duplicates") }
            text = ""; fileText = null
        }, Modifier.fillMaxWidth(), enabled = parsed.rows.isNotEmpty()) { Text("Import ${parsed.rows.size}") }
    }
}

@Composable
private fun SeriesPage(vm: AppVM, back: () -> Unit) {
    val ctx = LocalContext.current
    var platform by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("Account {nn}") }
    var email by remember { mutableStateOf("myname{nn}@gmail.com") }
    var start by remember { mutableStateOf("1") }
    var count by remember { mutableStateOf("10") }
    var folder by remember { mutableStateOf("") }
    val series = Generate.series(name, email, start.toIntOrNull() ?: 1, count.toIntOrNull() ?: 0)
    val number = KeyboardOptions(keyboardType = KeyboardType.Number)
    Page("Bulk creator", back) {
        Text("{n} is a running number; {nn}, {nnn}, {nnnn} pad it with zeros. Up to 2000 at once.", style = MaterialTheme.typography.bodySmall)
        PlatformChoice(platform, "Choose platform") { platform = it }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name pattern") })
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Email / username pattern") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(start, { start = it }, Modifier.weight(1f), singleLine = true, label = { Text("Start at") }, keyboardOptions = number)
            OutlinedTextField(count, { count = it }, Modifier.weight(1f), singleLine = true, label = { Text("How many") }, keyboardOptions = number)
        }
        OutlinedTextField(folder, { folder = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Folder (optional)") })
        series.firstOrNull()?.let { Text("First: ${it.first} • ${it.second}") }
        series.lastOrNull()?.let { Text("Last: ${it.first} • ${it.second}") }
        Button({
            val extra = HashMap<Long, String>()
            if (platform.isNotBlank()) extra[PLATFORM_CARD] = platform
            if (folder.isNotBlank()) extra[FOLDER_CARD] = folder
            vm.addRows(series.map { ImportRow(it.first, it.second, extra = extra) }, platform, "Bulk create") { added, skipped ->
                toast(ctx, "Created $added, skipped $skipped existing")
            }
        }, Modifier.fillMaxWidth(), enabled = platform.isNotEmpty() && series.isNotEmpty() && name.isNotBlank()) { Text("Create ${series.size}") }
    }
}

@Composable
private fun DuplicatesPage(vm: AppVM, back: () -> Unit) {
    val recs by vm.index.collectAsState()
    val groups = remember(recs) { Indexer.duplicates(recs) }
    var confirm by remember { mutableStateOf(false) }
    GlassPage("Duplicate merger", back) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("Same platform and login. Merging keeps the newest and fills its blanks from the rest.", style = MaterialTheme.typography.bodySmall)
                if (groups.isEmpty()) Empty("No duplicates", "Your list is clean.")
                else Button({ confirm = true }) { Text("Merge all ${groups.size} groups") }
            }
            items(groups, key = { it[0].id }) { g ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlatformIcon(g[0].platform, 32.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("${g[0].platform} × ${g.size}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        TextButton({ vm.merge(listOf(g.map { it.id })) }) { Text("Merge") }
                    }
                    g.forEach { r -> TextButton({ vm.openId = r.id }) { Text("${r.a.name}  ${r.a.email}") } }
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Merge ${groups.size} groups?") },
        text = { Text("You can undo this.") },
        confirmButton = { TextButton({ vm.merge(groups.map { g -> g.map { it.id } }); confirm = false }) { Text("Merge") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}

@Composable
private fun ReplacePage(vm: AppVM, back: () -> Unit) {
    val ctx = LocalContext.current
    val accounts by vm.accounts.collectAsState()
    val fields = listOf("name", "email", "purpose", "notes")
    var field by remember { mutableIntStateOf(1) }
    var find by remember { mutableStateOf("") }
    var with by remember { mutableStateOf("") }
    var oldMail by remember { mutableStateOf("") }
    var newMail by remember { mutableStateOf("") }
    val hits = if (find.isEmpty()) 0 else accounts.count {
        when (field) { 0 -> it.name; 1 -> it.email; 2 -> it.purpose; else -> it.notes }.contains(find, true)
    }
    val dirty = remember(accounts) { accounts.count { Cleaner.email(it.email) != it.email } }
    Page("Find, replace & clean", back) {
        Panel {
            SectionTitle("Clean emails")
            Text("Trims spaces, lower-cases and fixes common typos like gmial.com. $dirty need fixing.", style = MaterialTheme.typography.bodySmall)
            Button({ vm.cleanEmails { toast(ctx, "Fixed $it emails") } }, enabled = dirty > 0) { Text("Clean $dirty") }
        }
        Panel {
            SectionTitle("Find & replace")
            Choice("Field: ", fields, field) { field = it }
            OutlinedTextField(find, { find = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Find") })
            OutlinedTextField(with, { with = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Replace with") })
            Button({ vm.findReplace(fields[field], find, with) { toast(ctx, "Changed $it accounts") } }, enabled = hits > 0) { Text("Replace in $hits") }
        }
        Panel {
            SectionTitle("Replace recovery email")
            OutlinedTextField(oldMail, { oldMail = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Old recovery email") })
            OutlinedTextField(newMail, { newMail = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("New recovery email") })
            Button({ vm.replaceContact(oldMail, newMail, false) { toast(ctx, "Updated $it accounts") } },
                enabled = oldMail.contains('@') && newMail.contains('@')) { Text("Replace everywhere") }
        }
    }
}

@Composable
private fun RenewalsPage(vm: AppVM, back: () -> Unit) {
    val recs by vm.index.collectAsState()
    val list = remember(recs) { recs.filter { it.expiryIn != null }.sortedBy { it.expiryIn } }
    val cost = remember(recs) { recs.sumOf { it.x(COST_CARD).toDoubleOrNull() ?: 0.0 } }
    GlassPage("Renewals & expiry", back) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Panel {
                    Text("Monthly cost", style = MaterialTheme.typography.labelMedium)
                    Text(String.format("%.2f", cost), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
            }
            if (list.isEmpty()) item { Empty("No dates yet", "Set an expiry or renewal date on an account.") }
            items(list, key = { it.id }) { r ->
                val d = r.expiryIn ?: 0
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlatformIcon(r.platform, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.a.name, fontWeight = FontWeight.SemiBold)
                            Text(r.x(EXPIRY_CARD), style = MaterialTheme.typography.bodySmall)
                        }
                        Pill(if (d < 0) "${-d}d ago" else "in ${d}d", if (d <= 7) Bad else if (d <= 30) Warn else Good)
                        TextButton({ vm.openId = r.id }) { Text("Open") }
                    }
                }
            }
        }
    }
}
