package com.swpp.team5.frameless.ui.screens

import com.swpp.team5.frameless.data.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderEditorialModelTest {
    @Test fun publisherCountUsesDistinctPublishers() {
        val one = ViewCardArticleUi("one", PublisherItem("mbc", "MBC", null))
        val anotherArticle = one.copy(articleId = "two")
        val other = ViewCardArticleUi("three", PublisherItem("newsis", "뉴시스", null))
        val card = ViewCardUi("원문 요약", emptyList(), listOf(
            ViewCardSideUi("same", "같은 쪽", listOf(ViewCardItemUi("동일 초점", listOf(one, anotherArticle)))),
            ViewCardSideUi("neutral", "사실 전달", listOf(ViewCardItemUi("수치", listOf(other))))
        ))
        assertEquals(2, viewCardPublisherCount(card))
        assertEquals(listOf(one, other), viewCardPublishers(card))
    }

    @Test fun legacyCountOnlyCardUsesStoredCounts() {
        val card = ViewCardUi("원문 요약", listOf(ViewCardGroupUi("같은 초점", 3), ViewCardGroupUi("다른 초점", 2)))
        assertEquals(5, viewCardPublisherCount(card))
        assertEquals(emptyList<ViewCardArticleUi>(), viewCardPublishers(card))
        assertEquals(0, viewCardPublisherCount(card.copy(others = emptyList())))
    }

    @Test fun emptySummaryDoesNotBorrowAnotherExplanation() {
        val a = ComparisonArticleUi("a", PublisherItem("mbc", "MBC", null), "제목", "", "", "원문",
            listOf(ComparisonEvidenceUi("BODY", TextRange(0, 2), "원문", TextRange(0, 2), "원문", "REPORTER", null, "")))
        assertEquals("", editorialPairDescription(a))
        val b = a.copy(evidence = a.evidence.map { it.copy(summary = "이 보도만의 설명") })
        assertEquals("이 보도만의 설명", editorialPairDescription(b))
        assertEquals("", editorialPairDescription(a))
    }

    @Test fun currentOnlyRowsAreRemovedButSharedOutletsArePreserved() {
        fun page(id: String) = ComparisonArticleUi(id, PublisherItem(id, id, null), "제목", "", "", "같은 표현",
            listOf(ComparisonEvidenceUi("BODY", TextRange(0, 5), "같은 표현", TextRange(0, 5), "같은 표현", "REPORTER", null, "")))
        val finding = FindingUi("f", emptyList(), "BODY", TextRange(0, 5), "같은 표현", TextRange(0, 5),
            "같은 표현", "", "", listOf(page("one"), page("two"), page("extra")),
            currentArticleId = "source", groups = WordingGroupsUi("대상", listOf("source"),
                listOf(WordingGroupUi("메시지", "NONE", listOf(listOf("one", "two"))))))
        val sections = editorialComparisonSections(finding)
        assertEquals(listOf(GlanceKind.GROUP, GlanceKind.OTHER), sections.map { it.kind })
        assertEquals(listOf(0, 1, 2), sections.flatMap { it.versions }.flatMap { it.pages })
        val shared = finding.copy(groups = finding.groups!!.copy(base = listOf("source", "one"),
            groups = listOf(WordingGroupUi("메시지", "NONE", listOf(listOf("two"))))))
        val sharedBase = editorialComparisonSections(shared).first()
        assertEquals(GlanceKind.BASE, sharedBase.kind)
        assertEquals(listOf(0), sharedBase.versions.single().pages)
        assertEquals(false, sharedBase.versions.single().includesCurrent)
        assertEquals(true, glanceSections(shared)!!.first().versions.single().includesCurrent)
    }
}
