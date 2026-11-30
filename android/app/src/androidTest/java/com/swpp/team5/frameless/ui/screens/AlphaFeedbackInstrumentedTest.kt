package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import com.swpp.team5.frameless.ui.theme.Fl
import com.swpp.team5.frameless.ui.viewmodel.NewsSection
import com.swpp.team5.frameless.ui.viewmodel.PortalDiscoveryState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

class AlphaFeedbackInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val publisher = PublisherItem("yna", "연합뉴스", null)

    private fun story(id: String) = StorySummary(
        "article:$id",
        ArticleSummary(id, publisher, "기사 $id", NewsCategory.POLITICS,
            "2026-11-30T00:00:00Z", StoredAnalysisState.READY), 1,
        listOf(publisher), "2026-11-30T00:00:00Z"
    )

    @Test
    fun guestAuthActionsKeepFullHeightAndReadableLabels() {
        val dark = mutableStateOf(false)
        val scale = mutableStateOf(1f)
        var logins = 0
        var registrations = 0
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                FrameLESSTheme(darkTheme = dark.value) {
                    Surface(color = Fl.Card) {
                        ContextualAuthContent("반응을 남겨보세요", "로그인하면 기사에 반응할 수 있어요.",
                            { logins++ }, { registrations++ })
                    }
                }
            }
        }
        for (isDark in listOf(false, true)) for (fontScale in listOf(1f, 1.5f)) {
            compose.runOnIdle { dark.value = isDark; scale.value = fontScale }
            val bitmap = compose.onNodeWithTag("contextual-auth-sheet").captureToImage().asAndroidBitmap()
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            File(context.cacheDir, "alpha-auth-$isDark-$fontScale.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            for ((tag, label) in listOf("contextual-auth-login" to "로그인", "contextual-auth-register" to "회원가입")) {
                val button = compose.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                val text = compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
                val layouts = mutableListOf<TextLayoutResult>()
                text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                val result = layouts.single()
                assertEquals("The fixture must exercise the requested font scale",
                    fontScale, result.layoutInput.density.fontScale, 0.001f)
                assertFalse("$label must not clip vertically at font scale $fontScale", result.didOverflowHeight)
                assertEquals("The complete action label fits on one line", 1, result.lineCount)
                assertFalse("The label must not be ellipsized", result.isLineEllipsized(0))
                // The paragraph container can be wider than short, centred button
                // text. Check the actual glyph extents, not that container width.
                val glyphs = label.indices.map(result::getBoundingBox)
                assertTrue("$label glyphs must fit: size=${result.size}, glyphs=$glyphs",
                    glyphs.minOf { it.left } >= -1f && glyphs.maxOf { it.right } <= result.size.width + 1f)
                val b = button.fetchSemanticsNode().boundsInRoot
                val t = text.fetchSemanticsNode().boundsInRoot
                assertTrue("The full label belongs inside its button", t.top >= b.top && t.bottom <= b.bottom)
            }
        }
        compose.onNodeWithTag("contextual-auth-login").performClick()
        compose.onNodeWithTag("contextual-auth-register").performClick()
        compose.runOnIdle { assertEquals(1, logins); assertEquals(1, registrations) }
    }

    @Test
    fun newsGuideDisappearsWhenReaderTutorialCompletes() {
        val show = mutableStateOf(true)
        var replays = 0
        compose.setContent {
            FrameLESSTheme {
                PortalNewsScreen(
                    state = PortalDiscoveryState(newsSection = NewsSection.NEWS, newsStories = listOf(story("a"))),
                    publishers = emptyList(), session = null, listState = rememberLazyListState(),
                    onSection = {}, onSearch = {}, onTutorial = { replays++ }, onRefresh = {}, onRetry = {},
                    onLoadMore = {}, onArticle = {}, onPublisher = {}, onPublisherBack = {},
                    onPublisherRetry = {}, onPublisherLoadMore = {}, onSubscription = { _, _ -> },
                    showReadingGuide = show.value
                )
            }
        }
        compose.onNodeWithText("FrameLESS로 기사 읽기").performClick()
        compose.runOnIdle { assertEquals(1, replays); show.value = false }
        compose.onNodeWithText("FrameLESS로 기사 읽기").assertDoesNotExist()
        compose.onNodeWithText("기사 a").assertIsDisplayed()
    }

    @Test
    fun discoverySeparatorsStayBetweenRowsAsTheListChanges() {
        val count = mutableStateOf(3)
        compose.setContent {
            FrameLESSTheme {
                StoryFeed(PortalDiscoveryState(newsStories = (1..count.value).map { story("$it") }),
                    rememberLazyListState(), {}, {}, {}, {})
            }
        }
        for (size in listOf(3, 1, 0, 2)) {
            compose.runOnIdle { count.value = size }
            compose.onAllNodesWithTag("discovery-row-divider").assertCountEquals((size - 1).coerceAtLeast(0))
        }
    }

    @Test
    fun highlightPressFeedbackReleasesAndCancelsWithoutChangingTheText() {
        val sentence = "앞부분. 중요한 표현을 읽습니다. 뒷부분."
        val marker = "중요한 표현"
        val start = sentence.indexOf(marker)
        val finding = FindingUi("f", listOf("C"), "BODY", TextRange(0, sentence.length), sentence,
            TextRange(start, start + marker.length), marker, "표현 설명", "", emptyList())
        lateinit var layout: TextLayoutResult
        var taps = 0
        compose.setContent {
            FrameLESSTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    FindingText(annotatedFindings(sentence, listOf(finding)), listOf(finding),
                        18, 30, FontWeight.Normal, { taps++ }, onTextLayout = { layout = it })
                    Spacer(Modifier.height(1400.dp))
                }
            }
        }
        val text = compose.onNodeWithText(sentence)
        var target = Offset.Zero
        var restingSpans = 0
        compose.runOnIdle { target = layout.getBoundingBox(start + 1).center; restingSpans = layout.layoutInput.text.spanStyles.size }
        repeat(2) {
            text.performTouchInput { down(target) }
            compose.runOnIdle {
                assertEquals(sentence, layout.layoutInput.text.text)
                assertEquals(restingSpans + 1, layout.layoutInput.text.spanStyles.size)
            }
            text.performTouchInput { up() }
            compose.runOnIdle { assertEquals(restingSpans, layout.layoutInput.text.spanStyles.size) }
        }
        compose.runOnIdle { assertEquals(2, taps) }
        text.performTouchInput { down(target); moveBy(Offset(0f, -180f)); up() }
        compose.runOnIdle { assertEquals(2, taps); assertEquals(restingSpans, layout.layoutInput.text.spanStyles.size) }
    }
}
