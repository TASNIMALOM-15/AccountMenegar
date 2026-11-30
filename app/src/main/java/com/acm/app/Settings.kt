@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun MoreScreen(vm: AppVM, page: Int, onPage: (Int) -> Unit) {
    BackHandler(page != 0) { onPage(0) }
    val back = { onPage(0) }
    when (page) {
        1 -> TypesManager(vm, back)
        2 -> CardsManager(vm, back)
        3 -> AppearancePage(vm, back)
        4 -> SecurityPage(vm, back)
        5 -> DataPage(vm, back)
        6 -> ArchivePage(vm, back)
        7 -> QuickAccessPage(vm, back)
        8 -> HistoryPage(vm, back)
        9 -> BackupPage(vm, back)
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Settings", Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            MenuRow("Appearance") { onPage(3) }
            MenuRow("Quick Access cards") { onPage(7) }
            MenuRow("Account Types") { onPage(1) }
            MenuRow("Input Cards") { onPage(2) }
            MenuRow("Security & Privacy") { onPage(4) }
            MenuRow("Import / Export") { onPage(5) }
            MenuRow("Archive") { onPage(6) }
            MenuRow("Backup & Reminders") { onPage(9) }
            MenuRow("History (Undo / Redo)") { onPage(8) }
            Text("Accora v0.8", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun HistoryPage(vm: AppVM, onBack: () -> Unit) {
    var confirm by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Header("History", onBack)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Undo or redo the most recent data change. You will be asked to confirm.", style = MaterialTheme.typography.bodySmall)
            Button({ confirm = 1 }, enabled = vm.undoLabel != null) { Icon(Lucide.Undo, null); Spacer(Modifier.width(8.dp)); Text("Undo: ${vm.undoLabel ?: "nothing"}") }
            OutlinedButton({ confirm = 2 }, enabled = vm.redoLabel != null) { Icon(Lucide.Redo, null); Spacer(Modifier.width(8.dp)); Text("Redo: ${vm.redoLabel ?: "nothing"}") }
        }
    }
    if (confirm != 0) AlertDialog(onDismissRequest = { confirm = 0 },
        title = { Text(if (confirm == 1) "Undo last change?" else "Redo change?") },
        text = { Text(if (confirm == 1) vm.undoLabel ?: "" else vm.redoLabel ?: "") },
        confirmButton = { TextButton({ if (confirm == 1) vm.undo() else vm.redo(); confirm = 0 }) { Text("Confirm") } },
        dismissButton = { TextButton({ confirm = 0 }) { Text("Cancel") } })
}

@Composable
fun QuickAccessPage(vm: AppVM, onBack: () -> Unit) {
    val p = vm.prefs
    val types by vm.allTypes.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val active = types.filter { !it.archived }
    val shown = p.quick.mapNotNull { id -> active.firstOrNull { it.id == id } }
    val hidden = active.filter { t -> p.quick.none { it == t.id } }
    var iconFor by remember { mutableStateOf<AccountType?>(null) }
    Column(Modifier.fillMaxSize()) {
        Header("Quick Access cards", onBack)
        Column(Modifier.padding(horizontal = 12.dp)) {
            SwitchRow("Auto (top 4 types by account count)", p.quickAuto) { auto ->
                if (!auto && p.quick.isEmpty())
                    p.setQuick(active.sortedByDescending { t -> accounts.count { it.typeId == t.id } }.take(4).map { it.id })
                p.setQuickAuto(auto)
            }
            Text(if (p.quickAuto) "Turn off Auto to choose, order and re-icon cards." else "Hold & drag to reorder. Tap icon to change it.",
                style = MaterialTheme.typography.labelSmall)
        }
        if (!p.quickAuto) ReorderPage(shown, { it.id }, { l -> p.setQuick(l.map { it.id }) }, Modifier.weight(1f), footer = {
            item { Text("Not shown", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge) }
            items(hidden, key = { it.id }) { t ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TypeIcon(t, p, 28.dp); Spacer(Modifier.width(10.dp))
                    Text(t.name, Modifier.weight(1f))
                    Act(Lucide.EyeOff, "Show") { p.setQuick(p.quick.toList() + t.id) }
                }
            }
        }) { t, handle, dragging ->
            ManageRow(handle, dragging) {
                Icon(Lucide.Grip, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.padding(horizontal = 10.dp).clickable { iconFor = t }) { TypeIcon(t, p, 30.dp) }
                Text(t.name, Modifier.weight(1f))
                Act(Lucide.Eye, "Hide") { p.setQuick(p.quick.filter { it != t.id }) }
            }
        }
    }
    iconFor?.let { IconPickerDialog(it, p) { iconFor = null } }
}

@Composable
fun AppearancePage(vm: AppVM, onBack: () -> Unit) {
    val p = vm.prefs
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Appearance", onBack)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Mode", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("System", "Light", "Dark").forEachIndexed { i, l -> FilterChip(p.mode == i, { p.setMode(i) }, { Text(l) }) }
            }
            Text("Accent color", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ACCENTS.forEachIndexed { i, a ->
                    FilterChip(p.accent == i, { p.setAccent(i) }, { Text(a.name) },
                        leadingIcon = { Box(Modifier.size(14.dp).clip(CircleShape).background(a.seed)) })
                }
            }
            Text("Font", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold)
FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    for (i in FONTS.indices) {
        val label = FONTS[i].first
        FilterChip(p.font == i, { p.setFont(i) }, { Text(label) })
    }
}
            SwitchRow("Open app on Quick Add", p.startAdd) { p.setStartAdd(it) }
        }
    }
}

@Composable
fun SecurityPage(vm: AppVM, onBack: () -> Unit) {
    val p = vm.prefs
    val act = LocalContext.current as? MainActivity
    var msg by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Security & Privacy", onBack)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwitchRow("App lock (device screen lock / biometrics)", p.lock) {
                if (!it) { p.setLock(false); msg = null }
                else if (act?.canLock() == true) { p.setLock(true); msg = null }
                else msg = "Set a screen lock in your device settings first."
            }
            SwitchRow("Block screenshots & hide in recent apps", p.secure) { p.setSecure(it); act?.applySecure(it) }
            msg?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text("Cards marked Sensitive are masked and excluded from search. Store password hints only, never real passwords.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun DataPage(vm: AppVM, onBack: () -> Unit) {
    val act = LocalContext.current as? MainActivity
    var pending by remember { mutableStateOf<Uri?>(null) }
    val exp = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { vm.exportTo(it) } }
    val imp = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pending = uri }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Import / Export", onBack)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({ act?.skipLock = true; vm.message = null; exp.launch("accora-backup.json") }) { Text("Export backup") }
            OutlinedButton({ act?.skipLock = true; vm.message = null; imp.launch(arrayOf("application/json", "*/*")) }) { Text("Import backup (replaces all data)") }
            vm.message?.let { Text(it) }
            Text("Backup files are NOT encrypted. Keep them private.", style = MaterialTheme.typography.bodySmall)
        }
    }
    pending?.let { u ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Replace all data?") },
            text = { Text("Importing replaces every account, type and card on this device.") },
            confirmButton = { TextButton({ vm.importFrom(u); pending = null }) { Text("Import") } },
            dismissButton = { TextButton({ pending = null }) { Text("Cancel") } })
    }
}

@Composable
fun ArchivePage(vm: AppVM, onBack: () -> Unit) {
    val list by vm.archived.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Header("Archive", onBack)
        if (list.isEmpty()) Text("No archived accounts", Modifier.padding(16.dp))
        LazyColumn(contentPadding = PaddingValues(12.dp)) {
            items(list, key = { it.id }) { a ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name, fontWeight = FontWeight.Bold)
                        if (a.email.isNotEmpty()) Text(a.email, style = MaterialTheme.typography.bodySmall)
                    }
                    Act(Lucide.ArchiveRestore, "Restore") { vm.restoreAccounts(listOf(a.id)) }
                    TextButton({ vm.bulkDelete(listOf(a.id)) }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
fun BackupPage(vm: AppVM, onBack: () -> Unit) {
    val p = vm.prefs
    val ctx = LocalContext.current
    val act = ctx as? MainActivity
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            p.setBackupUri(uri.toString()); Jobs.sync(ctx)
        }
    }
    val fmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Backup & Reminders", onBack)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Review reminder", fontWeight = FontWeight.Bold)
            Text("Notify me when an account has not been checked or edited for:", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Off", 3 to "3 months", 6 to "6 months", 12 to "12 months").forEach { (m, l) ->
                    FilterChip(p.reviewMonths == m, {
                        if (m > 0 && Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            act?.skipLock = true; notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        p.setReviewMonths(m); Jobs.sync(ctx)
                    }, { Text(l) })
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Auto backup", fontWeight = FontWeight.Bold)
            Text(if (p.backupUri.isEmpty()) "No folder chosen" else "Folder: ${Uri.parse(p.backupUri).lastPathSegment}", style = MaterialTheme.typography.bodySmall)
            OutlinedButton({ act?.skipLock = true; pick.launch(null) }) { Text("Choose folder") }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Off", 1 to "Daily", 2 to "Weekly").forEach { (f, l) ->
                    FilterChip(p.backupFreq == f, { p.setBackupFreq(f); Jobs.sync(ctx) }, { Text(l) })
                }
            }
            Button({
                scope.launch { msg = try { withContext(Dispatchers.IO) { BackupJob.run(ctx) } } catch (e: Exception) { "Failed: ${e.message}" } }
            }, enabled = p.backupUri.isNotEmpty()) { Text("Back up now") }
            if (p.lastBackup > 0) Text("Last backup: ${fmt.format(Date(p.lastBackup))}", style = MaterialTheme.typography.bodySmall)
            msg?.let { Text(it) }
            Text("Keeps the 7 newest files in that folder. Backups are not encrypted.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
