@file:OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
package com.acm.app

import com.acm.app.perfectui.GlassBottomBar
import com.acm.app.perfectui.NavEntry
import com.acm.app.perfectui.LucideIcon
import com.acm.app.perfectui.LocalNavInset
import com.acm.app.perfectui.newBlurNodes
import com.acm.app.perfectui.blurSource
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppRoot(vm: AppVM) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var morePage by rememberSaveable { mutableIntStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(vm.prefs.startAdd) }
    var lastBack by remember { mutableLongStateOf(0L) }
    LaunchedEffect(vm.requestAdd) { if (vm.requestAdd) { vm.openId = 0L; vm.screen = ""; adding = true; vm.requestAdd = false } }
    val ctx = LocalContext.current
    BackHandler {
        when {
            vm.openId != 0L -> vm.openId = 0L
            vm.screen != "" -> vm.screen = ""
            adding -> adding = false
            tab != 0 -> tab = 0
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000) (ctx as? Activity)?.finish()
                else { lastBack = now; Toast.makeText(ctx, "Press back again to exit", Toast.LENGTH_SHORT).show() }
            }
        }
    }
    var filters by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(vm.toastText) {
        vm.toastText?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.toastText = null }
    }
    val snack = remember { SnackbarHostState() }
    val notice = vm.notice
    LaunchedEffect(notice) {
        if (notice != null) {
            val result = snack.showSnackbar(notice.text, actionLabel = "Undo", withDismissAction = true,
                duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) vm.undo()
            vm.notice = null
        }
    }
    val ready = BrandStore.ready
    LaunchedEffect(ready) { if (!ready) BrandStore.load(ctx.applicationContext) }
    val items = remember {
        listOf(AIcon.Home to "Home", AIcon.Layers to "Accounts", AIcon.Users to "Links", AIcon.List to "Tools", AIcon.Settings to "Settings")
            .map { (ic, label) -> NavEntry(label) { LucideIcon(ic) } }
    }
    val nodes = remember { newBlurNodes() }
    var contentPos by remember { mutableStateOf(Offset.Zero) }
    val menus = remember { MenuHost() }
    // নিচে স্ক্রল করলে বার নেমে লুকায়, উপরে স্ক্রল করলে ফিরে আসে
    var barVisible by remember { mutableStateOf(true) }
    val barProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (barVisible) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(260),
        label = "navHide"
    )
    val scrollConn = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
            ): Offset {
                if (available.y < -6f) barVisible = false
                else if (available.y > 6f) barVisible = true
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(tab, morePage, adding, vm.openId, vm.screen, filters) { barVisible = true }
    // keeps each screen's scroll position and state while an account is open on top of it
    val holder = rememberSaveableStateHolder()
    val showBar = !adding && vm.openId == 0L && vm.screen == ""
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        .onGloballyPositioned { menus.origin = it.positionInRoot() }) {
    Scaffold(containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snack, if (showBar) Modifier else Modifier.navigationBarsPadding()) }, bottomBar = {
        if (showBar) Box(Modifier.graphicsLayer { translationY = size.height * (1f - barProgress); alpha = barProgress }) {
            GlassBottomBar(selected = tab, onSelect = { tab = it; filters = false }, items = items, nodes = nodes, contentOrigin = { contentPos })
        }
    }) { pad ->
        val systemBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        CompositionLocalProvider(LocalNavInset provides (if (showBar) pad.calculateBottomPadding() else systemBar), LocalMenuHost provides menus) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { contentPos = it.positionInRoot() }.nestedScroll(scrollConn)
            .blurSource(nodes).background(MaterialTheme.colorScheme.background)) {
            if (vm.openId != 0L) key(vm.openId) { Detail(vm, vm.openId) { vm.openId = 0L } }
            else if (adding && vm.screen != "fields") GlassPage("Quick Add", { adding = false }) { QuickAdd(vm) }
            else if (vm.screen != "") when (vm.screen) {
                "audit" -> AuditScreen(vm) { tab = 1; filters = false }
                "work" -> WorkScreen(vm)
                "all" -> holder.SaveableStateProvider("all:${vm.allKind}") { AllPage(vm) { tab = 1; filters = false } }
                "contacts" -> ContactsScreen(vm) { tab = 1; filters = false }
                "organize" -> OrganizeScreen(vm) { tab = 1; filters = false }
                "fields" -> CardsManager(vm) { vm.screen = "" }
                "trash" -> TrashPage(vm) { vm.screen = "" }
                "activity" -> ActivityPage(vm) { vm.screen = "" }
                "backup" -> BackupPage(vm) { vm.screen = "" }
                else -> vm.screen = ""
            }
            else if (filters) FilterScreen(vm) { filters = false }
            else holder.SaveableStateProvider(tab) { when (tab) {
                0 -> Home(vm, { tab = 1 }, { filters = true }) { adding = true }
                1 -> Vault(vm, { filters = true }, { adding = true })
                2 -> CrossScreen(vm) { tab = 1 }
                3 -> ToolsScreen(vm) { filters = true }
                else -> MoreScreen(vm, morePage) { morePage = it }
            } }
        }
        }
    }
    GlassMenuLayer(menus, nodes) { contentPos }
    }
}

@Composable
fun CardInput(c: InputCard, vm: AppVM) {
    CardField(c, vm.fields[c.id] ?: c.defaultValue) { vm.fields[c.id] = it }
}
