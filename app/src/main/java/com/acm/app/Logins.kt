@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.launch
import org.json.JSONObject

/* What each platform is logged in with. A saved choice lives beside the filter presets, so backups keep it. */

private fun loginOf(p: FilterPreset): LoginWays? = runCatching {
    val j = JSONObject(p.definition)
    if (j.optString("kind") != "login") null
    else LoginWays(j.optBoolean("email"), j.optBoolean("phone"), j.optBoolean("user"))
}.getOrNull()

fun loginWays(presets: List<FilterPreset>, platform: String): LoginWays {
    val key = Catalog.key(platform)
    return presets.lastOrNull { it.name == key && loginOf(it) != null }?.let { loginOf(it) }
        ?: defaultLogin(platform, Catalog.category(platform))
}

fun AppVM.setLoginWays(platform: String, ways: LoginWays) {
    if (!ways.email && !ways.phone && !ways.user) return // something has to identify the account
    val key = Catalog.key(platform)
    viewModelScope.launch {
        db.withTransaction {
            dao.presetsOnce().filter { it.name == key && loginOf(it) != null }.forEach { dao.deletePreset(it) }
            val def = JSONObject().put("kind", "login").put("email", ways.email).put("phone", ways.phone).put("user", ways.user)
            dao.insertPreset(FilterPreset(name = key, definition = def.toString()))
        }
    }
}

/** Three switches: which of email, number and username this platform asks for. */
@Composable
fun LoginChips(vm: AppVM, platform: String, presets: List<FilterPreset>) {
    val w = loginWays(presets, platform)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(w.email, { vm.setLoginWays(platform, LoginWays(!w.email, w.phone, w.user)) }, { Text("Email") })
        FilterChip(w.phone, { vm.setLoginWays(platform, LoginWays(w.email, !w.phone, w.user)) }, { Text("Phone number") })
        FilterChip(w.user, { vm.setLoginWays(platform, LoginWays(w.email, w.phone, !w.user)) }, { Text("Username") })
    }
}

@Composable
fun EditLoginDialog(vm: AppVM, platforms: List<String>, onDismiss: () -> Unit) {
    val presets by vm.presets.collectAsState()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("How do you log in?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Saved for each platform. Keep at least one on.", style = MaterialTheme.typography.bodySmall)
                platforms.forEach { p ->
                    Text(p, style = MaterialTheme.typography.titleSmall)
                    LoginChips(vm, p, presets)
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Done") } })
}
