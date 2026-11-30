package com.swpp.team5.frameless.ui.components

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
import java.util.concurrent.TimeUnit.MILLISECONDS

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@LooperMode(LooperMode.Mode.PAUSED)
class HeadlineRotationTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val loop get() = shadowOf(Looper.getMainLooper())
    @After fun close() { scope.cancel(); loop.idle() }

    @Test fun fiveSecondCadencePausesAndNeverCatchesUp() {
        val rotation = HeadlineRotation(scope, 3, 1)
        rotation.setEnabled(true); loop.idle()
        loop.idleFor(4_999, MILLISECONDS)
        assertEquals(0, rotation.position)
        loop.idleFor(1, MILLISECONDS)
        assertEquals(1, rotation.position)
        rotation.setEnabled(true) // equal recomposition does not postpone the next tick
        loop.idleFor(5_000, MILLISECONDS)
        assertEquals(2, rotation.position)
        rotation.setEnabled(false)
        loop.idleFor(60_000, MILLISECONDS)
        assertEquals(2, rotation.position)
        rotation.setEnabled(true); loop.idle()
        loop.idleFor(4_999, MILLISECONDS)
        assertEquals(2, rotation.position)
        loop.idleFor(1, MILLISECONDS)
        assertEquals(0, rotation.position)
    }

    @Test fun sparseWindowsStayStaticAndDisposalCancelsTicks() {
        for (count in 0..2) {
            val rotation = HeadlineRotation(scope, count, 2)
            rotation.setEnabled(true); loop.idleFor(30_000, MILLISECONDS)
            assertEquals(0, rotation.position)
            rotation.setEnabled(false)
        }
        val rotation = HeadlineRotation(scope, 5, 2)
        rotation.setEnabled(true); loop.idleFor(5_000, MILLISECONDS)
        assertEquals(1, rotation.position)
        rotation.setEnabled(false); loop.idleFor(50_000, MILLISECONDS)
        assertEquals(1, rotation.position)
        assertEquals(listOf(5, 1), headlineWindow(listOf("a","b","c","d","e"), 4, 2).map { it.position })
    }
}
