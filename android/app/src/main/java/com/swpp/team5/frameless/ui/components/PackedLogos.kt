package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.ui.theme.Fl

/**
 * Overlapping logos group publishers that use the same wording. Publishers
 * beyond [max] are counted together.
 */
@Composable
internal fun PackedLogos(logos: List<PublisherItem>, size: Dp = 24.dp, max: Int = 6) {
    val ring = 1.5.dp
    val shape = RoundedCornerShape(percent = 22)
    val shown = logos.take(max)
    val step = size * 0.55f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(step * (shown.size - 1) + size + ring * 2).height(size + ring * 2)) {
            shown.forEachIndexed { i, publisher ->
                Box(
                    Modifier.offset(x = step * i)
                        .zIndex((shown.size - i).toFloat())
                        .size(size + ring * 2)
                        .background(Fl.Card, shape)
                        .clip(shape),
                    contentAlignment = Alignment.Center,
                ) {
                    PublisherLogo(publisher, Modifier.size(size))
                }
            }
        }
        if (logos.size > shown.size) {
            Text("+${logos.size - shown.size}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                color = Fl.Muted, modifier = Modifier.padding(start = 4.dp))
        }
    }
}
