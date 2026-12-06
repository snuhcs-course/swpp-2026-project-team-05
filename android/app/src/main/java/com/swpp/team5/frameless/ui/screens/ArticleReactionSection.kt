package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.data.ReactionKind
import com.swpp.team5.frameless.ui.theme.Fl
import com.swpp.team5.frameless.ui.viewmodel.ArticleReactionState
import java.text.NumberFormat
import java.util.Locale

internal fun reactionCountLabel(count: Long): String {
    if (count < 10_000) return NumberFormat.getIntegerInstance(Locale.KOREAN).format(count)
    val unit = if (count >= 100_000_000) 100_000_000L else 10_000L
    val tenths = count / (unit / 10)
    return "${tenths / 10}${if (tenths % 10 == 0L) "" else ".${tenths % 10}"}${if (unit == 10_000L) "만" else "억"}"
}

private fun ReactionKind.icon() = when (this) {
    ReactionKind.RECOMMEND -> R.drawable.ic_reaction_recommend
    ReactionKind.LIKE -> R.drawable.ic_reaction_like
    ReactionKind.MOVED -> R.drawable.ic_reaction_moved
    ReactionKind.ANGRY -> R.drawable.ic_reaction_angry
    ReactionKind.SAD -> R.drawable.ic_reaction_sad
}

@Composable
internal fun ArticleReactionSection(
    state: ArticleReactionState,
    onSelect: (ReactionKind) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth().testTag("article-reactions")) {
        HorizontalDivider(color = Fl.Line.copy(alpha = 0.65f))
        Text("이 기사를 어떻게 보셨나요?", color = Fl.Ink, fontSize = 16.sp, lineHeight = 23.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        val page = state.page
        val countStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
        val measurer = rememberTextMeasurer()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val widestCount = page?.counts?.values?.maxOfOrNull {
                measurer.measure(reactionCountLabel(it), style = countStyle, maxLines = 1).size.width
            } ?: with(density) { 14.dp.roundToPx() }
            val cellWidth = (maxWidth - 8.dp) / ReactionKind.entries.size
            val stacked = with(density) { 28.dp.toPx() + widestCount > cellWidth.toPx() }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                ReactionKind.entries.forEach { kind ->
                    val selected = page?.selected == kind
                    val actionKind = state.intent?.kind ?: page?.selected
                    val spinning = state.pending && actionKind == kind
                    val shape = RoundedCornerShape(9.dp)
                    val contentColor = if (selected) Fl.InkDiff else Fl.Muted
                    Column(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 60.dp).clip(shape)
                            .background(if (selected) Fl.TintDiff.copy(alpha = 0.48f) else Color.Transparent, shape)
                            .selectable(selected = selected, enabled = page != null && !state.pending,
                                role = Role.RadioButton, onClick = { onSelect(kind) })
                            .testTag("reaction-${kind.name}")
                            .semantics {
                                contentDescription = "${kind.label}, ${page?.counts?.get(kind)?.let { "$it 명" } ?: "불러오는 중"}"
                            }
                            .padding(horizontal = 2.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val artwork: @Composable () -> Unit = {
                            Box(Modifier.size(21.dp).testTag("reaction-artwork-${kind.name}"),
                                contentAlignment = Alignment.Center) {
                                if (spinning) CircularProgressIndicator(Modifier.size(16.dp),
                                    strokeWidth = 1.7.dp, color = contentColor)
                                else Image(painterResource(kind.icon()), contentDescription = null, modifier = Modifier.size(21.dp))
                            }
                        }
                        val count: @Composable () -> Unit = {
                            if (page == null) Box(Modifier.size(14.dp, 8.dp)
                                .background(Fl.Inset, RoundedCornerShape(3.dp)))
                            else Text(reactionCountLabel(page.counts.getValue(kind)), style = countStyle,
                                color = contentColor, textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("reaction-count-${kind.name}"))
                        }
                        if (stacked) {
                            artwork()
                            count()
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                artwork()
                                count()
                            }
                        }
                        Text(kind.label, color = contentColor, fontSize = 11.sp, lineHeight = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center)
                    }
                }
            }
        }
        state.error?.let { error ->
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center) {
                Text(error, color = Fl.Muted, fontSize = 11.sp)
                TextButton(onClick = onRetry, enabled = !state.pending && !state.loading) {
                    Text("다시 시도", color = Fl.Ink, fontSize = 11.sp)
                }
            }
        }
        HorizontalDivider(color = Fl.Line.copy(alpha = 0.65f), modifier = Modifier.padding(top = 12.dp))
    }
}
