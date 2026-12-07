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
    @Test fun allEqualStancesCoalesceWithoutMergingMessagesOrVersions() {
        fun section(stance: String, page: Int) = GlanceSection(GlanceKind.GROUP,
            listOf(GlanceVersion(listOf(page), false, "표현$page")), stance, "메시지$page")
        val sections = listOf(section("FAVOR", 0), section("NONE", 1), section("AGAINST", 2),
            section("FAVOR", 3), section("AGAINST", 4), section("NONE", 5))
        val buckets = editorialComparisonBuckets(sections)
        assertEquals(listOf(listOf(0, 3), listOf(1, 5), listOf(2, 4)),
            buckets.map { bucket -> bucket.flatMap { it.versions }.flatMap { it.pages } })
        assertEquals(listOf("메시지0", "메시지3"), buckets[0].map { it.headline })
        assertEquals(6, buckets.flatten().size)
        assertEquals(sections.toSet(), buckets.flatten().toSet())
    }

    @Test fun fallbackBucketsMatchExactHeadingsWithoutGuessingStance() {
        fun section(title: String, i: Int) = GlanceSection(GlanceKind.OTHER,
            listOf(GlanceVersion(listOf(i), false, "표현$i")), headline = title)
        val sections = listOf(section("사실 전달", 0), section("기대·긍정", 1), section("사실 전달", 2), section("", 3))
        val buckets = editorialComparisonBuckets(sections)
        assertEquals(listOf(listOf(0, 2), listOf(1), listOf(3)),
            buckets.map { it.flatMap { section -> section.versions }.flatMap { it.pages } })
    }

    @Test fun repeatedViewSidesPreserveGenericAndSpecificChildrenAndArticleLinks() {
        fun article(id: String) = ViewCardArticleUi(id, PublisherItem(id, id, null))
        val generic = ViewCardItemUi("사실 전달", listOf(article("a"), article("b")))
        val specific = ViewCardItemUi("사법체계 개편 후 첫 합동수사", listOf(article("c"), article("d")))
        val card = ViewCardUi("원문", emptyList(), listOf(
            ViewCardSideUi("neutral", "중립·사실 전달", listOf(generic)),
            ViewCardSideUi("against", "비판", emptyList()),
            ViewCardSideUi("neutral", "중립·사실 전달", listOf(specific, generic))))
        val sides = editorialViewSides(card)
        assertEquals(1, sides.size)
        assertEquals(listOf(generic, specific), sides.single().items)
        assertEquals(listOf("a", "b", "c", "d"), sides.single().items.flatMap { it.articles }.map { it.articleId })
    }

}
