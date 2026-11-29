package com.swpp.team5.frameless.ui.screens

import com.swpp.team5.frameless.data.ArticleImage
import org.junit.Assert.*
import org.junit.Test

class ReaderBodyGeometryTest {
    private fun photo(offset: Int?, url: String = "https://fixture.example/a.webp") = ArticleImage(url, 800, 600, offset)

    @Test
    fun textRoundTripsAtEveryCodePointBoundaryWithoutNormalizingWhitespace() {
        for (body in listOf("첫 문단.\n\n둘째 문단.", "a😀가\n\n😀\n끝", " 반복 \n 반복 \n", "")) {
            for (offset in 0..body.codePointCount(0, body.length)) {
                val blocks = readerBodyBlocks(body, listOf(photo(offset), photo(offset), photo(null)))
                assertEquals(body, blocks.filterIsInstance<ReaderBodyBlock.Text>().joinToString("") { body.substring(it.start, it.end) })
                val photos = blocks.filterIsInstance<ReaderBodyBlock.Photo>()
                assertEquals(listOf(0, 1), photos.map { it.index })
                val prefix = blocks.takeWhile { it !is ReaderBodyBlock.Photo }.filterIsInstance<ReaderBodyBlock.Text>()
                    .joinToString("") { body.substring(it.start, it.end) }
                assertEquals(offset, prefix.codePointCount(0, prefix.length))
            }
        }
    }

    @Test
    fun topMiddleEndAndUnplacedImagesHaveOneDeterministicReadingOrder() {
        val body = "첫 문단.\n\n둘째 문단."
        val blocks = readerBodyBlocks(body, listOf(photo(0), photo(7), photo(7), photo(body.length), photo(null)))
        assertEquals(listOf("P0", "T0:7", "P1", "P2", "T7:${body.length}", "P3"), blocks.map {
            when (it) { is ReaderBodyBlock.Text -> "T${it.start}:${it.end}"; is ReaderBodyBlock.Photo -> "P${it.index}" }
        })
        assertEquals(listOf(ReaderBodyBlock.Text(0, body.length)), readerBodyBlocks(body, listOf(photo(null))))
        assertEquals(listOf(ReaderBodyBlock.Text(0, body.length)), readerBodyBlocks(body, emptyList()))
    }
}
