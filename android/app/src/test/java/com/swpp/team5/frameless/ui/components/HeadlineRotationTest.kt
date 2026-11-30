package com.swpp.team5.frameless.ui.components

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Test the controller's exact deadlines on its own coroutine clock. */
@OptIn(ExperimentalCoroutinesApi::class)
class HeadlineRotationTest {
    private fun TestScope.tick(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test fun initialDelayAndFiveSecondCadenceNeverCatchUp() = runTest {
        val rotation = HeadlineRotation(backgroundScope, 3, 1)
        rotation.setEnabled(true); runCurrent()
        tick(2_999)
        assertEquals(0, rotation.position)
        tick(1)
        assertEquals(1, rotation.position)
        rotation.setEnabled(true) // equal recomposition does not postpone the next tick
        tick(5_000)
        assertEquals(2, rotation.position)
        rotation.setEnabled(false)
        tick(60_000)
        assertEquals(2, rotation.position)
        rotation.setEnabled(true); runCurrent()
        tick(2_999)
        assertEquals(2, rotation.position)
        tick(1)
        assertEquals(0, rotation.position)
    }

    @Test fun sparseWindowsStayStaticAndDisposalCancelsTicks() = runTest {
        for (count in 0..2) {
            val rotation = HeadlineRotation(backgroundScope, count, 2)
            rotation.setEnabled(true); runCurrent(); tick(30_000)
            assertEquals(0, rotation.position)
            rotation.setEnabled(false)
        }
        val rotation = HeadlineRotation(backgroundScope, 5, 2)
        rotation.setEnabled(true); runCurrent(); tick(5_000)
        assertEquals(1, rotation.position)
        rotation.setEnabled(false); tick(50_000)
        assertEquals(1, rotation.position)
        assertEquals(listOf(5, 1), headlineWindow(listOf("a","b","c","d","e"), 4, 2).map { it.position })
    }

    @Test fun staggeredStartKeepsTheFiveSecondCadence() = runTest {
        val trends = HeadlineRotation(backgroundScope, 5, 2)
        val issues = HeadlineRotation(backgroundScope, 3, 1, IssueHeadlineInitialDelayMillis)
        trends.setEnabled(true); issues.setEnabled(true); runCurrent()
        tick(3_000)
        assertEquals(1, trends.position)
        assertEquals(0, issues.position)
        tick(2_499)
        assertEquals(0, issues.position)
        tick(1)
        assertEquals(1, issues.position)
        tick(5_000)
        assertEquals(2, trends.position)
        assertEquals(2, issues.position)
        issues.setEnabled(false); tick(30_000)
        assertEquals(2, issues.position)
        issues.setEnabled(true); runCurrent(); tick(5_499)
        assertEquals(2, issues.position)
        tick(1)
        assertEquals(0, issues.position)
    }
}
