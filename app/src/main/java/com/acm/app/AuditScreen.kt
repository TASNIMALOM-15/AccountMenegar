@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Every problem in the vault, worst first, each with a way to fix it. */
@Composable
fun AuditScreen(vm: AppVM, goAccounts: () -> Unit) {
    BackHandler { vm.screen = "" }
    val recs by vm.index.collectAsState()
    val issues = remember(recs) { Audit.run(recs) }
    val score = remember(recs, issues) { Audit.score(recs, issues) }
    val byId = remember(recs) { recs.associateBy { it.id } }
    var open by rememberSaveable { mutableStateOf("") }
    var task by remember { mutableStateOf<Issue?>(null) }

    GlassPage("Action Center", { vm.screen = "" }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScoreRing(score, healthColor(score), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Vault score", fontWeight = FontWeight.Bold)
                            Text("${issues.count { it.level == 2 }} urgent • ${issues.count { it.level == 1 }} to fix • ${issues.count { it.level == 0 }} to tidy",
                                style = MaterialTheme.typography.bodySmall)
                            Text("${recs.size} accounts checked", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (issues.isEmpty()) item { Empty("All clear", "No problems found in your accounts.") }
            items(issues, key = { it.key }) { issue ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    IssueRow(issue) { open = if (open == issue.key) "" else issue.key }
                    if (open == issue.key) Panel {
                        Text(issue.why, style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ task = issue }) { Text("Work through") }
                            OutlinedButton({ vm.focusOn(issue.title, issue.ids); goAccounts() }) { Text("Show list") }
                        }
                        issue.ids.take(5).mapNotNull { byId[it] }.forEach { r ->
                            Row(Modifier.fillMaxWidth().clickable { vm.browse = issue.ids; vm.openId = r.id }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                PlatformIcon(r.platform, 28.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(r.a.name + if (r.a.email.isNotEmpty()) "  •  ${r.a.email}" else "", Modifier.weight(1f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (issue.ids.size > 5) Text("+ ${issue.ids.size - 5} more", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
    task?.let { TaskDialog(vm, it.ids, it.title, it.action) { task = null } }
}
