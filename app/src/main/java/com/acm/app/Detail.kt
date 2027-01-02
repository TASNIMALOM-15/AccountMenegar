@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.ui.unit.sp
import com.acm.app.perfectui.BlurHeader
import com.acm.app.perfectui.GlassIconButton
import com.acm.app.perfectui.LocalTopInset
import com.acm.app.perfectui.LocalNavInset
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun openWeb(ctx: Context, address: String) {
    val url = if (address.startsWith("http://") || address.startsWith("https://")) address else "https://$address"
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(ctx, "No app can open this link", Toast.LENGTH_SHORT).show() }
}

/** Full page for one account. Opens read-only; tapping a value copies it. */
@Composable
fun Detail(vm: AppVM, id: Long, onBack: () -> Unit) {
    val index by vm.index.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val values by vm.values.collectAsState()
    val cards by vm.allCards.collectAsState()
    val ctx = LocalContext.current
    var editing by remember(id) { mutableStateOf(false) }
    BackHandler { if (editing) editing = false else onBack() }
    val r = index.firstOrNull { it.id == id }
    if (r == null) {
        Column(Modifier.statusBarsPadding()) { Header("Account", onBack); Empty("Not available", "It may have been deleted or archived.") }
        return
    }
    val a = r.a
    val valMap = remember(values, id) {
        values.filter { it.accountId == id }.sortedBy { it.position }.groupBy({ it.cardId }, { it.value })
    }
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val act = ctx as? MainActivity
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !BrandStore.setCustom(ctx, r.platform, uri))
            Toast.makeText(ctx, "Could not read that image", Toast.LENGTH_SHORT).show()
    }
    var reminding by remember { mutableStateOf(false) }
    if (picking) PlatformPicker({ picking = false }) { n, _ -> vm.setPlatform(listOf(id), n, "Platform"); picking = false }
    val fmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    fun copy(label: String, value: String) { copySecret(ctx, value, "Copied $label"); vm.markUsed(id) }

    BlurHeader(header = {
        Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(onBack) { Icon(Lucide.ArrowLeft, "Back") }
            Text(a.name, Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            GlassIconButton({ vm.undo() }, enabled = vm.undoLabel != null) { Icon(Lucide.Undo, "Undo") }
            Box {
                GlassIconButton({ menu = true }) { Icon(Lucide.More, "More options") }
                GlassDropdown(menu, { menu = false }) {
                    fun close(block: () -> Unit): () -> Unit = { menu = false; block() }
                    GlassItem(if (r.fav) "Remove from favorites" else "Add to favorites", onClick = close { vm.setMeta(listOf(id), FAV_CARD, if (r.fav) "" else "1", "Favorite") })
                    GlassItem(if (r.remindIn == null) "Set reminder" else "Change reminder", onClick = close { reminding = true })
                    if (r.remindIn != null) GlassItem("Reminder done", onClick = close { vm.setReminder(listOf(id), "", "") })
                    GlassItem("Open website", onClick = close {
                        act?.skipLock = true
                        openWeb(ctx, r.x(URL_CARD).ifEmpty { Catalog.website(r.platform) })
                    })
                    GlassItem("Copy summary", onClick = close { copy("summary", Analysis.asText(listOf(r), 2)) })
                    GlassDivider()
                    GlassItem("Change platform", onClick = close { picking = true })
                    GlassItem("Own icon", onClick = close { act?.skipLock = true; pickIcon.launch(arrayOf("image/*")) })
                    GlassItem("Reset icon", onClick = close { BrandStore.setCustom(ctx, r.platform, null) })
                    GlassDivider()
                    GlassItem("Mark reviewed", onClick = close { vm.markReviewed(listOf(id)) })
                    GlassItem("Duplicate", onClick = close {
                        vm.duplicateAccount(r); Toast.makeText(ctx, "Copy created", Toast.LENGTH_SHORT).show()
                    })
                    GlassItem("Archive", onClick = close { vm.bulkArchive(listOf(id)); onBack() })
                    GlassItem("Move to Trash", color = Bad, onClick = close { confirm = true })
                }
            }
        }
    }) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp,
            top = LocalTopInset.current + 8.dp, bottom = LocalNavInset.current + 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
        // step through the list this account was opened from
        val at = vm.browse.indexOf(id)
        if (at >= 0 && vm.browse.size > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Act(Lucide.ChevronLeft, "Previous account", at > 0) { vm.openId = vm.browse[at - 1] }
            Text("${at + 1} of ${vm.browse.size}", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
            Act(Lucide.ChevronRight, "Next account", at < vm.browse.size - 1) { vm.openId = vm.browse[at + 1] }
        }
            }
            item {
                Panel {
                    Row(verticalAlignment = Alignment.Top) {
                        PlatformIcon(r.platform, 64.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.platform, Modifier.clickable { copy("platform name", r.platform) }, style = MaterialTheme.typography.titleLarge)
                            Text(r.category, style = MaterialTheme.typography.bodySmall)
                        }
                        FilledTonalButton({ editing = !editing }) {
                            Icon(if (editing) Lucide.Check else Lucide.Pencil, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (editing) "Done" else "Edit")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (r.fav) Pill("★ Favorite", Warn)
                        Pill(r.status, statusColor(r.status))
                        r.health?.let { Pill("Health $it%", healthColor(it)) }
                        if (r.duplicate) Pill("Duplicate", Warn)
                    }
                    r.remindIn?.let { due ->
                        Text((if (due < 0) "Reminder overdue by ${-due} days" else if (due == 0L) "Reminder is due today" else "Reminder in $due days") +
                            if (r.remindNote.isNotEmpty()) ": ${r.remindNote}" else "",
                            Modifier.clickable { reminding = true }, style = MaterialTheme.typography.bodySmall,
                            color = if (r.remindDue) Bad else MaterialTheme.colorScheme.primary)
                    }
                    if (r.gaps.isNotEmpty()) Text("To improve: ${r.gaps.joinToString(", ")}", color = Bad, style = MaterialTheme.typography.bodySmall)
                }
            }
            val own = cardsFor(a.typeId, cards)
            if (!editing) {
                item {
                    Panel {
                        SectionTitle("Login")
                        Text("Tap a value to copy it", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOf("Name" to a.name, "Email" to a.email, "Username" to r.x(USER_CARD), "Phone" to r.x(PHONE_CARD),
                            "Website" to r.x(URL_CARD)).filter { it.second.isNotBlank() }
                            .forEach { (label, v) -> ViewRow(label, v) { copy(label, v) } }
                    }
                }
                val filled = own.filter { !valMap[it.id].isNullOrEmpty() }
                if (filled.isNotEmpty()) item {
                    Panel {
                        SectionTitle("${r.platform} details")
                        filled.forEach { c ->
                            val v = valMap[c.id].orEmpty().joinToString(", ")
                            key(c.id) {
                                if (c.inputType == "TOGGLE") ViewRow(c.name, if (v == "1") "On" else "Off", copyable = false) {}
                                else ViewRow(c.name, v, c.sensitive) { copy(c.name, v) }
                            }
                        }
                    }
                }
                val other = listOf("Folder" to r.folder, "Tags" to r.tags.joinToString(", "), "Purpose" to a.purpose,
                    "Expiry / renewal" to r.x(EXPIRY_CARD), "Monthly cost" to r.x(COST_CARD),
                    "Priority" to if (r.priority == PRIORITIES[0]) "" else r.priority, "Notes" to a.notes)
                    .filter { it.second.isNotBlank() }
                if (other.isNotEmpty()) item {
                    Panel {
                        SectionTitle("More")
                        other.forEach { (label, v) -> ViewRow(label, v) { copy(label, v) } }
                    }
                }
                val linked = (valMap[LINK_CARD].orEmpty().mapNotNull { it.toLongOrNull() } +
                    values.filter { it.cardId == LINK_CARD && it.value == id.toString() }.map { it.accountId }).distinct()
                    .mapNotNull { other2 -> index.firstOrNull { it.id == other2 } }
                if (linked.isNotEmpty()) item { AccountChips("Linked accounts", linked) { vm.openId = it } }
            } else {
                item {
                    Panel {
                        SectionTitle("Login")
                        InlineText("Name", a.name) { vm.updateBasics(a, "name", it) }
                        InlineText("Email", a.email) { vm.updateBasics(a, "email", it) }
                        InlineText("Username", r.x(USER_CARD)) { vm.setMeta(listOf(id), USER_CARD, it, "Username"); null }
                        InlineText("Phone", r.x(PHONE_CARD)) { vm.setMeta(listOf(id), PHONE_CARD, it, "Phone"); null }
                        InlineText("Website", r.x(URL_CARD)) { vm.setMeta(listOf(id), URL_CARD, it, "Website"); null }
                    }
                }
                if (own.isNotEmpty()) item {
                    Panel {
                        SectionTitle("${r.platform} details")
                        own.forEach { c -> key(c.id) { InlineCard(c, a, valMap[c.id] ?: emptyList(), vm) } }
                    }
                }
                item {
                    Panel {
                        SectionTitle("Organise")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Choice("", STATUSES, STATUSES.indexOf(r.status), Modifier.weight(1f)) {
                                vm.setMeta(listOf(id), STATUS_CARD, if (it == 0) "" else STATUSES[it], "Status")
                            }
                            Choice("", PRIORITIES, PRIORITIES.indexOf(r.priority), Modifier.weight(1f)) {
                                vm.setMeta(listOf(id), PRIORITY_CARD, if (it == 0) "" else PRIORITIES[it], "Priority")
                            }
                        }
                        InlineText("Folder", r.folder) { vm.setMeta(listOf(id), FOLDER_CARD, it, "Folder"); null }
                        InlineText("Tags (comma separated)", r.tags.joinToString(", ")) { vm.setTags(id, it) }
                        InlineText("Purpose", a.purpose) { vm.updateBasics(a, "purpose", it) }
                        InlineText("Expiry / renewal (YYYY-MM-DD)", r.x(EXPIRY_CARD)) {
                            if (it.isNotBlank() && epochDay(it) == null) "Use YYYY-MM-DD"
                            else { vm.setMeta(listOf(id), EXPIRY_CARD, it, "Expiry"); null }
                        }
                        InlineText("Monthly cost", r.x(COST_CARD)) {
                            if (it.isNotBlank() && it.toDoubleOrNull() == null) "Numbers only"
                            else { vm.setMeta(listOf(id), COST_CARD, it, "Cost"); null }
                        }
                        InlineText("Notes", a.notes, lines = 3) { vm.setNotes(id, it); null }
                    }
                }
                item { Panel { LinkSection(a, accounts, values, vm) } }
            }
            val siblings = if (r.email.isEmpty()) emptyList() else index.filter { it.email == r.email && it.id != id }
            if (siblings.isNotEmpty()) item { AccountChips("Same email (${siblings.size})", siblings) { vm.openId = it } }
            item {
                Text("Created ${fmt.format(Date(a.createdAt))} • Updated ${fmt.format(Date(a.updatedAt))}\n" +
                    "Last checked ${fmt.format(Date(lastTouch(a)))} • Opened ${a.useCount} times",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (reminding) ReminderDialog(r.x(REMIND_CARD), r.remindNote, { reminding = false }) { date, note -> vm.setReminder(listOf(id), date, note) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Move ${a.name} to Trash?") },
        text = { Text("You can restore it for $TRASH_DAYS days.") },
        confirmButton = { TextButton({ confirm = false; vm.bulkDelete(listOf(id)); onBack() }) { Text("Move to Trash") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}

/** A saved value as text. Tapping it copies the real value, even while it is masked. */
@Composable
private fun ViewRow(label: String, value: String, sensitive: Boolean = false, copyable: Boolean = true, onCopy: () -> Unit) {
    var reveal by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(enabled = copyable, onClick = onCopy).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (sensitive && !reveal) "••••••••" else value, style = MaterialTheme.typography.bodyLarge)
        }
        if (sensitive) IconButton({ reveal = !reveal }) { Icon(if (reveal) Lucide.EyeOff else Lucide.Eye, "Show or hide") }
        if (copyable) Icon(Lucide.Copy, "Copy $label", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AccountChips(title: String, list: List<Rec>, open: (Long) -> Unit) {
    Panel {
        SectionTitle(title)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.take(40).forEach { s ->
                AssistChip({ open(s.id) }, { Text(s.platform) }, leadingIcon = { PlatformIcon(s.platform, 18.dp) })
            }
        }
    }
}

@Composable
fun ReminderDialog(date: String, note: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var d by remember { mutableStateOf(date.ifEmpty { dateAfter(7) }) }
    var n by remember { mutableStateOf(note) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Tomorrow" to 1, "1 week" to 7, "1 month" to 30, "3 months" to 90, "1 year" to 365).forEach { (l, days) ->
                        val value = dateAfter(days)
                        FilterChip(d == value, { d = value }, { Text(l) })
                    }
                }
                OutlinedTextField(d, { d = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Date (YYYY-MM-DD)") },
                    isError = epochDay(d) == null)
                OutlinedTextField(n, { n = it }, Modifier.fillMaxWidth(), label = { Text("What to do (optional)") })
            }
        },
        confirmButton = { TextButton({ onSave(d.trim(), n.trim()); onDismiss() }, enabled = epochDay(d) != null) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}
