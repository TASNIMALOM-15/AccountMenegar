package com.acm.app.perfectui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class NavEntry(val label: String, val icon: @Composable () -> Unit)

/** পাতলা ভাসমান কাচের ক্যাপসুল; পেছনের রং ঝাপসা হয়ে ফুটে ওঠে। */
@Composable
fun GlassBottomBar(selected: Int, onSelect: (Int) -> Unit, items: List<NavEntry>, nodes: Any?, contentOrigin: () -> Offset) {
    val dark = LocalIsDark.current
    val base = MaterialTheme.colorScheme.background
    var pos by remember { mutableStateOf(Offset.Zero) }
    // Android 12-এর নিচে ব্লার নেই, তাই টিন্ট বেশি ঘন
    val alpha = if (nodes != null) 0.55f else 0.94f
    val tint = (if (dark) Color(0xFF3A3A3D) else Color(0xFFF4F4F6)).copy(alpha = alpha)
    val ink = if (dark) Color.White else Color(0xFF151517)
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .height(56.dp)
            .onGloballyPositioned { pos = it.positionInRoot() }
            .clip(CircleShape)
            .blurBehind(nodes, { pos - contentOrigin() }) {
                drawRect(base, size = Size(4000f, 4000f))
            }
            .background(tint)
            // আঙুলের স্পর্শ যেন নিচের তালিকায় না যায়
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(4.dp)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val itemW = maxWidth / items.size
            val offsetX by animateDpAsState(
                targetValue = itemW * selected,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 320f),
                label = "navPill"
            )
            Box(
                Modifier
                    .offset(x = offsetX)
                    .width(itemW)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(ink.copy(alpha = if (dark) 0.14f else 0.09f))
            )
            Row(Modifier.fillMaxSize()) {
                items.forEachIndexed { i, entry ->
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(i) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CompositionLocalProvider(LocalContentColor provides ink) {
                            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { entry.icon() }
                            Text(entry.label, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

