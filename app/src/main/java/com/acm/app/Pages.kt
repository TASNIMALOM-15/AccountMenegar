package com.acm.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.acm.app.perfectui.BlurHeader
import com.acm.app.perfectui.LocalNavInset
import com.acm.app.perfectui.LocalTopInset

/**
 * Every page: content fills the whole screen and scrolls under the blurred header and the floating bar.
 * Never pad the page itself; give [pagePadding] to the scrolling list instead.
 */
@Composable
fun GlassPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BlurHeader(header = { Header(title, onBack) }) { Box { content() } }
}

@Composable
fun pagePadding(side: Dp = 16.dp, extraBottom: Dp = 0.dp) = PaddingValues(
    start = side, end = side,
    top = LocalTopInset.current + 8.dp,
    bottom = LocalNavInset.current + 16.dp + extraBottom
)
