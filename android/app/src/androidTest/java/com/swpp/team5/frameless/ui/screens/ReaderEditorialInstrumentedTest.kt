package com.swpp.team5.frameless.ui.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReaderEditorialInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private fun page(id: String, publisher: String, marker: String, summary: String): ComparisonArticleUi {
        val body = "기사는 $marker 라고 전했다."
        val start = body.indexOf(marker)
        return ComparisonArticleUi(id, PublisherItem(id, publisher, null), "$publisher 제목", "", "https://example.com/$id", body,
            listOf(ComparisonEvidenceUi("BODY", TextRange(0, body.length), body,
                TextRange(start, start + marker.length), marker, "REPORTER", null, summary)))
    }
    private val one = page("newsis", "뉴시스", "국내 판매 증가", "뉴시스 짝별 설명")
    private val two = page("mbc", "MBC", "국내 판매 증가", "MBC 짝별 설명")
    private val extra = page("khan", "경향신문", "시장의 변화", "경향신문 짝별 설명")
    private val finding = FindingUi("f", listOf("F"), "BODY", TextRange(0, 4), "잠식했다", TextRange(0, 4),
        "잠식했다", "공통 설명", "공통 쟁점", listOf(one, two, extra), currentArticleId = "source",
        groups = WordingGroupsUi("전기차", listOf("source"),
            listOf(WordingGroupUi("판매 변화를 전함", "NONE", listOf(listOf("newsis", "mbc"))))))

    @Test fun comparisonCoachStaysFixedWhileEvidenceScrolls() {
        val coachVisible = mutableStateOf(true)
        var previousCalls = 0
        val pages = (1..12).map { page("outlet-$it", "언론사 $it", "비교 표현 $it", "설명 $it") }
        compose.setContent { FrameLESSTheme {
            FindingDetailSheet(finding.copy(comparisons = pages, groups = null), {},
                coachVisible = coachVisible.value, onCoachDone = { coachVisible.value = false },
                sourcePublisher = "서울경제", onCoachBack = { previousCalls++ })
        } }
        val coach = compose.onNodeWithTag("comparison-coach")
        val evidence = compose.onNodeWithTag("comparison-glance")
        val initialTop = coach.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val scrollRange = evidence.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange]
        val startOffset = scrollRange.value()
        evidence.performTouchInput { swipeUp() }
        compose.runOnIdle { assertTrue(scrollRange.value() > startOffset) }
        assertEquals(initialTop, coach.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNodeWithText("이전").performClick()
        compose.runOnIdle { assertEquals(1, previousCalls) }
        compose.onNodeWithText("완료").performClick()
        coach.assertDoesNotExist()
        evidence.assertIsDisplayed()
    }

    @Test fun viewCardDisclosesActualGroupsWithoutEmptySections() {
        var opened = ""
        val article = ViewCardArticleUi("target", one.publisher)
        val card = ViewCardUi("저장된 기사의 시각 그대로", emptyList(), listOf(
            ViewCardSideUi("same", "같은 시각", listOf(ViewCardItemUi("실제 초점 이름", listOf(article)))),
            ViewCardSideUi("opposite", "빈 그룹", emptyList())))
        val currentPublisher = PublisherItem("source", "서울경제", null)
        val expanded = mutableStateOf(false)
        compose.setContent {
            FrameLESSTheme {
                EditorialViewCard(card, onOpenArticle = { opened = it }, expanded = expanded.value,
                    onExpandedChange = { expanded.value = it }, currentPublisher = currentPublisher,
                    supportingContent = { androidx.compose.material3.Text("경제 관점 세부 내용") })
            }
        }
        compose.onNodeWithText(card.sentence).assertIsDisplayed()
        compose.onNodeWithText("서울경제의 보도 초점").assertIsDisplayed()
        compose.onNodeWithTag("publisher-logo-source").assertIsDisplayed()
        compose.onNodeWithText("현재 기사 · 서울경제").assertDoesNotExist()
        compose.onNodeWithText("실제 초점 이름").assertDoesNotExist()
        compose.onNodeWithText("경제 관점 세부 내용").assertDoesNotExist()
        compose.onNodeWithTag("view-card-disclosure").performClick()
        compose.onNodeWithText("현재 기사와 비교한 초점").assertDoesNotExist()
        compose.onNodeWithText("같은 시각").assertIsDisplayed()
        compose.onNodeWithText("실제 초점 이름").assertIsDisplayed()
        compose.onNodeWithText("경제 관점 세부 내용").assertIsDisplayed()
        compose.onNodeWithText("빈 그룹").assertDoesNotExist()
        compose.onNodeWithTag("view-card-article-target").performClick()
        assertEquals("target", opened)
        compose.onNodeWithTag("view-card-disclosure").performClick()
        compose.onNodeWithTag("view-card-article-target").assertDoesNotExist()
    }

    @Test fun sameWordingPublishersRemainIndividuallyReadable() {
        var opened: ComparisonArticleUi? = null
        var closed = false
        compose.setContent { FrameLESSTheme {
            FindingDetailSheet(finding, { closed = true }, { opened = it }, sourcePublisher = "서울경제")
        } }
        compose.onNodeWithText("판매 변화를 전함").assertDoesNotExist()
        compose.onNodeWithTag("comparison-inline-detail").assertDoesNotExist()
        compose.onNodeWithTag("comparison-row-newsis").assertExists()
        compose.onNodeWithTag("comparison-row-mbc").assertExists()
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().performClick()
        compose.onNodeWithText("판매 변화를 전함").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("MBC 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("뉴시스 짝별 설명").assertDoesNotExist()
        compose.onNodeWithText("이 기사 읽기").performScrollTo().performClick()
        compose.waitUntil { opened != null }
        assertEquals(two, opened)
        assertTrue(closed)
    }

    @Test fun sourceReferenceStaysStaticAndUncoveredRowsRemainReadable() {
        var closed = false
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding, { closed = true }, sourcePublisher = "서울경제") } }
        compose.onNodeWithContentDescription("경향신문").performScrollTo().performClick()
        compose.onNodeWithText("경향신문 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("comparison-current-reference").performScrollTo().assertHasNoClickAction()
        compose.onNodeWithTag("comparison-current-explanation").assertTextEquals(finding.explanation)
        assertTrue(!closed)
    }

    @Test fun emptyComparisonsDoNotOpenSheet() {
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding.copy(comparisons = emptyList()), {}) } }
        compose.onNodeWithText("다른 보도와 비교").assertDoesNotExist()
    }

    @Test fun openRowCollapsesAndReopensWithoutChangingPublisher() {
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding, {}, sourcePublisher = "서울경제") } }
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().performClick()
        compose.onNodeWithText("MBC 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().performClick()
        compose.onNodeWithTag("comparison-inline-detail").assertDoesNotExist()
        compose.onNodeWithTag("comparison-row-mbc").performClick()
        compose.onNodeWithText("MBC 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("뉴시스 짝별 설명").assertDoesNotExist()
    }

    @Test fun currentArticleAppearsOnceWithoutNeutralityVerdict() {
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding, {}, sourcePublisher = "서울경제") } }
        compose.onAllNodesWithText("잠식했다", substring = true).assertCountEquals(1)
        compose.onNodeWithText("기준 · $BASE_TITLE").assertDoesNotExist()
        compose.onNodeWithText("비교 기준 · 담담한 표현").assertDoesNotExist()
        compose.onNodeWithText("다른 보도의 표현").assertDoesNotExist()
        compose.onNodeWithTag("comparison-current-reference").assertHasNoClickAction()
        compose.onNodeWithTag("comparison-current-explanation").assertTextEquals(finding.explanation)
        compose.onNodeWithTag("comparison-row-newsis").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().assertIsDisplayed()
    }
    @Test fun sharedBaseArticlesUseTheirOwnMarkersInPeerRows() {
        val different = page("mbc", "MBC", "순리대로 처리할 것으로 생각한다", "MBC만의 설명")
        val grouped = finding.copy(comparisons = listOf(one, different, extra), groups = WordingGroupsUi(
            "대상", listOf("newsis", "mbc"), listOf(WordingGroupUi("현재 메시지", "NONE", listOf(listOf("source", "khan"))))))
        compose.setContent { FrameLESSTheme { FindingDetailSheet(grouped, {}, sourcePublisher = "서울경제") } }
        compose.onNodeWithText("어조 분류 없음").assertDoesNotExist()
        compose.onAllNodesWithText("다른 보도의 표현").assertCountEquals(1)
        compose.onNodeWithText("다른 보도의 표현").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("comparison-row-newsis").performScrollTo().assert(hasText("국내 판매 증가"))
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().assert(hasText("순리대로 처리할 것으로 생각한다"))
            .performClick()
        compose.onNodeWithText("MBC만의 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("뉴시스 짝별 설명").assertDoesNotExist()
    }

    @Test fun disclosureParentCountsAllChildrenWithoutPromotingGenericChild() {
        fun article(id: String) = ViewCardArticleUi(id, PublisherItem(id, id, null))
        val items = listOf("같은 초점", "사실 전달", "사법체계 개편 후 첫 합동수사").mapIndexed { i, label ->
            ViewCardItemUi(label, listOf(article("${i}a"), article("${i}b")))
        }
        val criticism = ViewCardSideUi("against", "비판을 앞세운 기사", listOf(
            ViewCardItemUi("비판을 앞세움", listOf(article("criticism"))),
            ViewCardItemUi("국민의힘의 비판을 앞세움", listOf(article("named-criticism")))
        ))
        val card = ViewCardUi("저장된 요약", emptyList(), listOf(
            ViewCardSideUi("neutral", "중립·사실 전달", items), criticism
        ))
        val unnamedPublisher = PublisherItem("source", "", null)
        val expanded = mutableStateOf(false)
        var opened = ""
        compose.setContent {
            FrameLESSTheme {
                EditorialViewCard(card, onOpenArticle = { opened = it }, expanded = expanded.value,
                    onExpandedChange = { expanded.value = it }, currentPublisher = unnamedPublisher)
            }
        }
        compose.onNodeWithText("이 기사의 보도 초점").assertIsDisplayed()
        compose.onNodeWithTag("publisher-logo-source").assertDoesNotExist()
        compose.onNodeWithTag("view-card-disclosure").performClick()
        val headingBounds = compose.onNodeWithText("사실 전달에 초점을 뒀어요").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val countBounds = compose.onNodeWithText("6곳").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(headingBounds.right <= countBounds.left)
        var previousRowBottom = headingBounds.bottom
        items.forEach { item ->
            val labelBounds = compose.onNodeWithText(item.label).assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val logos = item.articles.map {
                compose.onNodeWithTag("view-card-article-${it.articleId}").assertIsDisplayed()
                    .fetchSemanticsNode().boundsInRoot
            }
            assertTrue(previousRowBottom < labelBounds.top)
            assertTrue(headingBounds.left < labelBounds.left)
            assertTrue(logos.all { labelBounds.center.y in it.top..it.bottom && labelBounds.right <= it.left })
            previousRowBottom = logos.maxOf { it.bottom }
        }
        compose.onNodeWithTag("view-card-article-1a").performClick()
        compose.runOnIdle { assertEquals("1a", opened) }

        compose.onNodeWithText("비판하는 입장을 강조했어요").assertIsDisplayed()
        compose.onNodeWithText("비판을 앞세움").assertIsDisplayed()
        compose.onNodeWithText("국민의힘의 비판을 앞세움").assertIsDisplayed()
        compose.onNodeWithTag("view-card-article-criticism").performClick()
        compose.runOnIdle { assertEquals("criticism", opened) }
        compose.onNodeWithTag("view-card-article-named-criticism").performClick()
        compose.runOnIdle { assertEquals("named-criticism", opened) }
    }

    @Test fun initiallyCollapsedSheetKeepsHeightWhenPeerOpensAndCloses() {
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding, {}, sourcePublisher = "서울경제") } }
        compose.onNodeWithTag("comparison-inline-detail").assertDoesNotExist()
        val initial = compose.onNodeWithTag("comparison-glance").fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithTag("comparison-row-newsis").performScrollTo().performClick()
        compose.onNodeWithText("뉴시스 짝별 설명").performScrollTo().assertIsDisplayed()
        assertEquals(initial, compose.onNodeWithTag("comparison-glance").fetchSemanticsNode().boundsInRoot.height, 1f)
        compose.onNodeWithTag("comparison-row-newsis").performScrollTo().performClick()
        compose.onNodeWithTag("comparison-inline-detail").assertDoesNotExist()
        assertEquals(initial, compose.onNodeWithTag("comparison-glance").fetchSemanticsNode().boundsInRoot.height, 1f)
    }

    @Test fun dividersOnlySeparateClassificationsRegardlessOfExpansion() {
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding, {}, sourcePublisher = "서울경제") } }
        fun assertBoundary() {
            compose.onNodeWithTag("comparison-classification-divider-0").assertDoesNotExist()
            compose.onAllNodesWithTag("comparison-classification-divider-1").assertCountEquals(1)
            compose.onNodeWithTag("comparison-classification-divider-2").assertDoesNotExist()
        }
        assertBoundary()
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().performClick()
        assertBoundary()
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().performClick()
        assertBoundary()
    }

    @Test fun findingChangeResetsDetailAndBlankSourceAddsNoParagraph() {
        val current = mutableStateOf(finding)
        compose.setContent { FrameLESSTheme { FindingDetailSheet(current.value, {}, sourcePublisher = "서울경제") } }
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().performClick()
        compose.onNodeWithText("MBC 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { current.value = finding.copy(id = "next", markerText = "새 표현", explanation = "새 표현의 설명",
            comparisons = listOf(extra), groups = null) }
        compose.onNodeWithTag("comparison-inline-detail").assertDoesNotExist()
        compose.onNodeWithTag("comparison-current-explanation").performScrollTo().assertTextEquals("새 표현의 설명")
        compose.onNodeWithTag("comparison-row-mbc").assertDoesNotExist()
        compose.runOnIdle { current.value = current.value.copy(explanation = "") }
        compose.onNodeWithTag("comparison-current-explanation").assertDoesNotExist()
    }

    @Test fun overviewIsOnlyAFallbackWhenEveryPairSummaryIsBlank() {
        val blank = one.copy(evidence = one.evidence.map { it.copy(summary = "") })
        val current = mutableStateOf(finding.copy(comparisons = listOf(blank), comparisonOverview = "공통 비교 설명"))
        compose.setContent { FrameLESSTheme { FindingDetailSheet(current.value, {}, sourcePublisher = "서울경제") } }
        compose.onNodeWithText("공통 비교 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("comparison-current-explanation").performScrollTo().assertTextEquals(finding.explanation)
        compose.runOnIdle { current.value = current.value.copy(comparisons = listOf(blank, two)) }
        compose.onNodeWithText("공통 비교 설명").assertDoesNotExist()
        compose.onNodeWithTag("comparison-row-mbc").performScrollTo().performClick()
        compose.onNodeWithText("MBC 짝별 설명").performScrollTo().assertIsDisplayed()
    }

}
