@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.ui.unit.sp
import com.acm.app.perfectui.BlurHeader
import com.acm.app.perfectui.LocalTopInset
import com.acm.app.perfectui.LocalNavInset
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val QUICK = listOf("★ Favorites" to "is:fav", "Due" to "is:due", "Weak" to "is:weak", "Duplicates" to "is:dup",
    "Expiring" to "is:expiring", "Locked" to "is:locked", "Not checked" to "is:stale", "Critical" to "is:critical",
    "No recovery" to "is:norecovery", "No email" to "is:noemail", "Added this week" to "added:7")

private const val SEARCH_HELP = """Type words to search everything except sensitive fields.

name:  email:  user:  platform:  type:  category:
folder:  tag:  status:  priority:  purpose:  note:
phone:  recovery:  domain:  added:30
is:fav  is:weak  is:dup  is:due  is:expiring
is:locked  is:stale  is:critical  is:used
has:notes  has:phone  has:tag  has:folder
has:link  has:expiry  has:reminder

"two words" searches a phrase.
-tag:old leaves matches out."""

@Composable
fun Vault(vm: AppVM, onFilters: () -> Unit, onAdd: () -> Unit) {
    val all by vm.index.collectAsState()
    val presets by vm.presets.collectAsState()
    val views = remember(presets) { presets.mapNotNull { Meta.view(it) } }
    var closed by remember { mutableStateOf(setOf<String>()) }
    var compact by remember { mutableStateOf(vm.prefs.compact) }
    var help by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var removeView by remember { mutableStateOf<SavedView?>(null) }
    val focus = vm.focus
    val pool = remember(all, focus) { if (focus == null) all else all.filter { it.id in focus.ids } }
    val shown = remember(pool, vm.query, vm.sortMode) { sortRecs(Search.filter(pool, vm.query), vm.sortMode) }
    val groups = remember(shown, vm.groupMode) { groupRecs(shown, vm.groupMode) }
    val shownIds = remember(groups) { groups.flatMap { g -> g.second.map { it.id } } }
    val listState = rememberLazyListState()
    BackHandler(vm.focus != null && vm.selected.isEmpty()) { vm.focus = null }
    BackHandler(vm.selected.isNotEmpty()) { vm.selected.clear() }
    val selectedSet = vm.selected.toHashSet()

    BlurHeader(header = {
        // always visible, so selection actions stay reachable while scrolled
        Row(Modifier.fillMaxWidth().height(72.dp).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.selected.isEmpty()) Text("Accounts", fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Box(Modifier.weight(1f)) { Toolbar(vm, shownIds) }
        }
    }) {
    Box(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize().imePadding(), state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 18.dp, top = LocalTopInset.current + 4.dp,
                        bottom = LocalNavInset.current + 88.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item(key = "controls") {
                        Column {
            OutlinedTextField(vm.query, { vm.query = it }, Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                singleLine = true, shape = RoundedCornerShape(28.dp),
                placeholder = { Text("Search ${all.size} accounts") },
                leadingIcon = { Icon(Lucide.Search, null) },
                trailingIcon = {
                    if (vm.query.isNotEmpty()) IconButton({ vm.query = "" }) { Icon(Lucide.X, "Clear") }
                    else TextButton({ help = true }) { Text("?") }
                })
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                views.forEach { v ->
                    InputChip(false, { vm.applyView(v) }, { Text(v.name) }, trailingIcon = {
                        IconButton({ removeView = v }, Modifier.size(20.dp)) { Icon(Lucide.X, "Delete view", Modifier.size(14.dp)) }
                    })
                }
                if (vm.query.isNotBlank() || vm.groupMode != 0 || vm.sortMode != 0)
                    AssistChip({ saving = true }, { Text("Save view") }, leadingIcon = { Icon(Lucide.Plus, null, Modifier.size(16.dp)) })
                QUICK.forEach { (label, token) ->
                    val on = token in Search.tokens(vm.query)
                    FilterChip(on, {
                        vm.query = if (on) Search.tokens(vm.query).filter { it != token }.joinToString(" ") { quoted(it) }
                        else (vm.query.trim() + " " + token).trim()
                    }, { Text(label) })
                }
                AssistChip(onFilters, { Text("Advanced filters") }, leadingIcon = { Icon(Lucide.Filter, null, Modifier.size(16.dp)) })
            }
            if (focus != null) Row(Modifier.padding(horizontal = 16.dp)) {
                InputChip(true, { vm.focus = null }, { Text("${focus.label} (${pool.size})") },
                    trailingIcon = { Icon(Lucide.X, "Show all accounts", Modifier.size(16.dp)) })
            }
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${shown.size} of ${all.size}", style = MaterialTheme.typography.labelMedium)
                TextButton({ options = !options }) { Text(if (options) "Hide options" else "Sort & group") }
            }
            if (options) Column(Modifier.padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // index 3 is the old "account type" grouping, which is the same as Platform now
                    val modes = GROUPS.indices.filter { it != 3 }
                    Choice("", modes.map { GROUPS[it] }, modes.indexOf(vm.groupMode).coerceAtLeast(0), Modifier.weight(1f)) { vm.groupMode = modes[it]; closed = emptySet() }
                    Choice("", SORTS, vm.sortMode, Modifier.weight(1f)) { vm.sortMode = it }
                }
                Row {
                    TextButton({ compact = !compact; vm.prefs.putCompact(compact) }) { Text(if (compact) "Show details" else "Make rows smaller") }
                    if (vm.groupMode != 0) TextButton({
                        closed = if (closed.isEmpty()) groups.map { it.first }.toSet() else emptySet()
                    }) { Text(if (closed.isEmpty()) "Close all groups" else "Open all groups") }
                }
            }
            if (shown.isEmpty()) Empty(if (all.isEmpty()) "No accounts yet" else "No matches",
                if (all.isEmpty()) "Tap + to add one, or use Tools → Import." else "Change the search or remove a chip.")
                        }
                    }
                    groups.forEach { (name, list) ->
                        if (vm.groupMode != 0) item(key = "g:" + name.lowercase()) {
                            Row(Modifier.fillMaxWidth().combinedClickable(
                                onLongClick = { vm.selected.addAll(list.map { it.id }.filter { it !in selectedSet }) }) {
                                closed = if (name in closed) closed - name else closed + name
                            }.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (vm.groupMode == 1) { PlatformIcon(name, 24.dp); Spacer(Modifier.width(8.dp)) }
                                Text(name, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${list.size}", color = MaterialTheme.colorScheme.primary)
                                Icon(if (name in closed) Lucide.ChevronRight else Lucide.ChevronDown, null, Modifier.size(18.dp))
                            }
                        }
                        if (name !in closed) items(list, key = { it.id }) { r ->
                            AccountRow(r, vm, r.id in selectedSet, compact, shownIds)
                        }
                    }
                }
                if (shown.size > 40) FastScroll(listState, Modifier.align(Alignment.CenterEnd).padding(top = LocalTopInset.current, bottom = LocalNavInset.current))
        if (vm.selected.isEmpty()) FloatingActionButton(onAdd, Modifier.align(Alignment.BottomEnd).padding(bottom = LocalNavInset.current).padding(20.dp)) { Icon(Lucide.Plus, "Add account") }
    }
    }
    if (help) AlertDialog(onDismissRequest = { help = false }, title = { Text("Search tips") }, text = { Text(SEARCH_HELP) },
        confirmButton = { TextButton({ help = false }) { Text("Close") } })
    if (saving) NameDialog("Save this view", "", { saving = false }) { vm.saveView(it) }
    removeView?.let { v ->
        ConfirmDialog("Delete view \"${v.name}\"?", "Only the saved view is removed.", "Delete", { removeView = null }) {
            presets.firstOrNull { it.id == v.id }?.let { vm.deletePreset(it) }
        }
    }
}

/** Keeps a search token with spaces in one piece when the query is rebuilt. */
private fun quoted(token: String): String = if (token.any { it.isWhitespace() }) "\"$token\"" else token

/** Drag to jump anywhere in a long list. */
@Composable
private fun FastScroll(state: LazyListState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val total = state.layoutInfo.totalItemsCount
    val fraction = if (total <= 1) 0f else (state.firstVisibleItemIndex.toFloat() / (total - 1)).coerceIn(0f, 1f)
    Column(modifier.fillMaxHeight().width(18.dp).pointerInput(state) {
        detectVerticalDragGestures { change, _ ->
            change.consume()
            val count = state.layoutInfo.totalItemsCount
            val f = (change.position.y / size.height).coerceIn(0f, 1f)
            if (count > 0) scope.launch { state.scrollToItem((f * (count - 1)).toInt()) }
        }
    }, horizontalAlignment = Alignment.CenterHorizontally) {
        // the two weights place the thumb in proportion to the list position
        Spacer(Modifier.weight(fraction + 0.001f))
        Box(Modifier.width(6.dp).height(48.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
        Spacer(Modifier.weight(1.001f - fraction))
    }
}

@Composable
fun AccountRow(r: Rec, vm: AppVM, selected: Boolean, compact: Boolean, order: List<Long> = emptyList()) {
    val ctx = LocalContext.current
    Surface(shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest) {
        Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = { selectRange(vm, r.id, order) }) {
            if (vm.selected.isNotEmpty()) vm.toggleSel(r.id) else { vm.browse = order; vm.openId = r.id; vm.markUsed(r.id) }
        }.padding(start = 12.dp, end = 4.dp, top = if (compact) 6.dp else 12.dp, bottom = if (compact) 6.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (vm.selected.isNotEmpty()) Checkbox(selected, { vm.toggleSel(r.id) })
            PlatformIcon(r.platform, if (compact) 30.dp else 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text((if (r.fav) "★ " else "") + r.a.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = r.a.email.ifEmpty { r.x(USER_CARD).ifEmpty { r.platform } }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!compact) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (r.status != "Active") Pill(r.status, statusColor(r.status))
                    if (r.priority != "Normal") Pill(r.priority, if (r.priority == "Low") Good else Warn)
                    if (r.folder.isNotEmpty()) Pill(r.folder, MaterialTheme.colorScheme.primary)
                    if (r.duplicate) Pill("Duplicate", Warn)
                    val due = r.remindIn
                    if (due != null) Pill(if (due <= 0) "Reminder due" else "Reminder ${due}d", if (due <= 0) Bad else Warn)
                    val e = r.expiryIn
                    if (e != null && e <= 30) Pill(if (e < 0) "Expired" else "${e}d left", Bad)
                    r.tags.take(3).forEach { Pill("#$it", MaterialTheme.colorScheme.primary) }
                }
            }
            r.health?.let { Text("$it%", color = healthColor(it), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
            IconButton({
                val v = r.a.email.ifEmpty { r.x(USER_CARD).ifEmpty { r.a.name } }
                copySecret(ctx, v, "Copied"); vm.markUsed(r.id)
            }) { Icon(Lucide.Copy, "Copy login", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary) }
        }
    }
}

/** Long press starts a selection; a second long press selects everything in between. */
private fun selectRange(vm: AppVM, id: Long, order: List<Long>) {
    val anchor = vm.selected.lastOrNull()
    val from = if (anchor == null) -1 else order.indexOf(anchor)
    val to = order.indexOf(id)
    if (from < 0 || to < 0 || from == to) { vm.toggleSel(id); return }
    val have = vm.selected.toHashSet()
    val range = if (from < to) order.subList(from, to + 1) else order.subList(to, from + 1).reversed()
    vm.selected.addAll(range.filter { it !in have })
}
