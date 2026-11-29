package com.swpp.team5.frameless.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextLayoutResult
import com.swpp.team5.frameless.data.ArticleImage
import com.swpp.team5.frameless.data.ArticleBodyRange
import com.swpp.team5.frameless.data.ArticleBodyKind
import com.swpp.team5.frameless.data.TextRange
import com.swpp.team5.frameless.data.ReaderTextAnchor
import com.swpp.team5.frameless.data.codePointOffsetToUtf16
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal sealed interface ReaderBodyBlock {
    data class Text(
        val start: Int, val end: Int,
        val displayStart: Int = start, val displayEnd: Int = end,
        val isCaption: Boolean = false,
        val isSummary: Boolean = false
    ) : ReaderBodyBlock {
        val hasVisibleText: Boolean get() = displayStart < displayEnd
    }
    data class Photo(val index: Int, val image: ArticleImage) : ReaderBodyBlock
}

/** Source coordinates remain global UTF-16 ranges; images never enter the source string. */
internal fun readerBodyBlocks(body: String, images: List<ArticleImage>,
                              formatting: List<ArticleBodyRange> = emptyList()): List<ReaderBodyBlock> = buildList {
    val formats = formatting.mapNotNull { range ->
        val from = codePointOffsetToUtf16(body, range.start) ?: return@mapNotNull null
        val to = codePointOffsetToUtf16(body, range.end) ?: return@mapNotNull null
        if (from >= to) null else Triple(from, to, range.kind)
    }
    val markup = captionTableMarkup(body)
    val hiddenMarkup = markup.hidden
    var start = 0
    fun addText(end: Int, beforePhoto: Boolean) {
        if (start == end) return
        fun segment(from: Int, to: Int, trimStart: Boolean, trimEnd: Boolean) {
            if (from >= to) return
            var displayStart = from
            var displayEnd = to
            if (trimStart) while (displayStart < displayEnd && body[displayStart].isWhitespace()) displayStart++
            if (trimEnd) while (displayEnd > displayStart && body[displayEnd - 1].isWhitespace()) displayEnd--
            if (displayStart == displayEnd) {
                add(ReaderBodyBlock.Text(from, to, displayStart, displayEnd))
                return
            }
            val cuts = (listOf(displayStart, displayEnd) + formats.flatMap { listOf(it.first, it.second) }
                .filter { it > displayStart && it < displayEnd }).distinct().sorted()
            for ((partStart, partEnd) in cuts.zipWithNext()) {
                val kind = formats.firstOrNull { partStart >= it.first && partEnd <= it.second }?.third
                var visibleStart = partStart
                var visibleEnd = partEnd
                if (kind != null || formats.any { it.second == partStart }) {
                    while (visibleStart < visibleEnd && body[visibleStart].isWhitespace()) visibleStart++
                }
                if (kind != null || formats.any { it.first == partEnd }) {
                    while (visibleEnd > visibleStart && body[visibleEnd - 1].isWhitespace()) visibleEnd--
                }
                add(ReaderBodyBlock.Text(if (partStart == displayStart) from else partStart,
                    if (partEnd == displayEnd) to else partEnd, visibleStart, visibleEnd,
                    isCaption = kind == ArticleBodyKind.CAPTION || markup.captions.any {
                        visibleStart >= it.start && visibleEnd <= it.end },
                    isSummary = kind == ArticleBodyKind.SUMMARY))
            }
        }
        var cursor = start
        var trimStart = lastOrNull() is ReaderBodyBlock.Photo
        for (range in hiddenMarkup) {
            val from = max(start, range.start)
            val to = min(end, range.end)
            if (from >= to) continue
            segment(cursor, from, trimStart, trimEnd = true)
            add(ReaderBodyBlock.Text(from, to, to, to))
            cursor = to
            trimStart = true
        }
        segment(cursor, end, trimStart, beforePhoto)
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

/** Imported captions use whole-line, space-padded single-cell table syntax. */
private data class CaptionMarkup(val hidden: List<TextRange>, val captions: List<TextRange>)

private fun captionTableMarkup(body: String): CaptionMarkup {
    val hidden = mutableListOf<TextRange>()
    val captions = mutableListOf<TextRange>()
    val rows = Regex("(?m)^[ \\t]*\\|([^|\\r\\n]*)\\|[ \\t]*\\r?$").findAll(body).toList()
    for (row in rows) {
        val cell = row.groups[1]!!
        val value = cell.value.trim()
        val structural = value.isEmpty() || (value.contains('-') && value.all { it == '-' || it == ':' || it.isWhitespace() })
        // Preserve unspaced absolute-value expressions and literal pipe text.
        if (!structural && !(cell.value.first().isWhitespace() && cell.value.last().isWhitespace())) continue
        val after = (row.range.last + 1).let { if (body.getOrNull(it) == '\n') it + 1 else it }
        if (structural) hidden.add(TextRange(row.range.first, after))
        else {
            val from = cell.range.first + cell.value.indexOfFirst { !it.isWhitespace() }
            val to = cell.range.first + cell.value.indexOfLast { !it.isWhitespace() } + 1
            hidden.add(TextRange(row.range.first, from))
            hidden.add(TextRange(to, after))
            captions.add(TextRange(from, to))
        }
    }
    return CaptionMarkup(hidden, captions)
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
            // A selection path ending at a wrapped line boundary can include a
            // zero-width edge on the next line; its union bounds expose unrelated
            // text. Derive the line's box from its own characters instead.
            val boxes = (lineStart until lineEnd)
                .filter { layout.layoutInput.text[it] != '\n' && layout.layoutInput.text[it] != '\r' }
                .map { layout.getBoundingBox(it) }.filter { it.width > 0f && it.height > 0f }
            boxes.reduceOrNull { a, b ->
                Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom))
            }?.let { ReaderMarkerFragment(it.translate(origin), start + layout.getLineStart(line)) }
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

    fun capture(contentHash: String, scroll: Int, readingInset: Float = 0f): ReaderTextAnchor? {
        val readingY = scroll + readingInset
        val block = blocks.minByOrNull {
            val top = it.origin.y
            val bottom = top + it.layout.size.height
            when { readingY < top -> top - readingY; readingY > bottom -> readingY - bottom; else -> 0f }
        } ?: return null
        val local = block.layout.getOffsetForPosition(Offset(0f, readingY - block.origin.y))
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
