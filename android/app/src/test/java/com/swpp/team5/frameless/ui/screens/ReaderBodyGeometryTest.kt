package com.swpp.team5.frameless.ui.screens

import com.swpp.team5.frameless.data.ArticleImage
import org.junit.Assert.*
import org.junit.Test

class ReaderBodyGeometryTest {
    private fun photo(offset: Int?, url: String = "https://fixture.example/a.webp") = ArticleImage(url, 800, 600, offset)

    @Test
    fun textRoundTripsAtEveryCodePointBoundaryWithoutNormalizingWhitespace() {
        for (body in listOf("첫 문단.\n\n둘째 문단.", "a😀가\n\n😀\n끝", " 반복 \n 반복 \n", "|  |\n| 사진 😀 |\n다음 문단.", "")) {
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

    @Test
    fun photoBoundaryWhitespaceIsPresentationOnly() {
        val body = "요약 😀\n\n그대로인 문단.\n\n\n\n\n  \r\n본문의 분석 표현.\n\n마지막 문단."
        val split = body.indexOf("  ")
        val offset = body.codePointCount(0, split)
        val text = readerBodyBlocks(body, listOf(photo(offset)))
            .filterIsInstance<ReaderBodyBlock.Text>()
        assertEquals(body, text.joinToString("") { body.substring(it.start, it.end) })
        assertEquals(listOf("요약 😀\n\n그대로인 문단.", "본문의 분석 표현.\n\n마지막 문단."),
            text.map { body.substring(it.displayStart, it.displayEnd) })
        assertEquals(body.indexOf("본문"), text.last().displayStart)

        val whitespace = "\n\n\n"
        val blank = readerBodyBlocks(whitespace, listOf(photo(whitespace.length)))
            .filterIsInstance<ReaderBodyBlock.Text>().single()
        assertFalse(blank.hasVisibleText)
        assertEquals(whitespace, whitespace.substring(blank.start, blank.end))
        assertEquals(listOf(ReaderBodyBlock.Text(0, body.length)), readerBodyBlocks(body, listOf(photo(null))))
    }

    @Test
    fun captionTableMarkupIsHiddenWithoutChangingSourceCoordinatesOrLiteralPipes() {
        val body = "앞 문단 😀.\n|  | \n| 실제 사진 설명. | \n뒤의 분석 표현.\ninline A | B\n|x|\n| A | B |"
        val split = body.indexOf('\n')
        val blocks = readerBodyBlocks(body, listOf(photo(body.codePointCount(0, split))))
            .filterIsInstance<ReaderBodyBlock.Text>()
        assertEquals(body, blocks.joinToString("") { body.substring(it.start, it.end) })
        val shown = blocks.filter { it.hasVisibleText }.map { body.substring(it.displayStart, it.displayEnd) }
        assertEquals(listOf("앞 문단 😀.", "실제 사진 설명.", "뒤의 분석 표현.\ninline A | B\n|x|\n| A | B |"), shown)
        val paragraph = blocks.first { it.hasVisibleText && body.substring(it.displayStart, it.displayEnd).startsWith("뒤의") }
        assertEquals(body.indexOf("뒤의"), paragraph.displayStart)
        val standalone = "수식 |x|\n|단독 내용|\n문장 A | B"
        assertEquals(standalone, readerBodyBlocks(standalone, emptyList()).filterIsInstance<ReaderBodyBlock.Text>()
            .joinToString("") { standalone.substring(it.displayStart, it.displayEnd) })
    }

    @Test
    fun singleRowCaptionsAndCreditsDoNotNeedAnEmptyTableHeader() {
        val body = "기사 본문.\r\n| (사진=연합뉴스) | \r\n| ⓒ 촬영자 |\n다음 문단. A | B와 |x|는 유지."
        val blocks = readerBodyBlocks(body, emptyList()).filterIsInstance<ReaderBodyBlock.Text>()
        assertEquals(body, blocks.joinToString("") { body.substring(it.start, it.end) })
        assertEquals(listOf("기사 본문.", "(사진=연합뉴스)", "ⓒ 촬영자", "다음 문단. A | B와 |x|는 유지."),
            blocks.filter { it.hasVisibleText }.map { body.substring(it.displayStart, it.displayEnd) })
    }
}
