package com.swpp.team5.frameless.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextLayoutResult
import com.swpp.team5.frameless.data.ArticleImage
import com.swpp.team5.frameless.data.TextRange
import com.swpp.team5.frameless.data.ReaderTextAnchor
import com.swpp.team5.frameless.data.codePointOffsetToUtf16
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal sealed interface ReaderBodyBlock {
    data class Text(
        val start: Int, val end: Int,
        val displayStart: Int = start, val displayEnd: Int = end
    ) : ReaderBodyBlock {
        val hasVisibleText: Boolean get() = displayStart < displayEnd
    }
    data class Photo(val index: Int, val image: ArticleImage) : ReaderBodyBlock
}

/** Source coordinates remain global UTF-16 ranges; images never enter the source string. */
internal fun readerBodyBlocks(body: String, images: List<ArticleImage>): List<ReaderBodyBlock> = buildList {
    var start = 0
    fun addText(end: Int, beforePhoto: Boolean) {
        if (start == end) return
        var displayStart = start
        var displayEnd = end
        if (lastOrNull() is ReaderBodyBlock.Photo) {
            while (displayStart < displayEnd && body[displayStart].isWhitespace()) displayStart++
        }
        if (beforePhoto) {
            while (displayEnd > displayStart && body[displayEnd - 1].isWhitespace()) displayEnd--
        }
        add(ReaderBodyBlock.Text(start, end, displayStart, displayEnd))
    }
    for ((index, image) in images.withIndex()) {
        val offset = image.bodyOffset?.let { codePointOffsetToUtf16(body, it) } ?: continue
        if (offset < start) continue // decoder rejects conflicting lists; defensive for constructed fixtures
        addText(offset, beforePhoto = true)
        add(ReaderBodyBlock.Photo(index, image))
        start = offset
    }
    addText(body.length, beforePhoto = false)
}

internal data class ReaderTextGeometry(
    val start: Int, val end: Int, val layout: TextLayoutResult, val origin: Offset
) {
    fun fragments(range: TextRange): List<ReaderMarkerFragment> {
        val from = max(start, range.start) - start
        val to = min(end, range.end) - start
        if (from < 0 || from >= to || to > layout.layoutInput.text.length) return emptyList()
        return (layout.getLineForOffset(from)..layout.getLineForOffset(to - 1)).mapNotNull { line ->
            val lineStart = max(from, layout.getLineStart(line))
            val lineEnd = min(to, layout.getLineEnd(line))
            if (lineStart >= lineEnd) null else ReaderMarkerFragment(
                layout.getPathForRange(lineStart, lineEnd).getBounds().translate(origin),
                start + layout.getLineStart(line)
            )
        }
    }
}

internal data class ReaderMarkerFragment(val bounds: Rect, val lineKey: Int)

/** All text targeting (focus, coach, selection and restore) shares this source-to-layout mapping. */
internal class ReaderBodyGeometry(blocks: Collection<ReaderTextGeometry>) {
    private val blocks = blocks.sortedBy { it.start }
    fun fragments(range: TextRange): List<ReaderMarkerFragment> = blocks.flatMap { it.fragments(range) }

    fun yForOffset(offset: Int): Float? {
        val block = blocks.firstOrNull { offset >= it.start && offset < it.end }
            ?: blocks.maxByOrNull { it.end }?.takeIf { offset == it.end } ?: return null
        val local = (offset - block.start).coerceIn(0, block.layout.layoutInput.text.length - 1)
        return block.origin.y + block.layout.getLineTop(block.layout.getLineForOffset(local))
    }

    fun capture(contentHash: String, scroll: Int): ReaderTextAnchor? {
        val block = blocks.minByOrNull {
            val top = it.origin.y
            val bottom = top + it.layout.size.height
            when { scroll < top -> top - scroll; scroll > bottom -> scroll - bottom; else -> 0f }
        } ?: return null
        val local = block.layout.getOffsetForPosition(Offset(0f, scroll - block.origin.y))
            .coerceIn(0, block.layout.layoutInput.text.length - 1)
        val line = block.layout.getLineForOffset(local)
        return ReaderTextAnchor(contentHash, block.start + block.layout.getLineStart(line),
            block.origin.y + block.layout.getLineTop(line) - scroll)
    }

    fun restore(anchor: ReaderTextAnchor, contentHash: String): Float? =
        if (anchor.contentHash == contentHash) yForOffset(anchor.offset)?.minus(anchor.viewportY) else null

    fun nearestFragment(range: TextRange, contentY: Float): ReaderMarkerFragment? =
        fragments(range).minByOrNull { abs(it.bounds.center.y - contentY) }
}
