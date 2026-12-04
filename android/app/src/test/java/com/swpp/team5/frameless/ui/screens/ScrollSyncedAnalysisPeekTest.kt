package com.swpp.team5.frameless.ui.screens

import android.view.HapticFeedbackConstants
import com.swpp.team5.frameless.data.ComparisonArticleUi
import com.swpp.team5.frameless.data.ComparisonEvidenceUi
import com.swpp.team5.frameless.data.FindingUi
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.data.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

/** Oracles: specs/testing/scroll-synced-analysis-peek.spec.md. */
class ScrollSyncedAnalysisPeekTest {

    @Test
    fun annotationHapticRespectsPreferenceAndSupportedTick() {
        assertEquals(null, annotationHapticFeedbackConstant(26, enabled = true))
        assertEquals(
            HapticFeedbackConstants.VIRTUAL_KEY,
            annotationHapticFeedbackConstant(27, enabled = true)
        )
        assertEquals(
            HapticFeedbackConstants.VIRTUAL_KEY,
            annotationHapticFeedbackConstant(33, enabled = true)
        )
        for (sdk in listOf(34, 35, 37)) {
            assertEquals(HapticFeedbackConstants.VIRTUAL_KEY,
                annotationHapticFeedbackConstant(sdk, enabled = true))
        }
        for (sdk in listOf(26, 27, 33, 34, 37)) {
            assertNull(annotationHapticFeedbackConstant(sdk, enabled = false))
        }
    }

    @Test fun automaticSelectionAndFeedbackAreOneImmediateTransition() {
        val a = finding(emptyList()).copy(id = "a")
        val b = a.copy(id = "b")
        val c = a.copy(id = "c")
        var selected: FindingUi? = null
        val events = mutableListOf<String>()
        fun update(next: FindingUi?, enabled: Boolean = true) = applyAutomaticFinding(
            selected, next, enabled,
            select = { selected = it; events += "select:${it.id}" },
            vibrate = { events += "haptic:${selected?.id}" }
        )
        update(null)
        update(a) // Initial selection is silent.
        update(a) // Idle/repeated candidates are silent.
        update(b)
        update(c) // An immediate subsequent change is never throttled.
        update(b) // Reverse scrolling is another real transition.
        assertEquals(listOf("select:a", "select:b", "haptic:b", "select:c", "haptic:c",
            "select:b", "haptic:b"), events)
        events.clear()
        update(c, enabled = false)
        update(c) // Enabling feedback never replays a previous change.
        update(null)
        assertEquals(listOf("select:c"), events)
        assertEquals(c, selected)
    }
    @Test fun ordinaryTargetsKeepCentralSelectionAndGapRetention() {
        val markers = listOf(PeekMarkerPosition("first", 700f, 0), PeekMarkerPosition("last", 1900f, 1))
        val targets = buildPeekScrollTargets(markers, 1000f, 2000f, 20f)
        assertEquals(listOf(150f, 1350f), targets.map { it.scrollY })
        fun pick(y: Float) = selectScrollSyncedPeekCandidate(targets, y, 1000f, 2000f)
        assertEquals("first", pick(50f)) // inclusive window boundary
        assertEquals("first", pick(250f))
        assertNull(pick(250.1f))
        assertNull(pick(800f)) // no arbitrary change in a long unannotated gap
        val tie = buildPeekScrollTargets(listOf(PeekMarkerPosition("later", 800f, 1),
            PeekMarkerPosition("earlier", 700f, 0)), 1000f, 2000f, 20f)
        assertEquals("earlier", selectScrollSyncedPeekCandidate(tie, 200f, 1000f, 2000f))
        assertTrue(buildPeekScrollTargets(markers, 0f, 100f, 20f).isEmpty())
        assertTrue(buildPeekScrollTargets(listOf(PeekMarkerPosition("bad", Float.NaN, 0)), 100f, 100f, 20f).isEmpty())
        assertTrue(buildPeekScrollTargets(listOf(PeekMarkerPosition("reflowing-first", 1900f, 0),
            PeekMarkerPosition("reflowing-next", 40f, 1)), 1000f, 1000f, 20f).isEmpty())
    }

    @Test fun clusteredFindingsReceiveReachableOrderedTargets() {
        val cases = listOf(listOf(40f, 40f, 40f, 45f), listOf(1920f, 1950f, 1980f, 1980f),
            listOf(40f, 40f, 700f, 705f, 1980f, 1980f))
        for (centres in cases) {
            val markers = centres.mapIndexed { i, y -> PeekMarkerPosition("finding-$i", y, i) }
            val targets = buildPeekScrollTargets(markers.reversed(), 1000f, 1000f, 60f)
            assertEquals(markers.map { it.findingId }, targets.map { it.marker.findingId })
            assertTrue(targets.zipWithNext().all { (a, b) -> b.scrollY > a.scrollY })
            val visited = targets.map { target ->
                selectScrollSyncedPeekCandidate(targets, target.scrollY, 1000f, 1000f)
            }
            assertEquals(markers.map { it.findingId }, visited)
            assertEquals(visited.reversed(), targets.reversed().map {
                selectScrollSyncedPeekCandidate(targets, it.scrollY, 1000f, 1000f)
            })
        }
    }

    @Test fun targetsScaleWithDensityAndStayInsideVisibilityBounds() {
        val centres = listOf(35f, 35f, 35f, 70f, 300f, 1800f, 1980f, 1980f)
        val original = buildPeekScrollTargets(centres.mapIndexed { i, y -> PeekMarkerPosition("$i", y, i) },
            1000f, 1000f, 60f)
        for (scale in listOf(0.75f, 1f, 3f)) {
            val targets = buildPeekScrollTargets(centres.mapIndexed { i, y -> PeekMarkerPosition("$i", y * scale, i) },
                1000f * scale, 1000f * scale, 60f * scale)
            targets.zip(original).forEach { (target, base) ->
                assertEquals(base.scrollY * scale, target.scrollY, 0.02f)
                assertTrue(target.scrollY in 0f..(1000f * scale))
                assertTrue(target.marker.centerY in target.scrollY..(target.scrollY + 1000f * scale))
            }
        }
    }

    @Test fun shortAndNonScrollableArticlesHaveExplicitBoundaryBehavior() {
        val markers = (0..5).map { PeekMarkerPosition("$it", 50f, it) }
        val targets = buildPeekScrollTargets(markers, 100f, 10f, 20f)
        assertEquals(6, targets.size)
        assertTrue(targets.zipWithNext().all { (a, b) -> b.scrollY > a.scrollY })
        assertEquals("title", selectScrollSyncedPeekCandidate(targets, 0f, 100f, 10f, firstFindingId = "title"))
        assertEquals("5", selectScrollSyncedPeekCandidate(targets, 10f, 100f, 10f))
        assertTrue(buildPeekScrollTargets(markers, 100f, 0f, 20f).isEmpty())
        assertNull(selectScrollSyncedPeekCandidate(emptyList(), 0f, 100f, 0f))
    }

    @Test
    fun peekContentKeepsTwoPublisherDiverseExactMarkersAndCountsTheRest() {
        val finding = finding(listOf(
            page("a1", "a", "연합뉴스", "확대했다").let { page ->
                page.copy(evidence = listOf(page.evidence.single().copy(markerText = " ")) + page.evidence)
            },
            page("a2", "a", "연합뉴스", "늘렸다"),
            page("b", "b", "MBC", "넓히고 있다"),
            page("blank", "c", "KBS", " "),
            page("d", "d", "한겨레", "확장 중이다")
        ))

        assertEquals(
            AnalysisPeekContent(
                marker = "빠르게 확장했다",
                explanation = "확장 속도를 강조해요.",
                comparisons = listOf(
                    PeekComparisonExpression("연합뉴스", "확대했다"),
                    PeekComparisonExpression("MBC", "넓히고 있다")
                ),
                remainingPublisherCount = 1
            ),
            analysisPeekContent(finding)
        )
    }

    @Test
    fun sourceOnlyPeekHasNoComparisonRows() {
        assertEquals(emptyList<PeekComparisonExpression>(), analysisPeekContent(finding(emptyList())).comparisons)
        assertEquals(0, analysisPeekContent(finding(emptyList())).remainingPublisherCount)
    }

    private fun finding(comparisons: List<ComparisonArticleUi>) = FindingUi(
        id = "finding",
        categories = listOf("D"),
        scope = "BODY",
        sentenceRange = TextRange(0, 10),
        sentenceText = "빠르게 확장했다",
        markerRange = TextRange(0, 9),
        markerText = "빠르게 확장했다",
        explanation = "확장 속도를 강조해요.",
        comparisonOverview = "표현을 다르게 사용해요.",
        comparisons = comparisons
    )

    private fun page(
        articleId: String,
        publisherCode: String,
        publisherName: String,
        marker: String
    ) = ComparisonArticleUi(
        articleId = articleId,
        publisher = PublisherItem(publisherCode, publisherName, null),
        title = "기사",
        publishedAt = "2026-11-21T10:00:00+09:00",
        originalUrl = "https://example.com/$articleId",
        body = "기사 본문",
        evidence = listOf(ComparisonEvidenceUi(
            scope = "BODY",
            sentenceRange = TextRange(0, 5),
            sentenceText = "기사 본문",
            markerRange = TextRange(0, marker.length.coerceAtMost(5)),
            markerText = marker,
            owner = "REPORTER",
            speakerLabel = null,
            summary = ""
        ))
    )
}

