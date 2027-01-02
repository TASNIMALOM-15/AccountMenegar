@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/* Shared building blocks, so every screen looks and behaves the same way. */

fun levelColor(level: Int): Color = if (level >= 2) Bad else if (level == 1) Warn else Color(0xFF6B8AF0)

@Composable
fun SectionHeader(title: String, action: String = "", icon: ImageVector? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
        }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (action.isNotEmpty()) TextButton(onAction) { Text(action) }
    }
}

@Composable
fun ScoreRing(score: Int, color: Color, track: Color, textColor: Color) {
    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(progress = { score / 100f }, modifier = Modifier.fillMaxSize(), color = color,
            strokeWidth = 8.dp, trackColor = track, strokeCap = StrokeCap.Round)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$score", color = textColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
            Text("score", color = textColor, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun IssueRow(issue: Issue, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).height(34.dp).clip(RoundedCornerShape(50)).background(levelColor(issue.level)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(issue.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(issue.action, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${issue.ids.size}", style = MaterialTheme.typography.titleLarge, color = levelColor(issue.level))
        }
    }
}

/** Small column chart. Labels are shown under each bar. */
@Composable
fun MonthBars(data: List<Pair<String, Int>>) {
    val max = data.maxOfOrNull { it.second } ?: 0
    Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        data.forEach { (month, n) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$n", style = MaterialTheme.typography.labelSmall)
                val h = if (max == 0) 2f else 2f + 78f * n / max
                Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary))
                Text(month.takeLast(2), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

fun shareText(ctx: Context, text: String) {
    if (text.length > 200_000) {
        Toast.makeText(ctx, "Too large to share. Use Export CSV instead.", Toast.LENGTH_LONG).show()
        return
    }
    (ctx as? MainActivity)?.skipLock = true
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(Intent.createChooser(i, "Share")) }
}

@Composable
fun ConfirmDialog(title: String, text: String, ok: String, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
        // act first: closing clears the state that the action reads
        confirmButton = { TextButton({ onOk(); onDismiss() }) { Text(ok) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

/** Name + instruction for a new work queue. */
@Composable
fun TaskDialog(vm: AppVM, ids: List<Long>, suggested: String, hint: String, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(suggested) }
    var note by remember { mutableStateOf(hint) }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Work through ${ids.size} accounts") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("One account at a time, with your progress saved.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Task name") })
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("What to do on each account") })
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ err = vm.createTask(name, note, ids); if (err == null) onDismiss() }) { Text("Start") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}
