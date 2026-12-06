package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.swpp.team5.frameless.data.ArticleSummary
import com.swpp.team5.frameless.data.PublisherArticlePreview
import com.swpp.team5.frameless.data.articleImageUrlOrNull
import com.swpp.team5.frameless.ui.theme.Fl

internal data class ArticleTeaser(val id: String, val title: String, val thumbnailUrl: String?)
internal fun ArticleSummary.teaser() = ArticleTeaser(id, title, thumbnailUrl)
internal fun PublisherArticlePreview.teaser() = ArticleTeaser(id, title, thumbnailUrl)
internal data class PublisherPreviewLayout(val headlines: List<ArticleTeaser>, val photos: List<ArticleTeaser>)

internal fun publisherPreviewLayout(articles: List<ArticleTeaser>): PublisherPreviewLayout {
    val recent = articles.distinctBy { it.id }.take(5)
    val candidates = recent.filter { articleImageUrlOrNull(it.thumbnailUrl) != null }.take(2)
    val candidateIds = candidates.mapTo(mutableSetOf()) { it.id }
    val headlineIds = recent.filter { it.id !in candidateIds }.take(3).mapTo(mutableSetOf()) { it.id }
    val photos = candidates.takeIf { it.size == 2 }.orEmpty()
    if (candidates.size == 1) headlineIds += candidates.single().id
    return PublisherPreviewLayout(recent.filter { it.id in headlineIds }, photos)
}

@Composable
internal fun ArticleRowContent(thumbnailUrl: String?, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), content = content)
        ArticleThumbnail(thumbnailUrl)
    }
}

@Composable
internal fun ArticleThumbnail(url: String?) {
    val valid = articleImageUrlOrNull(url) ?: return
    var failed by remember(valid) { mutableStateOf(false) }
    if (failed) return
    AsyncImage(model = valid, contentDescription = null, contentScale = ContentScale.Crop,
        onError = { failed = true },
        modifier = Modifier.padding(start = 12.dp).size(width = 80.dp, height = 60.dp)
            .clip(RoundedCornerShape(6.dp)).background(Fl.Inset).testTag("article-thumbnail"))
}

@Composable
internal fun PublisherArticleGroup(
    articles: List<ArticleTeaser>,
    publisherByline: String? = null,
    onArticle: (String) -> Unit
) {
    val layout = remember(articles) { publisherPreviewLayout(articles) }
    Column(Modifier.fillMaxWidth()) {
        layout.headlines.forEachIndexed { index, article ->
            if (publisherByline == null) {
                Text(article.title, fontSize = 15.sp, lineHeight = 22.sp, color = Fl.Ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clickable { onArticle(article.id) }.padding(vertical = 12.dp))
            } else {
                Column(Modifier.fillMaxWidth().clickable { onArticle(article.id) }.padding(vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(article.title, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold,
                        color = Fl.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(publisherByline, fontSize = 11.sp, lineHeight = 16.sp, color = Fl.Muted)
                }
            }
            if (index < layout.headlines.lastIndex) HorizontalDivider(color = Fl.Line.copy(alpha = 0.65f))
        }
        if (layout.photos.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                layout.photos.forEach { article ->
                    PublisherPhotoCard(article, onArticle, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PublisherPhotoCard(article: ArticleTeaser, onArticle: (String) -> Unit, modifier: Modifier) {
    var failed by remember(article.thumbnailUrl) { mutableStateOf(false) }
    Column(modifier.clickable { onArticle(article.id) }.testTag("publisher-photo-${article.id}")) {
        if (!failed) AsyncImage(model = article.thumbnailUrl, contentDescription = null,
            contentScale = ContentScale.Crop, onError = { failed = true },
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(7.dp))
                .background(Fl.Inset).testTag("publisher-photo-image-${article.id}"))
        Text(article.title, fontSize = 13.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
            color = Fl.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (failed) 0.dp else 8.dp))
    }
}
