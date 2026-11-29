package com.swpp.team5.frameless.ui.screens

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.viewmodel.ArticleReaderState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReaderBodyFormattingInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun secondaryTypographyPreservesMarkerSelectionAndIdleManualChoice() {
        val title = "기사 제목"
        val summary = "핵심 내용을 정리한 부제입니다."
        val caption = "현장 사진 설명입니다."
        val body = "$summary\n\n" + "일반 기사 문장을 읽습니다.\n\n".repeat(18) + caption
        fun finding(id: String, scope: String, text: String) = FindingUi(
            id = id, categories = listOf("D"), scope = scope,
            sentenceRange = TextRange(0, text.length), sentenceText = text,
            markerRange = TextRange(0, text.length), markerText = text,
            explanation = "표현의 차이를 확인합니다.", comparisonOverview = "", comparisons = emptyList())
        val article = ArticleDetail("format", PublisherItem("yna", "연합뉴스", null), title, body,
            NewsCategory.POLITICS, "2026-11-30T00:00:00Z", "https://example.com/a", StoredAnalysisState.READY,
            bodyFormatting = listOf(ArticleBodyRange(ArticleBodyKind.SUMMARY, 0, summary.length),
                ArticleBodyRange(ArticleBodyKind.CAPTION, body.indexOf(caption), body.length)))
        compose.setContent {
            NewsReaderScreen(ArticleReaderState(articleId = article.id, article = article,
                analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "v1", listOf(
                    finding("title", "TITLE", title), finding("summary", "BODY", summary))), analysisEnabled = true),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                savedPending = false, saveError = null)
        }
        fun fontSize(text: String): androidx.compose.ui.unit.TextUnit {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single().layoutInput.style.fontSize
        }
        assertEquals(14.sp, fontSize(summary))
        compose.onNodeWithText(summary).performTouchInput { click(center) }
        compose.onNodeWithText("“$summary”").assertIsDisplayed()
        compose.onNodeWithText(caption).performScrollTo()
        assertEquals(13.sp, fontSize(caption))
        // Semantics/programmatic scrolling must not replace a deliberate marker tap.
        compose.onNodeWithText("“$summary”").assertIsDisplayed()
    }
}
