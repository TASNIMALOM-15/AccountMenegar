package com.acm.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.acm.app.perfectui.glassPane

/*
 * The UI kit's 3-dot menu (real backdrop blur). It must be drawn in the same window, beside the
 * blur source, so screens only describe the menu here and AppRoot draws it.
 */
class MenuEntry(val anchor: () -> Rect, val dismiss: () -> Unit, val content: @Composable () -> Unit)

class MenuHost {
    var entry by mutableStateOf<MenuEntry?>(null)
    var origin by mutableStateOf(Offset.Zero)
}

val LocalMenuHost = compositionLocalOf<MenuHost?> { null }

/** Place inside the same Box as the button that opens it. Not for use inside dialogs or sheets. */
@Composable
fun GlassDropdown(expanded: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    var anchor by remember { mutableStateOf(Rect.Zero) }
    Box(Modifier.size(0.dp).onGloballyPositioned { c -> c.parentLayoutCoordinates?.let { anchor = it.boundsInRoot() } })
    val host = LocalMenuHost.current ?: return
    val body by rememberUpdatedState(content)
    val close by rememberUpdatedState(onDismiss)
    if (expanded) DisposableEffect(host) {
        val e = MenuEntry({ anchor }, { close() }, { body() })
        host.entry = e
        onDispose { if (host.entry === e) host.entry = null }
    }
}

@Composable
fun GlassMenuLayer(host: MenuHost, nodes: Any?, sourceOrigin: () -> Offset) {
    val e = host.entry ?: return
    BackHandler { e.dismiss() }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { e.dismiss() })
    val safe = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    var top by remember { mutableStateOf(Offset.Zero) }
    Layout(modifier = safe.onGloballyPositioned { top = it.boundsInRoot().topLeft }, content = {
        Column(
            Modifier.width(240.dp).glassPane(nodes, RoundedCornerShape(26.dp), sourceOrigin)
                .verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { e.content() }
        }
    }) { measurables, c ->
        val edge = 10.dp.roundToPx()
        val gap = 8.dp.roundToPx()
        val p = measurables.first().measure(c.copy(minWidth = 0, minHeight = 0, maxHeight = (c.maxHeight - edge * 2).coerceAtLeast(0)))
        layout(c.maxWidth, c.maxHeight) {
            val a = e.anchor().translate(-top.x, -top.y)
            val x = (a.right.toInt() - p.width).coerceIn(edge, (c.maxWidth - p.width - edge).coerceAtLeast(edge))
            val maxY = (c.maxHeight - p.height - edge).coerceAtLeast(edge)
            val y = (a.bottom.toInt() + gap).coerceIn(edge, maxY)
            p.place(x, y)
        }
    }
}

@Composable
fun GlassItem(text: String, checked: Boolean = false, color: Color = Color.Unspecified, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, Modifier.weight(1f), fontSize = 16.sp,
            color = if (checked) accent else if (color != Color.Unspecified) color else LocalContentColor.current)
        if (checked) Icon(Lucide.Check, null, Modifier.size(20.dp), tint = accent)
    }
}

@Composable
fun GlassDivider() = HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 4.dp))

/** Large left title used by the tab screens. */
@Composable
fun ScreenTitle(text: String) {
    Box(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
        Text(text, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
    }
}
