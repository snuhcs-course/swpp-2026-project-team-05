package com.swpp.team5.frameless.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.data.AppearanceMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Nested MY pages accept the same left-edge swipe back as Saved and the Reader. */
class NestedScreenSwipeBackInstrumentedTest {
    @get:Rule
    val compose = createComposeRule()

    private fun swipeFromMiddleThenEdge(backCalls: () -> Int) {
        compose.onRoot().performTouchInput {
            swipe(Offset(width * 0.35f, centerY), Offset(width * 0.85f, centerY), durationMillis = 350)
        }
        compose.runOnIdle { assertEquals("a mid-screen drag is not a back gesture", 0, backCalls()) }

        compose.onRoot().performTouchInput {
            swipe(Offset(1f, centerY), Offset(width * 0.65f, centerY), durationMillis = 350)
        }
        compose.runOnIdle { assertEquals(1, backCalls()) }
    }

    @Test
    fun subscriptionManagementGoesBackOnEdgeSwipe() {
        var backCalls = 0
        compose.setContent {
            PortalFollowedPublishersScreen(
                publishers = listOf(PublisherItem("yna", "연합뉴스", null)),
                onBack = { backCalls += 1 },
                onToggle = { _, _ -> }
            )
        }
        swipeFromMiddleThenEdge { backCalls }
    }

    @Test
    fun appearanceSettingsGoBackOnEdgeSwipe() {
        var backCalls = 0
        compose.setContent {
            PortalAppearanceSettingsScreen(
                mode = AppearanceMode.SYSTEM,
                onMode = {},
                onBack = { backCalls += 1 }
            )
        }
        swipeFromMiddleThenEdge { backCalls }
    }
}
