@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.acm.app

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val CATALOG: List<Pair<String, String>> = listOf(
    "Email" to "Gmail,Outlook,Hotmail,Yahoo Mail,Proton Mail,Tutanota,Zoho Mail,iCloud Mail,AOL,GMX,Yandex Mail,Mail.com,Fastmail",
    "Cloud" to "Google Drive,OneDrive,Dropbox,MEGA,TeraBox,iCloud,pCloud,MediaFire,Box,Proton Drive,Degoo,Yandex Disk,Icedrive,Internxt,Koofr,Sync.com",
    "Social" to "Facebook,Instagram,X,TikTok,Snapchat,LinkedIn,Reddit,Pinterest,Threads,Tumblr,Quora,Bluesky,Mastodon,VK,Likee",
    "Chat" to "Telegram,WhatsApp,Messenger,Signal,Discord,imo,Viber,WeChat,Line,Skype,Slack,Zoom,Microsoft Teams",
    "AI" to "ChatGPT,Claude,Gemini,Copilot,Perplexity,DeepSeek,Grok,Midjourney,Poe,Hugging Face,ElevenLabs,Suno,Leonardo AI,Runway",
    "Developer" to "GitHub,GitLab,Bitbucket,Stack Overflow,Vercel,Netlify,Cloudflare,Firebase,AWS,Azure,Google Cloud,DigitalOcean,Heroku,Render,Supabase,Replit,Docker Hub,npm",
    "Company" to "Google,Microsoft,Apple,Amazon,Samsung,Xiaomi,Huawei,Adobe",
    "Video & music" to "YouTube,Netflix,Prime Video,Disney+,Hotstar,Hoichoi,Chorki,Bongo,Toffee,Spotify,Apple Music,SoundCloud,Twitch,Vimeo,Crunchyroll",
    "Finance" to "bKash,Nagad,Rocket,Upay,PayPal,Payoneer,Wise,Skrill,Neteller,Stripe,Binance,Bybit,OKX,Coinbase,KuCoin,Trust Wallet,MetaMask",
    "Shopping" to "Daraz,AliExpress,Alibaba,eBay,Temu,Shein,Flipkart,Rokomari,Chaldal,Foodpanda,Pathao,Uber",
    "Work" to "Upwork,Fiverr,Freelancer,PeoplePerHour,Toptal,Indeed,Bdjobs,Notion,Trello,Asana,Canva,Figma",
    "Gaming" to "Steam,Epic Games,PlayStation,Xbox,Nintendo,Roblox,Garena Free Fire,PUBG Mobile,Riot Games,EA,Ubisoft",
    "Learning" to "Coursera,Udemy,edX,Khan Academy,Duolingo,10 Minute School,Skillshare",
    "Hosting & security" to "Namecheap,GoDaddy,Hostinger,WordPress,Blogger,NordVPN,ExpressVPN,Surfshark,Bitwarden,LastPass,Authy")

private val ALL_PLATFORMS = CATALOG.flatMap { (cat, names) -> names.split(",").map { it to cat } }

@Composable
fun Monogram(name: String) {
    val hue = ((name.trim().lowercase().hashCode() % 360) + 360) % 360
    Box(Modifier.size(40.dp).background(Color.hsv(hue.toFloat(), .65f, .65f), CircleShape), contentAlignment = Alignment.Center) {
        Text(name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
            color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PlatformPicker(onClose: () -> Unit, onPick: (String, String) -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onClose, title = { Text("Choose a platform") },
        confirmButton = { TextButton(onClose) { Text("Cancel") } },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search name or category") }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(ALL_PLATFORMS.filter { it.first.contains(q, true) || it.second.contains(q, true) }) { (n, c) ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(n, c) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Monogram(n)
                            Column { Text(n); Text(c, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        })
}

@Composable
fun Hub(vm: AppVM) {
    val accounts by vm.accounts.collectAsState()
    val types by vm.types.collectAsState()
    val values by vm.values.collectAsState()
    val ctx = LocalContext.current
    var mode by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<List<Long>?>(null) }
    val groups = remember(accounts, values, mode) {
        val pairs = if (mode == 2) {
            val byId = accounts.associateBy { it.id }
            values.filter { it.cardId == TAG_CARD }.mapNotNull { v -> byId[v.accountId]?.let { v.value to it } }
        } else accounts.map { (if (mode == 0) it.email else it.name).trim() to it }
        pairs.filter { it.first.isNotEmpty() }.groupBy({ it.first.lowercase() }, { it })
            .values.map { g -> g[0].first to g.map { it.second } }.sortedByDescending { it.second.size }
    }
    val shown = groups.filter { g -> g.first.contains(q, true) || g.second.any { it.name.contains(q, true) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Hub", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Button({ importing = true }) { Text("Bulk import") }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("By email", "By platform", "By tag").forEachIndexed { i, l -> FilterChip(mode == i, { mode = i; open = null }, { Text(l) }) }
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Search groups") }, singleLine = true)
        Toolbar(vm, shown.flatMap { g -> g.second.map { it.id } }.distinct())
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shown.isEmpty()) item { Text("Nothing to group yet. Use Bulk import to add many accounts at once.") }
            items(shown, key = { it.first.lowercase() }) { (key, list) ->
                Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    Column(Modifier.clickable { open = if (open == key) null else key }.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Monogram(key)
                            Text(key, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text("${list.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (open == key) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip({ copySecret(ctx, key, "Copied") }, { Text("Copy") })
                                AssistChip({ vm.selected.clear(); vm.selected.addAll(list.map { it.id }) }, { Text("Select these") })
                                if (mode == 0) AssistChip({ renaming = list.map { it.id } }, { Text("Change email in all") })
                            }
                            list.forEach { a ->
                                Text(listOf(a.name, if (mode == 0) "" else a.email, types.firstOrNull { it.id == a.typeId }?.name ?: "", a.purpose)
                                    .filter { it.isNotBlank() }.joinToString(", "), Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
    renaming?.let { ids ->
        NameDialog("New email for ${ids.size} accounts", "", { renaming = null }) { vm.replaceEmail(ids, it); null }
    }
    if (importing) {
        var text by remember { mutableStateOf("") }
        var type by remember { mutableLongStateOf(types.firstOrNull()?.id ?: 0L) }
        AlertDialog(onDismissRequest = { importing = false }, title = { Text("Bulk import") },
            text = {
                Column {
                    Text("One account per line:\nname, email, purpose, tag, tag", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        types.forEach { t -> FilterChip(type == t.id, { type = t.id }, { Text(t.name) }) }
                    }
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().height(200.dp))
                }
            },
            confirmButton = {
                TextButton({
                    vm.importLines(type, text) { Toast.makeText(ctx, "Added $it accounts", Toast.LENGTH_LONG).show() }
                    importing = false
                }, enabled = type != 0L && text.isNotBlank()) { Text("Import") }
            },
            dismissButton = { TextButton({ importing = false }) { Text("Cancel") } })
    }
}
