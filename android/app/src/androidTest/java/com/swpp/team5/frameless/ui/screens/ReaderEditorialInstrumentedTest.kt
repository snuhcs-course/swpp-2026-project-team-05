package com.swpp.team5.frameless.ui.screens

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

    @Test fun viewCardDisclosesActualGroupsWithoutEmptySections() {
        var opened = ""
        val article = ViewCardArticleUi("target", one.publisher)
        val card = ViewCardUi("저장된 기사의 시각 그대로", emptyList(), listOf(
            ViewCardSideUi("same", "같은 시각", listOf(ViewCardItemUi("실제 초점 이름", listOf(article)))),
            ViewCardSideUi("opposite", "빈 그룹", emptyList())))
        compose.setContent { FrameLESSTheme { EditorialViewCard(card, onOpenArticle = { opened = it },
            supportingContent = { androidx.compose.material3.Text("경제 관점 세부 내용") }) } }
        compose.onNodeWithText(card.sentence).assertIsDisplayed()
        compose.onNodeWithText("실제 초점 이름").assertDoesNotExist()
        compose.onNodeWithText("경제 관점 세부 내용").assertDoesNotExist()
        compose.onNodeWithTag("view-card-disclosure").performClick()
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
        compose.onNodeWithText("판매 변화를 전함").assertIsDisplayed()
        compose.onNodeWithContentDescription("MBC", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("MBC 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("뉴시스 짝별 설명").assertDoesNotExist()
        compose.onNodeWithText("이 기사 읽기").performScrollTo().performClick()
        compose.waitUntil { opened != null }
        assertEquals(two, opened)
        assertTrue(closed)
    }

    @Test fun sourceAndUncoveredRowsStayReachable() {
        var closed = false
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding, { closed = true }, sourcePublisher = "서울경제") } }
        compose.onNodeWithContentDescription("경향신문").performScrollTo().performClick()
        compose.onNodeWithText("경향신문 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("comparison-current-reference").performScrollTo().performClick()
        compose.waitUntil { closed }
    }

    @Test fun emptyComparisonsDoNotOpenSheet() {
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding.copy(comparisons = emptyList()), {}) } }
        compose.onNodeWithText("다른 보도와 비교").assertDoesNotExist()
    }

    @Test fun openRowCollapsesAndReopensWithoutChangingPublisher() {
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding, {}, sourcePublisher = "서울경제") } }
        compose.onNodeWithContentDescription("MBC", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("MBC 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("뉴시스 · MBC").performScrollTo().performClick()
        compose.onNodeWithTag("comparison-inline-detail").assertDoesNotExist()
        compose.onNodeWithContentDescription("뉴시스 · MBC").performClick()
        compose.onNodeWithText("MBC 짝별 설명").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("뉴시스 짝별 설명").assertDoesNotExist()
    }

    @Test fun currentArticleAppearsOnceWithItsBaseMembership() {
        compose.setContent { FrameLESSTheme { FindingDetailSheet(finding, {}, sourcePublisher = "서울경제") } }
        compose.onAllNodesWithText("잠식했다", substring = true).assertCountEquals(1)
        compose.onNodeWithText("기준 · $BASE_TITLE").assertIsDisplayed()
        compose.onNodeWithContentDescription("뉴시스 · MBC").performScrollTo().assertIsDisplayed()
    }
}
