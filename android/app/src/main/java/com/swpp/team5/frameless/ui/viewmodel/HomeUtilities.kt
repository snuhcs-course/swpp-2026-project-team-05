package com.swpp.team5.frameless.ui.viewmodel

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class HomeUtilityState<T>(val page: T? = null, val loading: Boolean = false, val failed: Boolean = false)

/** One public resource; no account state or background polling. */
internal class HomeUtility<T>(
    private val fetch: suspend () -> T,
    private val scope: CoroutineScope,
    private val freshForMillis: Long,
    private val clock: () -> Long = SystemClock::elapsedRealtime
) {
    var state by mutableStateOf(HomeUtilityState<T>())
        private set
    private var attemptedAt: Long? = null
    private var job: Job? = null

    fun load(force: Boolean = false) {
        if (job?.isActive == true) return
        val freshFor = if (state.failed) 60_000 else freshForMillis
        if (!force && attemptedAt?.let { clock() - it < freshFor } == true) return
        attemptedAt = clock()
        state = state.copy(loading = true)
        job = scope.launch {
            try {
                state = HomeUtilityState(page = fetch())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                state = state.copy(loading = false, failed = true)
            }
        }
    }
}
