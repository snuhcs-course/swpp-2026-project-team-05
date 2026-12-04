package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.data.ViewCardArticleUi
import com.swpp.team5.frameless.ui.theme.Fl

/** Keep the small brand artwork, with visible press feedback around it. */
@Composable
internal fun ViewCardPublisherButton(article: ViewCardArticleUi, onOpenArticle: (String) -> Unit) {
    val interaction = remember(article.articleId) { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    IconButton(
        onClick = { onOpenArticle(article.articleId) },
        modifier = Modifier.size(48.dp).testTag("view-card-article-${article.articleId}")
            .semantics { contentDescription = "${article.publisher.name} 기사 열기" },
        interactionSource = interaction,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (pressed) Fl.InkSame.copy(alpha = 0.10f) else Color.Transparent,
            contentColor = Fl.InkSame
        )
    ) {
        PublisherLogo(article.publisher, Modifier.size(24.dp))
    }
}
