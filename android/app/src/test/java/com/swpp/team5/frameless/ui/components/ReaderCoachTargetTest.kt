package com.swpp.team5.frameless.ui.components

import android.graphics.Color
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.screens.NewsReaderScreen
import com.swpp.team5.frameless.ui.screens.ReaderCoachUi
import com.swpp.team5.frameless.ui.viewmodel.ArticleReaderState
import com.swpp.team5.frameless.ui.viewmodel.ReaderCoachStep
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderCoachTargetTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun wrappedTitleSpotlightRejectsUnmarkedWordsInsideItsEnclosingRectangle() {
        val title = "Daily news: wording changes across multiple title lines in this article"
        val marker = "wording changes across multiple title lines"
        val start = title.indexOf(marker)
        val finding = FindingUi("f-title", listOf("C"), "TITLE", TextRange(0, title.length), title,
            TextRange(start, start + marker.length), marker, "표현 설명", "", emptyList())
        val article = ArticleDetail("coach", PublisherItem("yna", "연합뉴스", null), title, "Body text.",
            NewsCategory.POLITICS, "2026-11-29T00:00:00Z", "https://example.com/a", StoredAnalysisState.READY,
            contentHash = "a".repeat(64))
        val step = mutableStateOf<ReaderCoachStep?>(ReaderCoachStep.TAP_FINDING)
        compose.setContent {
            NewsReaderScreen(ArticleReaderState(articleId = article.id, article = article,
                analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "test", listOf(finding))),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                savedPending = false, saveError = null,
                coach = ReaderCoachUi(step = step.value,
                    onFindingOpened = { step.value = ReaderCoachStep.ANNOTATION_DOCK }))
        }
        compose.onNodeWithText("보라색 글씨를 눌러 보세요").assertExists()
        val node = compose.onNodeWithText(title)
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val firstLine = layout.getLineForOffset(start)
        assertTrue(layout.getLineForOffset(start + marker.length - 1) > firstLine)
        // The old union rectangle exposed unmarked words at the start of this line.
        val gap = Offset(layout.getLineLeft(firstLine) + 2f,
            (layout.getLineTop(firstLine) + layout.getLineBottom(firstLine)) / 2f)
        assertTrue(layout.getOffsetForPosition(gap) < start)
        node.performTouchInput { click(gap) }
        assertEquals(ReaderCoachStep.TAP_FINDING, step.value)
        node.performTouchInput { click(layout.getBoundingBox(start + 2).center) }
        assertEquals(ReaderCoachStep.ANNOTATION_DOCK, step.value)
    }

    @Test
    @OptIn(coil3.annotation.DelicateCoilApi::class)
    fun bodyCoachAfterPhotoAndCaptionUsesTheVisibleMarkerCoordinates() {
        val body = "첫 문단.\n|  | \n| 실제 사진 설명. | \n이 기사는 중요한 표현의 의미를 설명합니다. 이후 문장입니다."
        val marker = "중요한 표현의 의미를 설명합니다"
        val start = body.indexOf(marker)
        val split = body.indexOf('\n')
        val paragraph = body.substring(body.indexOf("이 기사는"))
        val finding = FindingUi("f-body", listOf("C"), "BODY", TextRange(body.indexOf("이 기사는"), body.length), paragraph,
            TextRange(start, start + marker.length), marker, "표현 설명", "", emptyList())
        val article = ArticleDetail("body-coach", PublisherItem("yna", "연합뉴스", null), "기사 제목", body,
            NewsCategory.POLITICS, "2026-11-29T00:00:00Z", "https://example.com/a", StoredAnalysisState.READY,
            contentHash = "a".repeat(64), images = listOf(ArticleImage("https://fixture.example/photo.webp", 1200, 800,
                body.codePointCount(0, split))))
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain -> SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY) })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        val step = mutableStateOf<ReaderCoachStep?>(ReaderCoachStep.TAP_FINDING)
        try {
            compose.setContent {
                NewsReaderScreen(ArticleReaderState(articleId = article.id, article = article,
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "test", listOf(finding))),
                    onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                    savedPending = false, saveError = null,
                    coach = ReaderCoachUi(step = step.value,
                        onFindingOpened = { step.value = ReaderCoachStep.ANNOTATION_DOCK }))
            }
            compose.onNodeWithText("보라색 글씨를 눌러 보세요").assertExists()
            compose.onNodeWithText("실제 사진 설명.").assertExists()
            val captionLayouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText("실제 사진 설명.").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(captionLayouts) }
            assertEquals(13f, captionLayouts.single().layoutInput.style.fontSize.value, 0f)
            assertEquals(20f, captionLayouts.single().layoutInput.style.lineHeight.value, 0f)
            val node = compose.onNodeWithText(paragraph)
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val local = paragraph.indexOf(marker)
            assertEquals("f-body", layouts.single().layoutInput.text.getStringAnnotations("finding", local, local + 1).single().item)
            node.performTouchInput { click(layouts.single().getBoundingBox(local + 2).center) }
            assertEquals(ReaderCoachStep.ANNOTATION_DOCK, step.value)
        } finally { SingletonImageLoader.reset(); loader.shutdown() }
    }
}
