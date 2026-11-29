package com.swpp.team5.frameless.ui.viewmodel

import android.os.Looper
import kotlinx.coroutines.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@LooperMode(LooperMode.Mode.PAUSED)
class HomeUtilityTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val loop get() = shadowOf(Looper.getMainLooper())
    @After fun stop() { scope.cancel(); loop.idle() }

    @Test fun requestsCoalesceAndEachUtilityHonorsItsFreshnessAndManualRefresh() {
        for (freshness in listOf(300_000L, 900_000L)) {
            var now = 0L
            var calls = 0
            val gate = CompletableDeferred<String>()
            val utility = HomeUtility({ calls++; gate.await() }, scope, freshness, { now })
            utility.load(); loop.idle(); utility.load(force = true); loop.idle()
            assertEquals(1, calls)
            assertTrue(utility.state.loading)
            gate.complete("actual value"); loop.idle()
            now = freshness - 1
            utility.load(); loop.idle(); assertEquals(1, calls)
            now = freshness
            utility.load(); loop.idle(); assertEquals(2, calls)
            utility.load(force = true); loop.idle(); assertEquals(3, calls)
            assertEquals("actual value", utility.state.page)
        }
    }

    @Test fun failuresKeepLastSuccessAndBackOffWithoutInventingColdValues() {
        var now = 0L
        var calls = 0
        var fail = true
        val utility = HomeUtility({ calls++; if (fail) error("fixture") else "actual" }, scope, 300_000, { now })
        utility.load(); loop.idle()
        assertNull(utility.state.page); assertTrue(utility.state.failed)
        now = 59_999; utility.load(); loop.idle(); assertEquals(1, calls)
        fail = false
        now = 60_000; utility.load(); loop.idle(); assertEquals("actual", utility.state.page)
        fail = true
        utility.load(force = true); loop.idle()
        assertEquals("actual", utility.state.page); assertTrue(utility.state.failed)
        assertFalse(utility.state.loading)
    }
}
