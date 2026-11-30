package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.swpp.team5.frameless.data.StorySummary
import com.swpp.team5.frameless.data.articleImageUrlOrNull
import com.swpp.team5.frameless.ui.theme.Fl

internal sealed interface DiscoveryFeedBlock {
    val key: String
    data class Headline(val story: StorySummary) : DiscoveryFeedBlock {
        override val key = "headline:${story.storyKey}"
    }
    data class Photos(val stories: List<StorySummary>) : DiscoveryFeedBlock {
        override val key = "photos:${stories.first().storyKey}"
    }
}

/** Page boundaries keep an earlier partial batch immutable when another page arrives. */
internal fun discoveryFeedBlocks(
    stories: List<StorySummary>, pageEnds: List<Int> = emptyList()
): List<DiscoveryFeedBlock> = buildList {
    val ends = buildList<Int> {
        for (end in pageEnds) if (end > (lastOrNull() ?: 0) && end <= stories.size) add(end)
        if ((lastOrNull() ?: 0) < stories.size) add(stories.size)
    }
    val seen = mutableSetOf<String>()
    var start = 0
    for (end in ends) {
        for (batch in stories.subList(start, end).filter { seen.add(it.storyKey) }.chunked(8)) {
            val candidates = batch.filter {
                articleImageUrlOrNull(it.representativeArticle.thumbnailUrl) != null
            }
            val photos = candidates.take(candidates.size - candidates.size % 2)
            val photoKeys = photos.mapTo(mutableSetOf()) { it.storyKey }
            val headlines = batch.filter { it.storyKey !in photoKeys }
            photos.chunked(2).forEach { add(DiscoveryFeedBlock.Photos(it)) }
            headlines.forEach { add(DiscoveryFeedBlock.Headline(it)) }
        }
        start = end
    }
}

internal fun LazyListScope.discoveryFeedItems(
    blocks: List<DiscoveryFeedBlock>, prefix: String, onArticle: (String) -> Unit
) {
    itemsIndexed(blocks, key = { _, block -> "$prefix:${block.key}" }, contentType = { _, block ->
        if (block is DiscoveryFeedBlock.Headline) "headline" else "photos"
    }) { index, block ->
        if (block is DiscoveryFeedBlock.Headline && blocks.getOrNull(index - 1) is DiscoveryFeedBlock.Headline) {
            HorizontalDivider(color = Fl.Line.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 18.dp).testTag("discovery-row-divider"))
        }
        when (block) {
            is DiscoveryFeedBlock.Headline -> DiscoveryHeadline(block.story, onArticle)
            is DiscoveryFeedBlock.Photos -> DiscoveryPhotos(block.stories, onArticle)
        }
    }
}

@Composable
private fun DiscoveryHeadline(story: StorySummary, onArticle: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Fl.Card)
        .clickable { onArticle(story.representativeArticle.id) }
        .padding(horizontal = 18.dp, vertical = 14.dp)) {
        Text(story.representativeArticle.title, fontSize = 15.5.sp, lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold, color = Fl.Ink, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        DiscoveryByline(story, Modifier.padding(top = 6.dp))
    }
}

@Composable
internal fun DiscoveryPhotos(stories: List<StorySummary>, onArticle: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Fl.Card).padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        stories.forEach { story ->
            DiscoveryPhotoCard(story, onArticle, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DiscoveryPhotoCard(
    story: StorySummary, onArticle: (String) -> Unit, modifier: Modifier
) {
    val article = story.representativeArticle
    var failed by remember(article.thumbnailUrl) { mutableStateOf(false) }
    Column(modifier.clickable { onArticle(article.id) }.testTag("discovery-photo-${article.id}")) {
        if (!failed) {
            AsyncImage(model = article.thumbnailUrl, contentDescription = null,
                contentScale = ContentScale.Crop, onError = { failed = true },
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
                    .background(Fl.Inset).testTag("discovery-photo-image-${article.id}"))
            Spacer(Modifier.height(9.dp))
        }
        Text(article.title, fontSize = 14.5.sp, lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold, color = Fl.Ink, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        DiscoveryByline(story, Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun DiscoveryByline(story: StorySummary, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(story.representativeArticle.publisher.name, fontSize = 10.5.sp, lineHeight = 14.sp,
            color = Fl.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false))
        if (story.publisherCount > 1) Text(" · ${story.publisherCount}개 언론사", fontSize = 10.sp,
            lineHeight = 14.sp, color = Fl.Muted, maxLines = 1)
    }
}
