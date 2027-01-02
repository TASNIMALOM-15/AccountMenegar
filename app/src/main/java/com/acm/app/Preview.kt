@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/** One field exactly as Quick Add draws it. The live previews use this too, so they cannot differ. */
@Composable
fun CardField(c: InputCard, value: String, explain: Boolean = false, onChange: (String) -> Unit) {
    val title = c.name.ifBlank { "Field name" }
    when (c.inputType) {
        "TOGGLE" -> Column {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                Switch(value == "1", { onChange(if (it) "1" else "0") })
            }
            if (explain) Text("Nothing to write: switch it on if the account has this", style = MaterialTheme.typography.labelSmall)
        }
        "DROPDOWN", "MULTI" -> Column {
            Text(title + if (c.required) " *" else "", style = MaterialTheme.typography.labelMedium)
            val options = c.options.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (options.isEmpty()) Text("Write the options below to see them here", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { o -> FilterChip(o in value.split(","), { onChange(toggleChoice(c.inputType, value, o)) }, { Text(o) }) }
            }
        }
        else -> {
            var reveal by remember { mutableStateOf(false) }
            OutlinedTextField(
                value, onChange, Modifier.fillMaxWidth(),
                label = { Text(title + (if (c.required) " *" else "") + if (c.multiple) " (comma separated)" else "") },
                placeholder = { Text(if (c.inputType == "DATE") "YYYY-MM-DD" else "e.g. " + fieldExample(c.name, c.inputType)) },
                supportingText = if (explain) ({ Text("You will write here, for example: " + fieldExample(c.name, c.inputType)) }) else null,
                singleLine = c.inputType != "LONGTEXT",
                visualTransformation = if (c.sensitive && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
                trailingIcon = if (c.sensitive) ({
                    IconButton({ reveal = !reveal }) { Icon(if (reveal) Lucide.EyeOff else Lucide.Eye, "Show or hide") }
                }) else null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = when (c.inputType) {
                        "NUMBER" -> KeyboardType.Number; "EMAIL" -> KeyboardType.Email
                        "URL" -> KeyboardType.Uri; else -> KeyboardType.Text
                    }, imeAction = ImeAction.Next))
        }
    }
}

/** The field being made or edited, usable, with a plain sentence for what each setting does. */
@Composable
fun FieldPreview(c: InputCard, vm: AppVM) {
    var value by remember(c.inputType, c.defaultValue) { mutableStateOf(c.defaultValue) }
    val parts = (if (c.multiple || c.inputType == "MULTI") value.split(",") else listOf(value)).map { it.trim() }.filter { it.isNotEmpty() }
    val toggle = c.inputType == "TOGGLE"
    val filled = if (toggle) value == "1" else parts.isNotEmpty()
    val invalid = !toggle && parts.any { !vm.valid(c, it) }
    val problem = when {
        c.required && !filled -> "Empty: cannot save"
        invalid -> "Invalid value"
        else -> null
    }
    val notes = listOfNotNull(
        "Saved as ${parts.size} values".takeIf { c.multiple && parts.size > 1 },
        (if (filled) "Health: counted" else "Health: lower").takeIf { c.scored },
        "Hidden, not searched".takeIf { c.sensitive },
        if (c.filterable) "In Filters" else "Not in Filters"
    )
    Panel {
        Text("This is how it will look", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        CardField(c, value, true) { value = it }
        Text(problem ?: notes.joinToString(" • "), style = MaterialTheme.typography.labelSmall,
            color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
