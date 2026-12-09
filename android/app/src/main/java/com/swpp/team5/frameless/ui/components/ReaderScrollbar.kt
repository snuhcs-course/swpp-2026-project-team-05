package com.swpp.team5.frameless.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.ui.theme.Fl

/**
 * 세로 스크롤 영역 오른쪽의 얇은 스크롤바. 스크롤하는 동안 보이고 멈추면 천천히 사라진다.
 * [androidx.compose.foundation.verticalScroll]보다 앞에 붙여 뷰포트 기준으로 그린다.
 */
internal fun Modifier.readerScrollbar(scroll: ScrollState): Modifier = composed {
    val scrolling = scroll.isScrollInProgress
    val alpha by animateFloatAsState(
        targetValue = if (scrolling) 1f else 0f,
        animationSpec = if (scrolling) tween(120) else tween(500, delayMillis = 600),
        label = "reader-scrollbar"
    )
    val color = Fl.Muted
    drawWithContent {
        drawContent()
        val max = scroll.maxValue
        if (alpha <= 0f || max <= 0 || max == Int.MAX_VALUE) return@drawWithContent
        val viewport = size.height
        val width = 3.dp.toPx()
        val thumb = (viewport * viewport / (viewport + max)).coerceIn(32.dp.toPx(), viewport)
        val top = (viewport - thumb) * scroll.value / max
        drawRoundRect(
            color = color.copy(alpha = 0.6f * alpha),
            topLeft = Offset(size.width - width - 3.dp.toPx(), top),
            size = Size(width, thumb),
            cornerRadius = CornerRadius(width / 2f)
        )
    }
}
