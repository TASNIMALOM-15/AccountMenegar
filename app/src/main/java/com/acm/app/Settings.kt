@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import com.acm.app.perfectui.BlurHeader
import com.acm.app.perfectui.LocalTopInset
import com.acm.app.perfectui.LocalNavInset
import com.acm.app.perfectui.SettingsGroup
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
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
        2 -> CardsManager(vm, back)
        3 -> AppearancePage(vm, back)
        4 -> SecurityPage(vm, back)
        5 -> DataPage(vm, back)
        6 -> ArchivePage(vm, back)
        8 -> HistoryPage(vm, back)
        9 -> BackupPage(vm, back)
        else -> {
            val open: (Int) -> Unit = { n ->
                when (n) {
                    10 -> vm.screen = "organize"
                    11 -> vm.screen = "trash"
                    12 -> vm.screen = "activity"
                    13 -> vm.screen = "contacts"
                    else -> onPage(n)
                }
            }
            BlurPage("Settings", null) {
                SettingsGroup {
                    navRow(AIcon.Eye, "Appearance", "Theme, accent and font") { open(3) }
                }
                SettingsGroup {
                    navRow(AIcon.Mail, "Emails & numbers", "Saved logins and where they are used") { open(13) }
                    navRow(AIcon.List, "Fields of each platform", "Choose what every platform asks for") { open(2) }
                    navRow(AIcon.Archive, "Archive", "Restore hidden accounts") { open(6) }
                    navRow(AIcon.Folder, "Organize", "Folders, tags and platforms") { open(10) }
                    navRow(AIcon.Trash, "Trash", "Deleted accounts, kept for 30 days") { open(11) }
                }
                SettingsGroup {
                    navRow(AIcon.EyeOff, "Security & Privacy", "App lock and screenshots") { open(4) }
                    navRow(AIcon.Cloud, "Backup & Reminders", "Auto backup and review alerts") { open(9) }
                    navRow(AIcon.Send, "Import / Export", "Move data as JSON") { open(5) }
                    navRow(AIcon.Undo, "History", "Undo or redo changes") { open(8) }
                    navRow(AIcon.List, "Activity log", "Everything that changed, with time") { open(12) }
                }
                Text("Accora v0.26 • Logos: theSVG, SVG Logos, Simple Icons. Trademarks belong to their owners.", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun HistoryPage(vm: AppVM, onBack: () -> Unit) {
    var confirm by remember { mutableIntStateOf(0) }
    BlurPage("History", onBack) {
        Panel {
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
fun AppearancePage(vm: AppVM, onBack: () -> Unit) {
    val p = vm.prefs
    BlurPage("Appearance", onBack) {
        Panel {
            Text("Mode", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("System" to Lucide.Smartphone, "Light" to Lucide.Sun, "Dark" to Lucide.Moon, "AMOLED black" to Lucide.Moon)
                    .forEachIndexed { i, (l, icon) ->
                        FilterChip(p.mode == i, { p.putMode(i) }, { Text(l) }, leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) })
                    }
            }
            Text("Accent color", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ACCENTS.forEachIndexed { i, a ->
                    FilterChip(p.accent == i, { p.putAccent(i) }, { Text(a.name) },
                        leadingIcon = {
                            val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                            Box(Modifier.size(20.dp).clip(CircleShape).background(if (dark) Color(0xFF111318) else Color.White), Alignment.Center) {
                                Box(Modifier.size(14.dp).clip(CircleShape).background(mainColor(a, dark)))
                            }
                        })
                }
            }
            Text("Font", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FONTS.forEachIndexed { i, (l, _) -> FilterChip(p.font == i, { p.putFont(i) }, { Text(l) }) }
            }
            SwitchRow("Open app on Quick Add", p.startAdd) { p.putStartAdd(it) }
        }
    }
}

@Composable
fun SecurityPage(vm: AppVM, onBack: () -> Unit) {
    val p = vm.prefs
    val act = LocalContext.current as? MainActivity
    var msg by remember { mutableStateOf<String?>(null) }
    BlurPage("Security & Privacy", onBack) {
        Panel {
            SwitchRow("App lock (device screen lock / biometrics)", p.lock) {
                if (!it) { p.putLock(false); msg = null }
                else if (act?.canLock() == true) { p.putLock(true); msg = null }
                else msg = "Set a screen lock in your device settings first."
            }
            SwitchRow("Block screenshots & hide in recent apps", p.secure) { p.putSecure(it); act?.applySecure(it) }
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
    BlurPage("Import / Export", onBack) {
        Panel {
            Button({ act?.skipLock = true; vm.message = null; exp.launch("accora-backup.json") }) { Text("Export backup") }
            OutlinedButton({ act?.skipLock = true; vm.message = null; imp.launch(arrayOf("application/json", "*/*")) }) { Text("Import backup (replaces all data)") }
            vm.message?.let { Text(it) }
            Text("Backup files are NOT encrypted. Keep them private.", style = MaterialTheme.typography.bodySmall)
        }
    }
    pending?.let { u ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Replace all data?") },
            text = { Text("Importing replaces every account, platform and field on this device.") },
            confirmButton = { TextButton({ vm.importFrom(u); pending = null }) { Text("Import") } },
            dismissButton = { TextButton({ pending = null }) { Text("Cancel") } })
    }
}

@Composable
fun ArchivePage(vm: AppVM, onBack: () -> Unit) {
    val all by vm.archived.collectAsState()
    val values by vm.values.collectAsState()
    val trashed = remember(values) { values.filter { it.cardId == TRASH_CARD }.map { it.accountId }.toHashSet() }
    val list = all.filter { it.id !in trashed }
    BlurHeader(header = { Header("Archive", onBack) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp,
            top = LocalTopInset.current + 12.dp, bottom = LocalNavInset.current + 12.dp)) {
            if (list.isEmpty()) item { Text("No archived accounts", Modifier.padding(4.dp)) }
            items(list, key = { it.id }) { a ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.name, fontWeight = FontWeight.Bold)
                        if (a.email.isNotEmpty()) Text(a.email, style = MaterialTheme.typography.bodySmall)
                    }
                    Act(Lucide.ArchiveRestore, "Restore") { vm.restoreAccounts(listOf(a.id)) }
                    TextButton({ vm.bulkDelete(listOf(a.id)) }) { Text("Trash") }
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
            p.putBackupUri(uri.toString()); Jobs.sync(ctx)
        }
    }
    val fmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }
    BlurPage("Backup & Reminders", onBack) {
        Panel {
            Text("Review reminder", fontWeight = FontWeight.Bold)
            Text("Notify me when an account has not been checked or edited for:", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Off", 3 to "3 months", 6 to "6 months", 12 to "12 months").forEach { (m, l) ->
                    FilterChip(p.reviewMonths == m, {
                        if (m > 0 && Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            act?.skipLock = true; notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        p.putReviewMonths(m); Jobs.sync(ctx)
                    }, { Text(l) })
                }
            }
            SwitchRow("Notify me about due reminders and expiring accounts", p.dueAlerts) { on ->
                if (on && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    act?.skipLock = true; notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                p.putDueAlerts(on); Jobs.sync(ctx)
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Auto backup", fontWeight = FontWeight.Bold)
            Text(if (p.backupUri.isEmpty()) "No folder chosen" else "Folder: ${Uri.parse(p.backupUri).lastPathSegment}", style = MaterialTheme.typography.bodySmall)
            OutlinedButton({ act?.skipLock = true; pick.launch(null) }) { Text("Choose folder") }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Off", 1 to "Daily", 2 to "Weekly").forEach { (f, l) ->
                    FilterChip(p.backupFreq == f, { p.putBackupFreq(f); Jobs.sync(ctx) }, { Text(l) })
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

/** Settings layout of the UI kit: glass top bar, content scrolls beneath it with the fading blur. */
@Composable
private fun BlurPage(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    BlurHeader(header = { if (onBack == null) ScreenTitle(title) else Header(title, onBack) }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(top = LocalTopInset.current, bottom = LocalNavInset.current)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
