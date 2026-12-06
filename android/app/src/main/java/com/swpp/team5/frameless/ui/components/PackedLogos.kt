package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.ui.theme.Fl

/** A logo in a packed cluster; with [onClick] it opens its own article and [label] is read for it. */
internal data class LogoItem(
    val publisher: PublisherItem,
    val label: String? = null,
    val tag: String? = null,
    val onClick: (() -> Unit)? = null
)

/**
 * Logos side by side, each tucked under the one before it, so outlets sharing a wording or a view read as one cluster.
 * Each logo sits on a thin ring of the card colour; past [max] logos the rest are counted as "+N". With [spacing] the
 * logos do not overlap: every logo is shown, [spacing] apart, wrapping onto the next line when needed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PackedLogos(logos: List<LogoItem>, size: Dp = 24.dp, max: Int = 6, spacing: Dp? = null) {
    val ring = 1.5.dp
    val shape = RoundedCornerShape(percent = 22)
    @Composable
    fun logoBox(logo: LogoItem, modifier: Modifier) {
        Box(
            modifier.size(size + ring * 2)
                .background(Fl.Card, shape)
                .clip(shape)
                .then(logo.onClick?.let { open ->
                    Modifier.clickable(onClick = open).semantics {
                        logo.label?.let { contentDescription = it }
                        role = Role.Button
                    }
                } ?: Modifier)
                .then(logo.tag?.let { Modifier.testTag(it) } ?: Modifier),
            contentAlignment = Alignment.Center
        ) {
            PublisherLogo(logo.publisher, Modifier.size(size))
        }
    }
    if (spacing != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing), verticalArrangement = Arrangement.spacedBy(spacing)) {
            logos.forEach { logoBox(it, Modifier) }
        }
        return
    }
    val shown = logos.take(max)
    val step = size * 0.55f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(step * (shown.size - 1) + size + ring * 2).height(size + ring * 2)) {
            shown.forEachIndexed { i, logo ->
                logoBox(logo, Modifier.offset(x = step * i).zIndex((shown.size - i).toFloat()))
            }
        }
        if (logos.size > shown.size) {
            Text("+${logos.size - shown.size}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                color = Fl.Muted, modifier = Modifier.padding(start = 4.dp))
        }
    }
}
