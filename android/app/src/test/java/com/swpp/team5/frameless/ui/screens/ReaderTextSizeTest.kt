package com.swpp.team5.frameless.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.components.*
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h760dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderTextSizeTest {
    @get:Rule val compose = createComposeRule()
    private class MemoryStore : ReaderTextSizeStore { override var size = ReaderTextSize.DEFAULT }

    @Test fun preferenceFallbackAndRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("frameless_reading", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        assertEquals(ReaderTextSize.DEFAULT, SharedPrefsReaderTextSizeStore(context).size)
        prefs.edit().putString("text_size", "FUTURE_SIZE").commit()
        assertEquals(ReaderTextSize.DEFAULT, SharedPrefsReaderTextSizeStore(context).size)
        prefs.edit().putInt("text_size", 12).commit()
        assertEquals(ReaderTextSize.DEFAULT, SharedPrefsReaderTextSizeStore(context).size)
        ReaderTextSize.entries.forEach {
            SharedPrefsReaderTextSizeStore(context).size = it
            assertEquals(it, SharedPrefsReaderTextSizeStore(context).size)
            assertTrue(it.scaled(13) < it.scaled(15))
            assertTrue(it.scaled(27) > it.scaled(15))
        }
        prefs.edit().clear().commit()
    }

    @Test fun sheetSelectsPersistsAndResets() {
        val store = MemoryStore()
        compose.setContent { FrameLESSTheme { ReaderTextSizeHost(store) {
            TextButton(onClick = LocalReaderTextSize.current.open) { Text("글자 크기 열기") }
        } } }
        compose.onNodeWithText("글자 크기 열기").performClick()
        compose.onNodeWithText("크게").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(ReaderTextSize.LARGE, store.size) }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("reader-size-preview").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(18f, layouts.single().layoutInput.style.fontSize.value)
        compose.onNodeWithText("완료").performClick()
        compose.onNodeWithText("글자 크기 열기").performClick()
        compose.onNodeWithText("크게").assertIsSelected()
        compose.onNodeWithText("기본값으로").performClick()
        compose.onNodeWithText("기본").assertIsSelected()
        compose.runOnIdle { assertEquals(ReaderTextSize.DEFAULT, store.size) }
    }

    @Test fun myEntryUsesTheSharedTextSizeAction() {
        var opens = 0
        compose.setContent { FrameLESSTheme {
            CompositionLocalProvider(LocalReaderTextSize provides ReaderTextSizeUi(open = { opens++ })) {
                PortalProfileScreen(session = null, analysisEnabled = true, onAnalysisEnabled = {},
                    scrollHapticsEnabled = true, onScrollHaptics = {},
                    followedCount = 0, onLogin = {}, onSources = {}, onTutorial = {},
                    appearanceMode = AppearanceMode.SYSTEM, onAppearance = {}, onLogout = {})
            }
        } }
        compose.onNodeWithText("글자 크기").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test fun sheetStaysUsableWithLargeSystemTextInBothThemes() {
        val dark = androidx.compose.runtime.mutableStateOf(false)
        val store = MemoryStore()
        compose.setContent { FrameLESSTheme(darkTheme = dark.value) {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 1.5f)) {
                ReaderTextSizeHost(store) {
                    TextButton(onClick = LocalReaderTextSize.current.open) { Text("글자 크기 열기") }
                }
            }
        } }
        compose.onNodeWithText("글자 크기 열기").performClick()
        compose.onNodeWithText("크게").performClick().assertIsSelected()
        compose.onNodeWithText("완료").assertIsDisplayed()
        compose.runOnIdle { dark.value = true }
        compose.onNodeWithTag("reader-size-preview").assertIsDisplayed()
        compose.onNodeWithText("완료").performClick()
        compose.onNodeWithText("글자 크기 열기").assertIsDisplayed()
    }
    @Test fun readerActionReflowsAroundTheSameSourceLine() {
        val store = MemoryStore()
        val body = List(65) { "기사 본문은 원문 그대로 유지됩니다. 문장을 읽던 위치도 이어집니다." }.joinToString("\n")
        val article = ArticleDetail("size-reader", PublisherItem("yna", "연합뉴스", null),
            "긴 기사의 글자 크기를 조절합니다", body, NewsCategory.SOCIETY, "2026-12-13T10:00:00+09:00",
            "https://example.com/size", StoredAnalysisState.READY, contentHash = "stable")
        var anchor: ReaderTextAnchor? = null
        compose.setContent { FrameLESSTheme { ReaderTextSizeHost(store) {
            NewsReaderScreen(com.swpp.team5.frameless.ui.viewmodel.ArticleReaderState(
                articleId = article.id, article = article, initialScrollOffset = 900,
                analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "v1", emptyList())),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                savedPending = false, saveError = null, onReadingAnchor = { anchor = it })
        } } }
        compose.waitUntil { anchor?.offset?.let { it > 0 } == true }
        val before = anchor!!
        compose.onNodeWithContentDescription("글자 크기").performClick()
        compose.onNodeWithText("크게").performClick()
        compose.onNodeWithText("완료").performClick()
        compose.waitForIdle()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(body).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(body, layout.layoutInput.text.text)
        assertEquals(18f, layout.layoutInput.style.fontSize.value)
        assertEquals(layout.getLineStart(layout.getLineForOffset(before.offset)), anchor!!.offset)
    }

    @Test fun resizingAtTheTopPreservesSelectedFindingAndArticle() {
        val store = MemoryStore()
        val body = List(40) { "원문을 수정하지 않고 읽기 크기만 조절합니다." }.joinToString("\n")
        val title = "주택 공급 계획 발표"
        val article = ArticleDetail("size-top", PublisherItem("yna", "연합뉴스", null), title,
            body, NewsCategory.SOCIETY, "2026-12-13T10:00:00+09:00", "https://example.com/top",
            StoredAnalysisState.READY, contentHash = "stable")
        val finding = FindingUi("selected", listOf("B"), "TITLE", TextRange(0, title.length), title,
            TextRange(0, 2), "주택", "선택한 표현 설명은 유지돼요.", "", emptyList())
        var haptics = 0
        compose.setContent { FrameLESSTheme { ReaderTextSizeHost(store) {
            NewsReaderScreen(com.swpp.team5.frameless.ui.viewmodel.ArticleReaderState(
                articleId = article.id, article = article, initialSelectedFindingId = "selected",
                analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "v1", listOf(finding))),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                savedPending = false, saveError = null, onScrollHaptic = { haptics++ })
        } } }
        compose.onNodeWithContentDescription("글자 크기").assertWidthIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("글자 크기").performClick()
        compose.onNodeWithText("크게").performClick()
        compose.onNodeWithText("작게").performClick()
        compose.onNodeWithText("완료").performClick()
        compose.onNodeWithText("선택한 표현 설명은 유지돼요.").assertIsDisplayed()
        val range = compose.onNodeWithTag("article-reader-scroll").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(0f, range.value())
        assertEquals(0, haptics)
    }

}
