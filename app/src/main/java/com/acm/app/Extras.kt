@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun LinkSection(a: Account, accounts: List<Account>, values: List<FieldValue>, vm: AppVM) {
    val byId = accounts.associateBy { it.id }
    val out = values.filter { it.accountId == a.id && it.cardId == LINK_CARD }.mapNotNull { it.value.toLongOrNull() }.mapNotNull { byId[it] }
    val inc = values.filter { it.cardId == LINK_CARD && it.value == a.id.toString() }.mapNotNull { byId[it.accountId] }
    var pick by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Linked accounts (tap to unlink)", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            out.forEach { t ->
                InputChip(false, { vm.removeLink(a.id, t.id) }, { Text("→ ${t.name}") },
                    trailingIcon = { Icon(Lucide.X, "Unlink", Modifier.size(16.dp)) })
            }
            AssistChip({ pick = true }, { Text("Link") }, leadingIcon = { Icon(Lucide.Plus, null, Modifier.size(16.dp)) })
        }
        if (inc.isNotEmpty()) Text("Used by: " + inc.joinToString { it.name }, style = MaterialTheme.typography.labelSmall)
    }
    if (pick) LinkDialog(accounts.filter { it.id != a.id }, { vm.addLink(a.id, it.id); pick = false }) { pick = false }
}

@Composable
fun LinkDialog(list: List<Account>, onPick: (Account) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = list.filter { q.isBlank() || it.name.contains(q, true) || it.email.contains(q, true) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Link to account") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search") })
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(shown, key = { it.id }) { a ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(a) }.padding(vertical = 8.dp)) {
                            Text(a.name); if (a.email.isNotEmpty()) Text(a.email, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } })
}
