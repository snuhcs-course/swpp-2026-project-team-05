package com.swpp.team5.frameless.ui.components

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val HeadlineDwellMillis = 5_000L
internal const val HeadlineInitialDelayMillis = 3_000L
internal const val IssueHeadlineInitialDelayMillis = 5_500L
internal const val HeadlineStepMillis = 360
internal val HeadlineRollingEasing = CubicBezierEasing(0.22f, 0f, 0.24f, 1f)
internal enum class HeadlineMotion { Vertical, Horizontal }

/** One sleeping UI timer; stopping never accumulates missed steps. */
internal class HeadlineRotation(
    private val scope: CoroutineScope,
    private val itemCount: Int,
    private val visibleRows: Int,
    private val initialDelayMillis: Long = HeadlineInitialDelayMillis
) {
    var position by mutableIntStateOf(0)
        private set
    private var enabled = false
    private var job: Job? = null

    fun setEnabled(value: Boolean) {
        if (enabled == value) return
        enabled = value
        job?.cancel()
        job = null
        if (!value || itemCount <= visibleRows) return
        job = scope.launch {
            var waitMillis = initialDelayMillis
            while (isActive) {
                delay(waitMillis)
                position = (position + 1) % itemCount
                waitMillis = HeadlineDwellMillis
            }
        }
    }
}

internal data class PositionedHeadline<T>(val position: Int, val item: T)
internal fun <T> headlineWindow(items: List<T>, start: Int, rows: Int): List<PositionedHeadline<T>> =
    if (items.isEmpty()) emptyList() else (0 until minOf(rows, items.size)).map { offset ->
        val index = (start.coerceAtLeast(0) + offset) % items.size
        PositionedHeadline(index + 1, items[index])
    }

@Composable
internal fun <T> RotatingHeadlines(
    items: List<T>, rows: Int, enabled: Boolean, animate: Boolean,
    modifier: Modifier = Modifier, rowHeight: Dp = 40.dp,
    initialDelayMillis: Long = HeadlineInitialDelayMillis,
    motion: HeadlineMotion = HeadlineMotion.Vertical, content: @Composable (T, Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val rotation = remember(items, rows, initialDelayMillis) { HeadlineRotation(scope, items.size, rows, initialDelayMillis) }
    DisposableEffect(rotation, enabled) {
        rotation.setEnabled(enabled)
        onDispose { rotation.setEnabled(false) }
    }
    HeadlineWindow(items, rotation.position, rows, animate, modifier, rowHeight, motion, content)
}

/** Clip both frames and bind each frame's clicks to its own immutable content. */
@Composable
internal fun <T> HeadlineWindow(
    items: List<T>, start: Int, rows: Int, animate: Boolean,
    modifier: Modifier = Modifier, rowHeight: Dp = 40.dp,
    motion: HeadlineMotion = HeadlineMotion.Vertical, content: @Composable (T, Int) -> Unit
) {
    val window = headlineWindow(items, start, rows)
    if (window.isEmpty()) return
    val density = LocalDensity.current
    AnimatedContent(window,
        modifier.fillMaxWidth().height(rowHeight * window.size).clipToBounds(),
        transitionSpec = {
            if (animate && motion == HeadlineMotion.Horizontal) {
                (slideInHorizontally(tween(300, delayMillis = 60, easing = HeadlineRollingEasing)) {
                    with(density) { 8.dp.roundToPx() }
                } + fadeIn(tween(220, delayMillis = 120, easing = HeadlineRollingEasing))) togetherWith
                    (slideOutHorizontally(tween(180, easing = HeadlineRollingEasing)) {
                        with(density) { -6.dp.roundToPx() }
                    } + fadeOut(tween(140, easing = HeadlineRollingEasing)))
            } else if (animate) {
                (slideInVertically(tween(HeadlineStepMillis, easing = HeadlineRollingEasing)) { it / window.size } +
                    fadeIn(tween(HeadlineStepMillis, easing = HeadlineRollingEasing))) togetherWith
                    (slideOutVertically(tween(HeadlineStepMillis, easing = HeadlineRollingEasing)) { -it / window.size } +
                        fadeOut(tween(HeadlineStepMillis, easing = HeadlineRollingEasing)))
            } else fadeIn(snap()) togetherWith fadeOut(snap())
        }, label = "home-headline-roll") { shown ->
        Column { shown.forEach { content(it.item, it.position) } }
    }
}

/** Observe only while Home is composed; system/accessibility changes pause motion. */
@Composable
internal fun rememberHeadlineMotionAllowed(): Boolean {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var focused by remember(view) { mutableStateOf(view.hasWindowFocus()) }
    var exploring by remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    var animations by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(context, view, lifecycle, manager) {
        val life = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            animations = ValueAnimator.areAnimatorsEnabled()
        }
        val focus = ViewTreeObserver.OnWindowFocusChangeListener { focused = it }
        val accessibility = AccessibilityManager.TouchExplorationStateChangeListener { exploring = it }
        val settings = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { animations = ValueAnimator.areAnimatorsEnabled() }
        }
        lifecycle.addObserver(life)
        view.viewTreeObserver.addOnWindowFocusChangeListener(focus)
        resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        focused = view.hasWindowFocus()
        manager?.addTouchExplorationStateChangeListener(accessibility)
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, settings)
        onDispose {
            lifecycle.removeObserver(life)
            if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
            manager?.removeTouchExplorationStateChangeListener(accessibility)
            context.contentResolver.unregisterContentObserver(settings)
        }
    }
    return resumed && focused && animations && !exploring
}

/** Observe the gesture without consuming it, including child clicks/pull refresh. */
internal fun Modifier.trackHeadlineTouch(onChanged: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onChanged(true)
        try {
            do { val event = awaitPointerEvent(PointerEventPass.Final) }
            while (event.changes.any { it.pressed })
        } finally { onChanged(false) }
    }
}
