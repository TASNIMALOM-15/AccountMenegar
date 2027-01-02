package com.acm.app

import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

const val ALL_PLATFORMS = 0
const val ALL_OPENED = 1
const val ALL_FREQUENT = 2
const val ALL_ADDED = 3

private class Entry(val icon: String, val title: String, val sub: String, val open: () -> Unit)

/** The whole of one Home card, as a grid of logos. */
@Composable
fun AllPage(vm: AppVM, goAccounts: () -> Unit) {
    val recs by vm.index.collectAsState()
    val kind = vm.allKind
    var q by rememberSaveable { mutableStateOf("") }
    fun account(r: Rec, extra: String) = Entry(r.platform, r.a.name, extra.ifEmpty { r.a.email }) {
        vm.browse = emptyList(); vm.openId = r.id; vm.markUsed(r.id)
    }
    val entries = remember(recs, kind) {
        when (kind) {
            ALL_PLATFORMS -> groupRecs(recs, 1).map { (name, list) ->
                Entry(name, name, "${list.size}") {
                    vm.focus = null; vm.query = "platform:\"$name\""; vm.groupMode = 0; vm.screen = ""; goAccounts()
                }
            }
            ALL_OPENED -> recs.filter { it.a.lastUsedAt > 0 }.sortedByDescending { it.a.lastUsedAt }.map { account(it, "") }
            ALL_FREQUENT -> recs.filter { it.a.useCount > 0 }.sortedByDescending { it.a.useCount }.map { account(it, "${it.a.useCount}×") }
            else -> recs.sortedByDescending { it.a.createdAt }.map { account(it, "") }
        }
    }
    val title = when (kind) {
        ALL_PLATFORMS -> "All platforms"
        ALL_OPENED -> "Recently opened"
        ALL_FREQUENT -> "Frequently used"
        else -> "Recently added"
    }
    val s = q.trim()
    val shown = if (s.isEmpty()) entries else entries.filter { it.title.contains(s, true) || it.sub.contains(s, true) || it.icon.contains(s, true) }
    GlassPage("$title (${entries.size})", { vm.screen = "" }) {
        LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.fillMaxSize().imePadding(), contentPadding = pagePadding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Search") })
        if (shown.isEmpty()) Empty("Nothing here", if (s.isEmpty()) "It fills up as you use your accounts." else "Try another word.")
                }
            }
            items(shown) { e ->
                Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { e.open() }.padding(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    PlatformIcon(e.icon, 46.dp)
                    Text(e.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(e.sub, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
