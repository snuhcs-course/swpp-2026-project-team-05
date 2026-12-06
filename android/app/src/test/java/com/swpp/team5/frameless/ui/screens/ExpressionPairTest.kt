package com.swpp.team5.frameless.ui.screens

import com.swpp.team5.frameless.data.ComparisonArticleUi
import com.swpp.team5.frameless.data.ComparisonEvidenceUi
import com.swpp.team5.frameless.data.FindingUi
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.data.TextRange
import com.swpp.team5.frameless.data.WordingGroupUi
import com.swpp.team5.frameless.data.WordingGroupsUi
import com.swpp.team5.frameless.data.shownOnly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpressionPairTest {
    private fun evidence(scope: String, sentence: String, marker: String): ComparisonEvidenceUi {
        val start = sentence.indexOf(marker).coerceAtLeast(0)
        return ComparisonEvidenceUi(
            scope, TextRange(0, sentence.length), sentence,
            TextRange(start, start + marker.length), marker, "REPORTER", null, "요약은 표시하지 않음"
        )
    }

    private fun page(vararg rows: ComparisonEvidenceUi) = ComparisonArticleUi(
        "cmp-1", PublisherItem("mbc", "MBC", null), "비교 기사 제목", "2026-11-19T09:00:00+09:00",
        "https://example.com/cmp-1", "본문", rows.toList()
    )

    private fun finding(sentence: String, marker: String) = FindingUi(
        "f1", listOf("D"), "BODY", TextRange(0, sentence.length), sentence,
        TextRange(0, marker.length), marker, "", "", emptyList()
    )

    @Test
    fun pairsTheFindingPhraseWithTheFirstBodyEvidenceVerbatim() {
        val pair = expressionPairFor(
            finding("회사는 사업을 빠르게 확장했다.", "빠르게 확장했다"),
            "연합뉴스",
            page(
                evidence("TITLE", "사업 영역 확대", "확대"),
                evidence("BODY", "회사는 사업 영역을 넓히고 있다.", "넓히고 있다"),
                evidence("BODY", "다른 문장이다.", "다른")
            )
        )!!
        assertEquals("연합뉴스", pair.current.publisher)
        assertEquals("빠르게 확장했다", pair.current.phrase)
        assertEquals("회사는 사업을 빠르게 확장했다.", pair.current.context)
        assertEquals("MBC", pair.compared.publisher)
        assertEquals("넓히고 있다", pair.compared.phrase)
        assertEquals("회사는 사업 영역을 넓히고 있다.", pair.compared.context)
        val range = pair.compared.phraseInContext!!
        assertEquals("넓히고 있다", pair.compared.context.substring(range.first, range.last + 1))
    }

    @Test
    fun excerptKeepsOneSentenceOnEachSideAndPointsAtTheComparedWords() {
        val body = "첫 문장이다. 앞 문장이다. 수입이 크게 늘었다. 뒤 문장이다. 마지막 문장이다."
        val s = body.indexOf("수입이")
        val sentence = TextRange(s, s + "수입이 크게 늘었다.".length)
        val m = body.indexOf("크게 늘었다")
        val excerpt = passageExcerpt(body, sentence, TextRange(m, m + "크게 늘었다".length))!!
        assertEquals("앞 문장이다. 수입이 크게 늘었다. 뒤 문장이다.", excerpt.text)
        assertEquals("수입이 크게 늘었다.", excerpt.text.substring(excerpt.sentence.first, excerpt.sentence.last + 1))
        assertEquals("크게 늘었다", excerpt.text.substring(excerpt.marker.first, excerpt.marker.last + 1))
    }

    @Test
    fun excerptCollapsesBlankLinesBetweenParagraphs() {
        val body = "앞 문장이다.\n\n\n수입이 크게 늘었다.\n\n\n\n\n뒤 문단이다."
        val s = body.indexOf("수입이")
        val m = body.indexOf("크게 늘었다")
        val excerpt = passageExcerpt(body, TextRange(s, s + "수입이 크게 늘었다.".length), TextRange(m, m + 6))!!
        assertEquals("앞 문장이다.\n수입이 크게 늘었다.\n뒤 문단이다.", excerpt.text)
        assertEquals("크게 늘었다", excerpt.text.substring(excerpt.marker.first, excerpt.marker.last + 1))
    }

    @Test
    fun excerptCutsALongNeighbourAndRejectsRangesOutsideTheBody() {
        val body = "가".repeat(300) + ". 핵심 문장이다."
        val s = body.indexOf("핵심")
        val excerpt = passageExcerpt(body, TextRange(s, body.length), TextRange(s, s + 2), maxSide = 20)!!
        assertTrue(excerpt.text.startsWith("…"))
        assertEquals("핵심", excerpt.text.substring(excerpt.marker.first, excerpt.marker.last + 1))
        assertNull(passageExcerpt(body, TextRange(0, body.length + 1), TextRange(0, 1)))
    }

    @Test
    fun toneOrderPutsThisArticlesToneFirstThenFactThenTheOtherTone() {
        fun toned(id: String, tone: String) = page(evidence("BODY", "문장 $id", "문장")).copy(articleId = id, tone = tone)
        val pages = listOf(toned("pos", "POS"), toned("none", ""), toned("fact", "FACT"), toned("neg", "NEG"))
        val negative = finding("문장", "문장").copy(tone = "NEG", comparisons = pages)
        assertEquals(listOf("neg", "fact", "pos", "none"), pagesInGlanceOrder(negative).map { it.articleId })
        val factual = negative.copy(tone = "FACT")
        assertEquals(listOf("fact", "neg", "pos", "none"), pagesInGlanceOrder(factual).map { it.articleId })
        assertEquals("우려·비판으로 전한 곳", glanceHeading(negative, pages[3]))
        assertNull(glanceHeading(negative, pages[1]))
        val untoned = negative.copy(comparisons = pages.map { it.copy(tone = "") })
        assertTrue(!groupsByTone(untoned))
    }

    @Test
    fun storedGroupsOrderThePagesAndPackSameWordingOutletsIntoOneRow() {
        fun worded(id: String, marker: String) = page(evidence("BODY", "문장 $marker", marker)).copy(articleId = id)
        val pages = listOf(worded("x", "기타"), worded("c", "상습범"), worded("b", "신고자"), worded("d", "상습범"),
            worded("e", "간 큰 신고자"))
        val groups = WordingGroupsUi("신고자", listOf("me", "b"), listOf(
            WordingGroupUi("신고자들은 범죄자다", "AGAINST", listOf(listOf("c", "d"), listOf("gone"))),
            WordingGroupUi("뻔뻔한 신고자들이다", "AGAINST", listOf(listOf("e")))
        ))
        val stored = finding("신고자 5명", "신고자").copy(comparisons = pages, groups = groups, currentArticleId = "me")
        val ordered = stored.copy(comparisons = pagesInGlanceOrder(stored))
        assertEquals(listOf("b", "c", "d", "e", "x"), ordered.comparisons.map { it.articleId })

        val sections = glanceSections(ordered)!!
        assertEquals(listOf(GlanceKind.BASE, GlanceKind.GROUP, GlanceKind.GROUP, GlanceKind.OTHER), sections.map { it.kind })
        assertEquals(GlanceVersion(listOf(0), includesCurrent = true, phrase = "신고자"), sections[0].versions.single())
        assertEquals(listOf(GlanceVersion(listOf(1, 2), false, "상습범")), sections[1].versions)
        assertEquals("비판·우려", stanceLabel(sections[1].stance))
        assertEquals("신고자들은 범죄자다", sections[1].headline)
        assertEquals(listOf(4), sections[3].versions.single().pages)
        assertEquals("뻔뻔한 신고자들이다", sectionOfPage(sections, 3)?.headline)
        assertNull(glanceSections(stored.copy(groups = null)))
    }

    @Test
    fun groupsKeepOnlyShownArticlesAndVanishWhenNoGroupIsLeft() {
        val groups = WordingGroupsUi("대상", listOf("a", "hidden"), listOf(
            WordingGroupUi("하나", "NONE", listOf(listOf("b", "hidden"))),
            WordingGroupUi("둘", "FAVOR", listOf(listOf("hidden")))
        ))
        assertEquals(WordingGroupsUi("대상", listOf("a"), listOf(WordingGroupUi("하나", "NONE", listOf(listOf("b"))))),
            groups.shownOnly(setOf("a", "b")))
        assertNull(groups.shownOnly(setOf("a")))
    }

    @Test
    fun pagesByCategoryKeepsSameCategoryPagesTogetherAndUncategorisedLast() {
        fun categorised(id: String, summary: String) = page(evidence("BODY", "문장 $id", "문장")).let { base ->
            base.copy(articleId = id, evidence = base.evidence.map { it.copy(summary = summary) })
        }
        val a = categoryLabel("A")
        val d = categoryLabel("D")
        val pages = listOf(
            categorised("1", "$d: 정도를 키웠다"),
            categorised("2", "설명 없음"),
            categorised("3", "$a: 태도가 다르다"),
            categorised("4", "$d: 더 강하게 말했다")
        )
        val ordered = pagesByCategory(pages)
        assertEquals(listOf("1", "4", "3", "2"), ordered.map { it.articleId })
        assertEquals(listOf(d, d, a, null), ordered.map(::pageCategory))
    }

    @Test
    fun fallsBackToTitleEvidenceWhenThereIsNoBodyEvidence() {
        val pair = expressionPairFor(finding("확장", "확장"), "연합뉴스",
            page(evidence("TITLE", "사업 영역 확대", "확대")))!!
        assertEquals("확대", pair.compared.phrase)
    }

    @Test
    fun returnsNullInsteadOfInventingAMissingSide() {
        assertNull(expressionPairFor(finding("문장", " "), "연합뉴스",
            page(evidence("BODY", "문장이다", "문장"))))
        assertNull(expressionPairFor(finding("문장", "문장"), "연합뉴스", page()))
        assertNull(expressionPairFor(finding("문장", "문장"), "연합뉴스",
            page(evidence("BODY", "문장이다", ""))))
    }

    @Test
    fun contextThatOnlyRepeatsThePhraseIsDropped() {
        val pair = expressionPairFor(finding("빠르게 확장했다", "빠르게 확장했다"), "연합뉴스",
            page(evidence("BODY", "넓히고 있다", "넓히고 있다")))!!
        assertEquals("", pair.current.context)
        assertNull(pair.current.phraseInContext)
        assertEquals("", pair.compared.context)
    }

    @Test
    fun contextWindowKeepsThePhraseVisibleWithoutAlteringText() {
        val near = contextWindow("앞 문장에서 빠르게 확장했다.", "빠르게")
        assertEquals("앞 문장에서 빠르게 확장했다.", near.first)
        assertEquals(7 until 10, near.second)

        val sentence = "아주 긴 머리말이 이어지는 문장으로 여러 사정을 먼저 설명한 뒤에야 비로소 표현이 등장한다."
        val far = contextWindow(sentence, "표현이 등장한다", lead = 10)
        assertTrue(far.first.startsWith("…"))
        assertTrue(sentence.endsWith(far.first.removePrefix("…")))
        val r = far.second!!
        assertEquals("표현이 등장한다", far.first.substring(r.first, r.last + 1))

        val missing = contextWindow("문장", "없는 표현")
        assertEquals("문장", missing.first)
        assertNull(missing.second)
    }

    @Test
    fun pairRationaleSplitsLabelAndReasonOnlyForRubricSummaries() {
        val parsed = pairRationale("정도를 강조하는 표현: 데일리안은 '증가한', 조선일보는 '폭증한'으로 전합니다.")
        assertEquals("정도를 강조하는 표현", parsed?.first)
        assertEquals("데일리안은 '증가한', 조선일보는 '폭증한'으로 전합니다.", parsed?.second)
        assertNull(pairRationale("요약은 표시하지 않음"))
        assertNull(pairRationale("정도를 강조하는 표현:   "))
    }

    @Test
    fun currentArticlePageShowsItsOwnPassageAroundTheHighlight() {
        val body = "앞 문단이다.\n양측은 조율을 이어가는 중이다.\n뒤 문단이다."
        val sentenceStart = body.indexOf("양측은")
        val sentence = "양측은 조율을 이어가는 중이다."
        val markerStart = body.indexOf("조율을")
        val finding = FindingUi(
            "f1", listOf("D"), "BODY", TextRange(sentenceStart, sentenceStart + sentence.length), sentence,
            TextRange(markerStart, markerStart + "조율을 이어가는 중이다".length), "조율을 이어가는 중이다", "", "",
            listOf(page(evidence("BODY", "본문", "본문")))
        )
        val article = com.swpp.team5.frameless.data.ArticleDetail(
            "a1", PublisherItem("yna", "연합뉴스", null), "현재 기사 제목", body,
            com.swpp.team5.frameless.data.NewsCategory.POLITICS, "2026-11-19T09:00:00+09:00",
            "https://example.com/a1", com.swpp.team5.frameless.data.StoredAnalysisState.READY
        )
        val page = currentArticlePage(article, finding)
        assertEquals("a1", page.articleId)
        val evidence = pairEvidence(page)!!
        assertEquals("조율을 이어가는 중이다", evidence.markerText)
        val excerpt = passageExcerpt(page.body, evidence.sentenceRange, evidence.markerRange)!!
        assertEquals(body, excerpt.text)
        assertEquals("조율을 이어가는 중이다", excerpt.text.substring(excerpt.marker.first, excerpt.marker.last + 1))
    }
}
