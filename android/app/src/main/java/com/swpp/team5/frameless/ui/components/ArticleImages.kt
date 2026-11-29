package com.swpp.team5.frameless.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import com.swpp.team5.frameless.data.ArticleImage
import com.swpp.team5.frameless.ui.theme.Fl
import okio.Path.Companion.toOkioPath

/** Separate from API networking: no session or Storage management headers. */
internal fun configureArticleImages() {
    SingletonImageLoader.setSafe { context -> articleImageLoader(context) }
}

internal fun articleImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
    .memoryCache { MemoryCache.Builder().maxSizeBytes(24L * 1024 * 1024).build() }
    .diskCache {
        DiskCache.Builder().directory(context.cacheDir.resolve("article_images").toOkioPath())
            .maxSizeBytes(80L * 1024 * 1024).build()
    }
    .build()

@Composable
internal fun ReaderArticleImage(
    image: ArticleImage?,
    modifier: Modifier = Modifier,
    onRemoved: (heightPx: Int) -> Unit = {},
    imageLoader: ImageLoader = SingletonImageLoader.get(LocalContext.current)
) {
    image ?: return
    var failed by remember(image.url) { mutableStateOf(false) }
    var height by remember(image.url) { mutableIntStateOf(0) }
    if (failed) return
    Column(modifier.fillMaxWidth().testTag("reader-image-area").onSizeChanged { height = it.height }
        .padding(bottom = 20.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Very tall files still fit completely, without an unbounded scroll/layout allocation.
            val reservedHeight = (maxWidth.value / image.aspectRatio).coerceAtMost(960f).dp
            val photoModifier = Modifier.fillMaxWidth().height(reservedHeight)
                .clip(RoundedCornerShape(6.dp)).background(Fl.Inset).testTag("reader-image")
            AsyncImage(
                model = image.url, imageLoader = imageLoader,
                contentDescription = image.altText?.takeIf { it.isNotBlank() && it != image.caption }
                    ?: if (image.caption.isNullOrBlank()) "기사 이미지" else null,
                contentScale = ContentScale.Fit,
                onError = { onRemoved(height); failed = true },
                modifier = photoModifier
            )

        }
        image.caption?.takeIf { it.isNotBlank() }?.let { caption ->
            Text(caption, color = Fl.Muted, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(top = 7.dp))
        }
    }
}
