package com.swpp.team5.frameless.ui.screens

import android.view.HapticFeedbackConstants
import com.swpp.team5.frameless.data.ComparisonArticleUi
import com.swpp.team5.frameless.data.FindingUi
import kotlin.math.abs

internal const val PeekAnchorFraction = 0.55f
internal const val MaxPeekComparisonPublishers = 2

/** Standard click: Samsung maps the segment/context/clock ticks to the same soft pattern. */
internal fun annotationHapticFeedbackConstant(sdkInt: Int, enabled: Boolean): Int? = when {
    !enabled -> null
    sdkInt >= 27 -> HapticFeedbackConstants.VIRTUAL_KEY
    else -> null
}

/** Selection and its feedback share one path for drag, release and fling frames. */
internal fun applyAutomaticFinding(
    current: FindingUi?, candidate: FindingUi?, hapticsEnabled: Boolean,
    select: (FindingUi) -> Unit, vibrate: () -> Unit
) {
    if (candidate == null || current?.id == candidate.id) return
    select(candidate)
    if (current != null && hapticsEnabled) vibrate()
}

/** Stable first-fragment centre in unscrolled Reader content coordinates. */
internal data class PeekMarkerPosition(val findingId: String, val centerY: Float, val readingOrder: Int)
internal data class PeekScrollTarget(val marker: PeekMarkerPosition, val scrollY: Float)

/**
 * Reserve ordered, reachable scroll positions without adding any article space.
 * Normal positions remain centred; only collisions/edges displace them. A
 * bounded forward/backward pass packs clusters inside their visibility bounds.
 */
internal fun buildPeekScrollTargets(
    markers: List<PeekMarkerPosition>, viewportHeight: Float, maxScroll: Float, stepPx: Float
): List<PeekScrollTarget> {
    if (!viewportHeight.isFinite() || viewportHeight <= 0f ||
        !maxScroll.isFinite() || maxScroll <= 0f) return emptyList()
    val ordered = markers.filter { it.centerY.isFinite() && it.centerY in 0f..(maxScroll + viewportHeight) }
        .sortedBy { it.readingOrder }.distinctBy { it.findingId }
    if (ordered.isEmpty()) return emptyList()
    val low = ordered.map { (it.centerY - viewportHeight).coerceAtLeast(0f) }
    val high = ordered.map { it.centerY.coerceAtMost(maxScroll) }
    fun fits(gap: Float): Boolean {
        var previous = -gap
        for (i in ordered.indices) {
            previous = maxOf(low[i], previous + gap)
            if (previous > high[i]) return false
        }
        return true
    }
    // A transient, incomplete reflow must not manufacture impossible targets.
    if (!fits(0f)) return emptyList()
    var gap = stepPx.takeIf { it.isFinite() && it > 0f } ?: 0f
    if (!fits(gap)) {
        var start = 0f
        var end = gap
        repeat(20) {
            val middle = (start + end) / 2f
            if (fits(middle)) start = middle else end = middle
        }
        gap = start * 0.9999f // retain room for float rounding at a packed boundary
    }
    val latest = high.toMutableList()
    for (i in ordered.lastIndex - 1 downTo 0) latest[i] = minOf(latest[i], latest[i + 1] - gap)
    var previous = -gap
    return ordered.mapIndexed { index, marker ->
        val earliest = maxOf(low[index], previous + gap)
        val preferred = marker.centerY - viewportHeight * PeekAnchorFraction
        val target = preferred.coerceIn(earliest.coerceAtMost(latest[index]), latest[index])
        previous = target
        PeekScrollTarget(marker, target)
    }
}

/** One exact expression used by another publisher. */
internal data class PeekComparisonExpression(
    val publisher: String,
    val marker: String
)

/** Small presentation model; no reviewed text is generated or rewritten here. */
internal data class AnalysisPeekContent(
    val marker: String,
    val explanation: String,
    val comparisons: List<PeekComparisonExpression>,
    val remainingPublisherCount: Int
)

/** Gaps retain the current dock; fast jumps never queue stale intermediate findings. */
internal fun selectScrollSyncedPeekCandidate(
    targets: List<PeekScrollTarget>, scrollY: Float, viewportHeight: Float, maxScroll: Float,
    firstFindingId: String? = null
): String? {
    if (viewportHeight <= 0f || maxScroll <= 0f) return null
    if (scrollY <= 0f) return firstFindingId ?: targets.firstOrNull()?.marker?.findingId
    val visible = targets.filter { it.marker.centerY in scrollY..(scrollY + viewportHeight) }
    if (scrollY >= maxScroll) return visible.maxByOrNull { it.marker.readingOrder }?.marker?.findingId
    return visible.filter { abs(it.scrollY - scrollY) <= viewportHeight * 0.1f }
        .minWithOrNull(compareBy<PeekScrollTarget>({ abs(it.scrollY - scrollY) }, { it.marker.readingOrder }))
        ?.marker?.findingId
}

/** The dock uses the first non-blank stored expression from each compared article. */
internal fun firstEvidenceMarker(page: ComparisonArticleUi): String? =
    page.evidence.firstOrNull { it.markerText.isNotBlank() }?.markerText

internal fun analysisPeekContent(finding: FindingUi): AnalysisPeekContent {
    val publisherRows = finding.comparisons.asSequence()
        .mapNotNull { page ->
            val marker = firstEvidenceMarker(page)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            page.publisher.code to PeekComparisonExpression(page.publisher.name, marker)
        }
        .distinctBy { it.first }
        .map { it.second }
        .toList()
    return AnalysisPeekContent(
        marker = finding.markerText,
        explanation = finding.explanation,
        comparisons = publisherRows.take(MaxPeekComparisonPublishers),
        remainingPublisherCount = (publisherRows.size - MaxPeekComparisonPublishers).coerceAtLeast(0)
    )
}

