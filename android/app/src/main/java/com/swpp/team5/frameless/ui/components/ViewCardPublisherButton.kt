package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.data.ViewCardArticleUi
import com.swpp.team5.frameless.ui.theme.Fl

@Composable
internal fun ViewCardPublisherButtons(
    articles: List<ViewCardArticleUi>,
    onOpenArticle: (String) -> Unit,
) {
    FlowRow(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        articles.forEach { article ->
            key(article.articleId) {
                ViewCardPublisherButton(article, onOpenArticle)
            }
        }
    }
}

@Composable
private fun ViewCardPublisherButton(article: ViewCardArticleUi, onOpenArticle: (String) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val surroundShape = RoundedCornerShape(7.dp)
    IconButton(
        onClick = { onOpenArticle(article.articleId) },
        modifier = Modifier.size(48.dp)
            .testTag("view-card-article-${article.articleId}")
            .semantics { contentDescription = "${article.publisher.name} 기사 열기" },
        interactionSource = interaction,
    ) {
        Box(
            modifier = Modifier.size(width = 36.dp, height = 30.dp)
                .background(if (pressed) Fl.TintSame else Fl.Inset, surroundShape)
                .border(1.dp, Fl.Line, surroundShape)
                .testTag("view-card-outlet-surface"),
        ) {
            PublisherLogo(
                article.publisher,
                Modifier.align(Alignment.CenterStart).padding(start = 3.dp).size(24.dp),
            )
            Icon(
                painter = painterResource(R.drawable.ic_portal_external_link),
                contentDescription = null,
                tint = Fl.Muted,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 1.dp)
                    .size(11.dp).testTag("view-card-outlet-arrow"),
            )
        }
    }
}
