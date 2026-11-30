package com.swpp.team5.frameless.ui.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PublisherManagementSearchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun filtersNamesClearsAndResetsTheResultList() {
        val publishers = listOf(PublisherItem("jtbc", "JTBC", null), PublisherItem("yna", "연합뉴스", null)) +
            (0..24).map { PublisherItem("p$it", "뉴스 $it", null) }
        compose.setContent { FrameLESSTheme {
            PortalFollowedPublishersScreen(publishers, onBack = {}, onToggle = { _, _ -> }, isGuest = true)
        } }
        val field = compose.onNodeWithTag("publisher-management-query")
        field.assertIsDisplayed().assertIsNotFocused()
        val top = field.fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithTag("subscription-management-results").performScrollToNode(hasTestTag("subscription-row-p24"))
        field.assertIsDisplayed()
        assertEquals(top, field.fetchSemanticsNode().boundsInRoot.top, 0.5f)
        field.performTextReplacement(" jTbC ")
        field.assertTextEquals(" jTbC ")
        compose.onNodeWithTag("subscription-button-jtbc").assertIsDisplayed()
        compose.onNodeWithTag("subscription-row-yna").assertDoesNotExist()
        field.performTextReplacement("뉴")
        compose.onNodeWithTag("subscription-row-yna").assertIsDisplayed() // first match, not the old scroll position
        compose.onNodeWithTag("subscription-row-jtbc").assertDoesNotExist()
        field.performTextReplacement("없는 언론사")
        compose.onNodeWithText("일치하는 언론사가 없어요").assertIsDisplayed()
        compose.onNodeWithContentDescription("언론사 검색어 지우기").performClick()
        compose.onNodeWithTag("subscription-row-jtbc").assertIsDisplayed()
        compose.onNodeWithText("일치하는 언론사가 없어요").assertDoesNotExist()
        field.performTextReplacement("   ")
        compose.onNodeWithTag("subscription-row-jtbc").assertIsDisplayed()
    }

    @Test fun filteredActionsKeepPublisherIdentityAndConfirmedState() {
        val publishers = mutableStateOf(listOf(PublisherItem("yna", "연합뉴스", null), PublisherItem("mbc", "MBC", null)))
        val pending = mutableStateOf(emptySet<String>())
        val actions = mutableListOf<Pair<String, Boolean>>()
        compose.setContent { FrameLESSTheme {
            PortalFollowedPublishersScreen(publishers.value, onBack = {},
                onToggle = { publisher, followed -> actions += publisher.code to followed },
                pendingPublisherCodes = pending.value, errors = mapOf("yna" to "연합뉴스 저장 실패"))
        } }
        val field = compose.onNodeWithTag("publisher-management-query")
        field.performTextReplacement("mb")
        compose.onNodeWithTag("subscription-button-mbc").performClick()
        compose.runOnIdle { pending.value = setOf("mbc") }
        compose.onNodeWithTag("subscription-button-mbc").assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "구독 안 함"))
        compose.onNodeWithTag("subscription-error-yna").assertDoesNotExist()
        field.performTextReplacement("연")
        compose.onNodeWithTag("subscription-button-yna").assertIsEnabled()
        compose.onNodeWithTag("subscription-error-yna").assertIsDisplayed()
        compose.runOnIdle {
            publishers.value = publishers.value.map { if (it.code == "mbc") it.copy(isFollowed = true) else it }
            pending.value = emptySet()
        }
        field.performTextReplacement("MBC")
        compose.onNodeWithTag("subscription-button-mbc")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "구독 중")).performClick()
        assertEquals(listOf("mbc" to true, "mbc" to false), actions)
        compose.runOnIdle { publishers.value = emptyList() }
        compose.onNodeWithText("표시할 언론사가 없어요").assertIsDisplayed()
        compose.onNodeWithText("일치하는 언론사가 없어요").assertDoesNotExist()
    }
}
