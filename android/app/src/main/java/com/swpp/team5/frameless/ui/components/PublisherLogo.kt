package com.swpp.team5.frameless.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.ui.theme.Fl
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Brand artwork is not tinted or cropped; the name next to it supplies its accessible label. */
@Composable
internal fun PublisherLogo(publisher: PublisherItem, modifier: Modifier = Modifier.size(38.dp)) {
    val context = LocalContext.current.applicationContext
    key(publisher.code, publisher.logoUrl) {
        val cached = remember { PublisherLogoImages.cached(publisher.code, publisher.logoUrl) }
        val state by produceState(LogoLoad(cached, complete = cached != null)) {
            if (cached != null) return@produceState
            val bundled = withContext(Dispatchers.IO) { PublisherLogoImages.bundled(context, publisher.code) }
            val image = bundled ?: publisher.logoUrl?.let { url ->
                withContext(Dispatchers.IO) { PublisherLogoImages.remote(url) }
            }
            value = LogoLoad(image, complete = true)
        }
        PublisherLogoArtwork(state.bitmap, modifier.testTag("publisher-logo-${publisher.code}"),
            showFallback = state.complete)
    }
}

private data class LogoLoad(val bitmap: Bitmap?, val complete: Boolean)

@Composable
internal fun PublisherLogoArtwork(bitmap: Bitmap?, modifier: Modifier = Modifier, showFallback: Boolean = true) {
    Box(
        modifier.clip(RoundedCornerShape(percent = 16)),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else if (showFallback) {
            Box(Modifier.fillMaxSize().background(Fl.Inset), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_portal_news), contentDescription = null,
                    tint = Fl.Muted, modifier = Modifier.fillMaxSize(0.62f))
            }
        }
    }
}

private object PublisherLogoImages {
    private val cache = object : LruCache<String, Bitmap>(2 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    /** Memory-only lookup is safe before the first UI frame; decoding stays on IO. */
    fun cached(code: String, url: String?): Bitmap? = cache.get("asset:$code") ?: url?.let(cache::get)

    fun bundled(context: Context, code: String): Bitmap? {
        if (!code.matches(Regex("[a-z0-9_-]+"))) return null
        val key = "asset:$code"
        cache.get(key)?.let { return it }
        return runCatching {
            val path = "publishers/$code.png"
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options()
            while (maxOf(bounds.outWidth, bounds.outHeight) / (options.inSampleSize.coerceAtLeast(1) * 2) >= 192) {
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull()?.also { cache.put(key, it) }
    }

    fun remote(url: String): Bitmap? {
        cache.get(url)?.let { return it }
        return runCatching {
            val location = URL(url)
            if (location.protocol != "https") return null
            val connection = location.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 4_000
                connection.readTimeout = 4_000
                connection.instanceFollowRedirects = false
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
                val bytes = connection.inputStream.use { it.readBytesLimited(1_048_576) } ?: return null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth !in 1..2048 || bounds.outHeight !in 1..2048) return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()?.also { cache.put(url, it) }
    }

    private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray? {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            if (output.size() + count > limit) return null
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
