package com.swpp.team5.frameless.ui.screens

import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import com.swpp.team5.frameless.ui.components.ReaderArticleImage
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.swpp.team5.frameless.R
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.swpp.team5.frameless.ui.theme.NewsLineBreak
import com.swpp.team5.frameless.ui.theme.NewsTextLocales
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.data.ArticleAnalysisUi
import com.swpp.team5.frameless.data.ArticleDetail
import com.swpp.team5.frameless.data.ReaderTextAnchor
import com.swpp.team5.frameless.data.ComparisonArticleUi
import com.swpp.team5.frameless.data.ComparisonEvidenceUi
import com.swpp.team5.frameless.data.EconomicLensUi
import com.swpp.team5.frameless.data.ViewCardUi
import androidx.compose.ui.draw.clip
import com.swpp.team5.frameless.data.EconomicPositionUi
import com.swpp.team5.frameless.data.EconomicViewUi
import com.swpp.team5.frameless.data.FindingUi
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.data.StoredAnalysisState
import com.swpp.team5.frameless.telemetry.TelemetryEvent
import com.swpp.team5.frameless.ui.theme.Caption
import com.swpp.team5.frameless.ui.components.ArticleBookmarkIcon
import com.swpp.team5.frameless.ui.components.BackSwipePreview
import com.swpp.team5.frameless.ui.components.edgeSwipeBack
import com.swpp.team5.frameless.ui.components.CoachMarkOverlay
import com.swpp.team5.frameless.ui.components.readerScrollbar
import com.swpp.team5.frameless.ui.theme.Fl
import com.swpp.team5.frameless.ui.theme.OutlinedPill
import com.swpp.team5.frameless.ui.theme.TagPill
import com.swpp.team5.frameless.ui.viewmodel.ArticleReaderState
import com.swpp.team5.frameless.ui.viewmodel.ReaderCoachStep
import com.swpp.team5.frameless.ui.viewmodel.ReaderFocus
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val NewsMarker = Color(0xFFE9E1F5)
private val NewsTargetMarker = Color(0xFFE5D0F2)
private val ComparisonContextMarker = Color(0xFFE8E2F0)
private val AnalysisAnnotationDockHeight = 118.dp

private data class ReaderHighlightColors(
    val finding: Color,
    val selected: Color,
    val context: Color,
    val economic: Color
)

@Composable
private fun readerHighlightColors(): ReaderHighlightColors = if (Fl.IsDark) {
    ReaderHighlightColors(Fl.TintDiff, Color(0xFF634874), Color(0xFF37303F), Fl.TintSame)
} else {
    ReaderHighlightColors(NewsMarker, NewsTargetMarker, ComparisonContextMarker, EconomicPhraseMarker)
}

/** 첫 기사 코치마크 연결. 기본값은 코치마크 없이 동작한다. */
internal data class ReaderCoachUi(
    val step: ReaderCoachStep? = null,
    val onEligible: () -> Unit = {},
    val onFindingOpened: () -> Unit = {},
    val onAnnotationNext: (hasComparisons: Boolean) -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onFinish: () -> Unit = {}
)

@Composable
internal fun NewsReaderScreen(
    state: ArticleReaderState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onAnalysisEnabled: (Boolean) -> Unit,
    onToggleSaved: (String, Boolean) -> Unit,
    savedPending: Boolean,
    saveError: String?,
    onOpenComparisonArticle: (ComparisonArticleUi, Int, String?) -> Unit = { _, _, _ -> },
    onOpenRelatedArticle: (String, Int, String?) -> Unit = { _, _, _ -> },
    coach: ReaderCoachUi = ReaderCoachUi(),
    reactionState: com.swpp.team5.frameless.ui.viewmodel.ArticleReactionState? = null,
    onReaction: (com.swpp.team5.frameless.data.ReactionKind) -> Unit = {},
    onReactionRetry: () -> Unit = {},
    onComparisonShown: (Int) -> Unit = {},
    onReaderEvent: (String, Map<String, Any>) -> Unit = { _, _ -> },
    onReadingAnchor: (ReaderTextAnchor?) -> Unit = {},
    onPerspectiveExpandedChange: (Boolean) -> Unit = {},
    scrollHapticsEnabled: Boolean = true,
    onScrollHaptic: ((Int) -> Unit)? = null,
    backSwipePreview: BackSwipePreview? = null,
    navigationEnabled: Boolean = true
) {
    val detailOpen = remember(state.articleId) { mutableStateOf(false) }
    val contentReady = !state.isArticleLoading && state.articleError == null && state.article != null
    val coachActive = contentReady && coach.step != null
    val canSwipeBack = navigationEnabled && !detailOpen.value && !coachActive
    BackHandler(
        enabled = navigationEnabled && !detailOpen.value && (backSwipePreview == null || coachActive),
        onBack = onBack
    )
    BackHandler(enabled = navigationEnabled && coachActive && coach.step != ReaderCoachStep.COMPARISON) {
        coach.onFinish()
    }
    Box(Modifier.fillMaxSize().edgeSwipeBack(canSwipeBack, backSwipePreview, onBack)) {
        when {
            state.isArticleLoading -> ReaderLoading(onBack)
            state.articleError != null || state.article == null ->
                ReaderError(state.articleError ?: "기사를 불러오지 못했어요.", onBack, onRetry)
            else -> NewsReaderContent(state.article, state.analysis, state.analysisEnabled,
                state.isAnalysisLoading, state.analysisError, state.isOffline, onBack, onAnalysisEnabled,
                onToggleSaved, savedPending, saveError, state.comparisonFocus,
                state.initialScrollOffset, state.initialSelectedFindingId,
                state.isPerspectiveExpanded, onPerspectiveExpandedChange,
                onOpenComparisonArticle, onOpenRelatedArticle, coach, reactionState, onReaction, onReactionRetry,
                onComparisonShown, onReaderEvent, state.readingAnchor, onReadingAnchor,
                scrollHapticsEnabled, onScrollHaptic, detailOpen)
        }
    }
}

@Composable
private fun NewsReaderContent(
    article: ArticleDetail,
    analysis: ArticleAnalysisUi?,
    analysisEnabled: Boolean,
    analysisLoading: Boolean,
    analysisError: String?,
    isOffline: Boolean,
    onBack: () -> Unit,
    onAnalysisEnabled: (Boolean) -> Unit,
    onToggleSaved: (String, Boolean) -> Unit,
    savedPending: Boolean,
    saveError: String?,
    comparisonFocus: ReaderFocus?,
    initialScrollOffset: Int,
    initialSelectedFindingId: String?,
    isPerspectiveExpanded: Boolean,
    onPerspectiveExpandedChange: (Boolean) -> Unit,
    onOpenComparisonArticle: (ComparisonArticleUi, Int, String?) -> Unit,
    onOpenRelatedArticle: (String, Int, String?) -> Unit,
    coach: ReaderCoachUi,
    reactionState: com.swpp.team5.frameless.ui.viewmodel.ArticleReactionState?,
    onReaction: (com.swpp.team5.frameless.data.ReactionKind) -> Unit,
    onReactionRetry: () -> Unit,
    onComparisonShown: (Int) -> Unit,
    onReaderEvent: (String, Map<String, Any>) -> Unit,
    initialReadingAnchor: ReaderTextAnchor?,
    onReadingAnchor: (ReaderTextAnchor?) -> Unit,
    scrollHapticsEnabled: Boolean,
    onScrollHaptic: ((Int) -> Unit)?,
    detailOpenState: MutableState<Boolean>
) {
    val displayableFindings = remember(analysis) {
        analysis?.findings.orEmpty().nonOverlappingByScope()
    }
    val visibleFindings = remember(displayableFindings, analysisEnabled) {
        if (analysisEnabled) displayableFindings else emptyList()
    }
    val titleFindings = visibleFindings.filter { it.scope == "TITLE" }
    val bodyFindings = visibleFindings.filter { it.scope == "BODY" }
    val titleFocus = comparisonFocus?.takeIf { it.scope == "TITLE" }
    val bodyFocus = comparisonFocus?.takeIf { it.scope == "BODY" }
    // Every category shows the view card when it has one; an economy article without one keeps the economic lens.
    val viewCard = analysis?.viewCard
    val economic = if (viewCard == null) analysis?.economic else null
    val economicViews = if (analysisEnabled) economic?.views.orEmpty() else emptyList()
    var selected by remember(article.id, initialSelectedFindingId) { mutableStateOf<FindingUi?>(null) }
    var initialSelectionApplied by remember(article.id, initialSelectedFindingId) {
        mutableStateOf(false)
    }
    var detailOpen by detailOpenState
    // Keep the scroll range stable when a populated dock is hidden.
    val reserveHiddenAnnotationDockSpace = displayableFindings.isNotEmpty() && selected == null
    // Telemetry (specs/features/telemetry.md): one event each time the comparison sheet opens for a finding.
    LaunchedEffect(detailOpen, selected?.id) {
        if (detailOpen) selected?.let { onComparisonShown(it.comparisons.size) }
    }
    // One event when an economy article's lens card is shown, with the article's stance (or NONE).
    LaunchedEffect(article.id, economic != null) {
        if (economic != null) {
            onReaderEvent(TelemetryEvent.ECONOMIC_CARD_VIEW, mapOf("stance" to (economic.position?.stance ?: "NONE")))
        }
    }
    val readerInk = Fl.Ink
    val highlightColors = readerHighlightColors()
    val titleText = remember(article.title, titleFindings, titleFocus, economicViews, selected?.id, readerInk, highlightColors) {
        annotatedReaderText(
            article.title, titleFindings, titleFocus,
            economicViews.filter { it.scope == "TITLE" }, selected?.takeIf { it.scope == "TITLE" }?.id,
            readerInk, highlightColors
        )
    }
    val bodyText = remember(article.body, bodyFindings, bodyFocus, economicViews, selected?.id, readerInk, highlightColors) {
        annotatedReaderText(
            article.body, bodyFindings, bodyFocus,
            economicViews.filter { it.scope == "BODY" }, selected?.takeIf { it.scope == "BODY" }?.id,
            readerInk, highlightColors
        )
    }
    val textSizeUi = com.swpp.team5.frameless.ui.components.LocalReaderTextSize.current
    val textSize = textSizeUi.size
    val density = LocalDensity.current
    val bodyContentPadding = 22.dp
    val bodyContentInset = with(density) { bodyContentPadding.toPx() }
    val readerView = LocalView.current
    val readerHaptics = remember(readerView) { ReaderHaptics(readerView) }
    val scroll = remember(article.id, article.contentHash) { ScrollState(initialScrollOffset) }
    val bodyBlocks = remember(article.body, article.images, article.bodyFormatting) { readerBodyBlocks(article.body, article.images, article.bodyFormatting) }
    val blockGeometry = remember(article.id, article.contentHash) { mutableStateMapOf<Int, ReaderTextGeometry>() }
    val bodyGeometry = ReaderBodyGeometry(blockGeometry.values.toList())
    val geometrySnapshot = blockGeometry.toMap()
    val markerFragments = remember(geometrySnapshot, bodyFindings) {
        bodyFindings.map { finding -> finding to bodyGeometry.fragments(finding.markerRange) }
    }
    val initialAnchor = remember(article.id, article.contentHash) { initialReadingAnchor?.takeIf { it.contentHash == article.contentHash } }
    var restoreAnchor by remember(article.id, article.contentHash) { mutableStateOf(initialAnchor) }
    var geometryRestoring by remember(article.id, article.contentHash) { mutableStateOf(false) }
    var previousImages by remember(article.id, article.contentHash) { mutableStateOf(article.images) }
    if (previousImages != article.images) {
        if (restoreAnchor == null) restoreAnchor = bodyGeometry.capture(article.contentHash, scroll.value, bodyContentInset)
        geometryRestoring = restoreAnchor != null
        previousImages = article.images
        blockGeometry.clear()
    }
    val anchorCallback by rememberUpdatedState(onReadingAnchor)
    var comparisonFocusApplied by remember(article.id, comparisonFocus) { mutableStateOf(initialAnchor != null) }
    var titleLayout by remember(article.id) { mutableStateOf<TextLayoutResult?>(null) }
    var titleContentOrigin by remember(article.id) { mutableStateOf(Offset.Zero) }
    var titleRootOffset by remember(article.id) { mutableStateOf(Offset.Zero) }
    var annotationDockBounds by remember(article.id) { mutableStateOf<Rect?>(null) }
    var readerViewportBounds by remember(article.id) { mutableStateOf<Rect?>(null) }
    var readerRootTopPx by remember(article.id) { mutableFloatStateOf(0f) }
    var userScrollArmed by remember(article.id) { mutableStateOf(false) }
    var previousTextSize by remember(article.id, article.contentHash) { mutableStateOf(textSize) }
    var previousFontScale by remember(article.id, article.contentHash) { mutableFloatStateOf(density.fontScale) }
    if (previousTextSize != textSize || previousFontScale != density.fontScale) {
        // Capture old glyph geometry before reflow; never normalize or mutate source text.
        if (restoreAnchor == null && scroll.value > 0 &&
            blockGeometry.values.any { it.origin.y <= scroll.value + bodyContentInset }) {
            restoreAnchor = bodyGeometry.capture(article.contentHash, scroll.value, bodyContentInset)
        }
        geometryRestoring = restoreAnchor != null
        userScrollArmed = false
        blockGeometry.clear()
        titleLayout = null
        previousTextSize = textSize
        previousFontScale = density.fontScale
    }

    val coachFinding = titleFindings.firstOrNull() ?: bodyFindings.firstOrNull()
    var annotationFeedback by remember(article.id) { mutableStateOf(0) }
    fun selectFinding(finding: FindingUi, openComparison: Boolean) {
        userScrollArmed = false
        selected = finding
        annotationFeedback++
        detailOpen = openComparison && analysisPeekContent(finding).comparisons.isNotEmpty()
        coach.onFindingOpened()
        if (detailOpen) coach.onAnnotationNext(true)
    }
    val openFinding: (FindingUi) -> Unit = { selectFinding(it, openComparison = true) }
    val onReaderUserScroll = rememberUpdatedState {
        userScrollArmed = true
    }
    val readerScrollConnection = remember(article.id) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    onReaderUserScroll.value()
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput &&
                    (consumed.y != 0f || available.y != 0f)) {
                    onReaderUserScroll.value()
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(article.id, analysisEnabled, visibleFindings) {
        val visibleIds = visibleFindings.mapTo(mutableSetOf()) { it.id }
        selected = when {
            !analysisEnabled || visibleFindings.isEmpty() -> null
            !initialSelectionApplied -> visibleFindings.firstOrNull {
                it.id == initialSelectedFindingId
            } ?: titleFindings.firstOrNull() ?: bodyFindings.firstOrNull()
            selected?.id !in visibleIds -> titleFindings.firstOrNull() ?: bodyFindings.firstOrNull()
            else -> selected
        }
        if (analysisEnabled && visibleFindings.isNotEmpty()) initialSelectionApplied = true
    }

    LaunchedEffect(coachFinding?.id, comparisonFocus) {
        if (coachFinding != null && comparisonFocus == null) coach.onEligible()
    }
    LaunchedEffect(coach.step, coachFinding?.id) {
        if (coach.step == ReaderCoachStep.TAP_FINDING && coachFinding == null) coach.onFinish()
    }
    LaunchedEffect(geometrySnapshot, restoreAnchor) {
        val anchor = restoreAnchor ?: return@LaunchedEffect
        val expected = bodyBlocks.count { it is ReaderBodyBlock.Text && it.hasVisibleText }
        if (blockGeometry.size < expected) return@LaunchedEffect
        awaitFrame()
        val target = ReaderBodyGeometry(blockGeometry.values.toList()).restore(anchor, article.contentHash)
        if (target != null) {
            geometryRestoring = true
            scroll.dispatchRawDelta(target.coerceIn(0f, scroll.maxValue.toFloat()) - scroll.value)
            awaitFrame()
        }
        restoreAnchor = null
        geometryRestoring = false
    }
    LaunchedEffect(scroll.value, geometrySnapshot, restoreAnchor) {
        if (restoreAnchor == null && !geometryRestoring) anchorCallback(bodyGeometry.capture(article.contentHash, scroll.value, bodyContentInset))
    }
    LaunchedEffect(coach.step, coachFinding?.id, geometrySnapshot, scroll.maxValue) {
        val finding = coachFinding
        if (coach.step != ReaderCoachStep.TAP_FINDING || finding == null ||
            scroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        if (finding.scope == "TITLE") {
            scroll.animateScrollTo(0)
            return@LaunchedEffect
        }
        val markerTop = bodyGeometry.yForOffset(finding.markerRange.start) ?: return@LaunchedEffect
        scroll.animateScrollTo((markerTop - with(density) { 160.dp.toPx() }).roundToInt().coerceIn(0, scroll.maxValue))
    }
    LaunchedEffect(bodyFocus, geometrySnapshot, scroll.maxValue) {
        if (comparisonFocusApplied || bodyFocus == null ||
            !bodyFocus.markerRange.isWithin(article.body) || scroll.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        val markerTop = bodyGeometry.yForOffset(bodyFocus.markerRange.start) ?: return@LaunchedEffect
        awaitFrame()
        scroll.scrollTo((markerTop - with(density) { 96.dp.toPx() }).roundToInt().coerceIn(0, scroll.maxValue))
        comparisonFocusApplied = true
    }

    val orderedAutomaticFindings = titleFindings.sortedBy { it.markerRange.start } +
        bodyFindings.sortedBy { it.markerRange.start }
    val automaticMarkers = remember(geometrySnapshot, titleLayout, titleContentOrigin, orderedAutomaticFindings) {
        orderedAutomaticFindings.mapIndexedNotNull { index, finding ->
            val fragments = if (finding.scope == "TITLE") titleLayout?.let {
                ReaderTextGeometry(0, article.title.length, it, titleContentOrigin).fragments(finding.markerRange)
            }.orEmpty() else bodyGeometry.fragments(finding.markerRange)
            fragments.firstOrNull()?.let { PeekMarkerPosition(finding.id, it.bounds.center.y, index) }
        }
    }
    val viewportHeight = readerViewportBounds?.height ?: 0f
    val automaticTargets = remember(automaticMarkers, viewportHeight, scroll.maxValue, density) {
        if (scroll.maxValue == Int.MAX_VALUE) emptyList() else buildPeekScrollTargets(
            automaticMarkers, viewportHeight, scroll.maxValue.toFloat(), with(density) { 20.dp.toPx() })
    }
    LaunchedEffect(article.id, userScrollArmed, analysisEnabled, scroll.value,
        scroll.isScrollInProgress, automaticTargets) {
        if (!geometryRestoring && restoreAnchor == null && userScrollArmed && analysisEnabled &&
            !detailOpen && coach.step == null) {
            val candidateId = selectScrollSyncedPeekCandidate(
                automaticTargets, scroll.value.toFloat(), viewportHeight, scroll.maxValue.toFloat(),
                firstFindingId = orderedAutomaticFindings.firstOrNull()?.id
            )
            val candidate = visibleFindings.firstOrNull { it.id == candidateId }
            applyAutomaticFinding(selected, candidate, scrollHapticsEnabled,
                select = { selected = it },
                vibrate = {
                    annotationHapticFeedbackConstant(Build.VERSION.SDK_INT, enabled = true)?.let { constant ->
                        if (onScrollHaptic != null) onScrollHaptic(constant)
                        else readerHaptics.perform()
                    }
                })
        }
        // Process the final scroll position before disarming. A separate idle
        // effect could run first and discard this frame after finger release.
        if (!scroll.isScrollInProgress) userScrollArmed = false
    }

    LaunchedEffect(analysisEnabled) {
        if (!analysisEnabled) {
            selected = null
            detailOpen = false
            userScrollArmed = false
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Fl.Card)
            .testTag("reader-screen")
            .onGloballyPositioned { readerRootTopPx = it.boundsInRoot().top }
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.semantics {
                            contentDescription = if (comparisonFocus != null) {
                                "이전 기사로 돌아가기"
                            } else {
                                "기사 목록으로 돌아가기"
                            }
                        }) {
                    Icon(painterResource(R.drawable.ic_portal_arrow_back), contentDescription = null,
                        tint = Fl.Ink, modifier = Modifier.size(23.dp))
                }
                Text("기사 읽기", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Fl.Ink,
                    modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { onToggleSaved(article.id, article.isSaved) },
                    enabled = !savedPending,
                    modifier = Modifier.semantics {
                        contentDescription = if (article.isSaved) "저장 취소" else "기사 저장"
                    }
                ) {
                    ArticleBookmarkIcon(
                        article.isSaved,
                        if (article.isSaved) Fl.Accent else Fl.Muted,
                        Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = textSizeUi.open, modifier = Modifier.size(48.dp).semantics {
                    contentDescription = "글자 크기"
                }) {
                    Text("가", fontSize = 19.sp, fontWeight = FontWeight.Medium, color = Fl.Ink)
                }
                Text("표현 분석", fontSize = 11.sp, color = Fl.Muted,
                    fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(2.dp))
                Switch(
                    checked = analysisEnabled,
                    onCheckedChange = onAnalysisEnabled,
                    enabled = analysis?.state in setOf(StoredAnalysisState.READY, StoredAnalysisState.PARTIAL),
                    modifier = Modifier.scale(0.82f).semantics {
                        role = Role.Switch
                        contentDescription = "표현 분석 표시"
                        stateDescription = if (analysisEnabled) "켜짐" else "꺼짐"
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Fl.OnAccent,
                        checkedTrackColor = Fl.Accent,
                        uncheckedThumbColor = Fl.Muted,
                        uncheckedTrackColor = Fl.Inset,
                        uncheckedBorderColor = Fl.Line,
                        disabledCheckedThumbColor = Fl.OnAccent,
                        disabledCheckedTrackColor = Fl.Line,
                        disabledUncheckedThumbColor = Fl.Muted,
                        disabledUncheckedTrackColor = Fl.Inset
                    )
                )
            }
            HorizontalDivider(color = Fl.Line)
            if (isOffline) {
                Text(
                    "저장된 사본을 보고 있어요.",
                    color = Fl.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().background(Fl.Inset)
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
            if (saveError != null) {
                Text(saveError, color = Fl.Danger, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().background(Fl.Inset)
                        .padding(horizontal = 18.dp, vertical = 9.dp))
            }
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .testTag("article-reader-scroll")
                    .nestedScroll(readerScrollConnection)
                    .onGloballyPositioned { readerViewportBounds = it.boundsInRoot() }
                    .readerScrollbar(scroll)
                    .verticalScroll(scroll, overscrollEffect = null)
                    .padding(horizontal = bodyContentPadding, vertical = bodyContentPadding)
            ) {
                Caption("${article.publisher.name} · ${formatNewsTimestamp(article.publishedAt)} · ${article.category.label}")
                Spacer(Modifier.height(10.dp))
                FindingText(
                    text = titleText,
                    findings = titleFindings,
                    fontSize = textSize.scaled(26),
                    lineHeight = textSize.scaled(34),
                    fontWeight = FontWeight.Bold,
                    textFontFamily = FontFamily.SansSerif,
                    onFinding = openFinding,
                    onPlainTextTap = {},
                    modifier = Modifier.onGloballyPositioned {
                        titleRootOffset = it.positionInRoot()
                        titleContentOrigin = it.positionInParent() + Offset(bodyContentInset, bodyContentInset)
                    },
                    onTextLayout = { titleLayout = it }
                )
                AnalysisNotice(
                    analysis,
                    analysisLoading,
                    analysisError,
                    fromComparison = comparisonFocus != null
                )
                economic?.takeIf { viewCard == null }?.let {
                    Spacer(Modifier.height(12.dp))
                    EconomicLensCard(it, article.publisher)
                }
                viewCard?.let {
                    Spacer(Modifier.height(20.dp))
                    ViewCard(it, currentPublisher = article.publisher, economic = economic,
                        expanded = isPerspectiveExpanded, onExpandedChange = onPerspectiveExpandedChange,
                        onOpenArticle = { id -> onOpenRelatedArticle(id, scroll.value, selected?.id) })
                }
                if (viewCard == null) {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = Fl.Line)
                    Spacer(Modifier.height(20.dp))
                } else Spacer(Modifier.height(24.dp))
                bodyBlocks.forEachIndexed { blockIndex, block ->
                    when (block) {
                        is ReaderBodyBlock.Text -> if (block.hasVisibleText) key("text", block.start, block.end, textSize, density.fontScale) {
                            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                            var origin by remember { mutableStateOf(Offset.Zero) }
                            FindingText(
                                text = bodyText.subSequence(block.displayStart, block.displayEnd), findings = bodyFindings,
                                fontSize = textSize.scaled(when { block.isCaption -> 13; block.isSummary -> 14; else -> 15 }),
                                lineHeight = textSize.scaled(when { block.isCaption -> 20; block.isSummary -> 22; else -> 27 }),
                                fontWeight = if (block.isSummary) FontWeight.SemiBold else FontWeight.Normal,
                                textColor = if (block.isCaption || block.isSummary) Fl.Muted else Fl.Ink,
                                textFontFamily = FontFamily.SansSerif,
                                onFinding = openFinding,
                                modifier = Modifier.onGloballyPositioned {
                                    // positionInParent excludes the scroll content's padding.
                                    // Geometry uses the unscrolled viewport coordinate system.
                                    origin = it.positionInParent() + Offset(bodyContentInset, bodyContentInset)
                                    layout?.let { result -> blockGeometry[block.start] = ReaderTextGeometry(block.displayStart, block.displayEnd, result, origin) }
                                },
                                onTextLayout = { result ->
                                    layout = result
                                    blockGeometry[block.start] = ReaderTextGeometry(block.displayStart, block.displayEnd, result, origin)
                                }
                            )
                            if (block.isCaption || block.isSummary) Spacer(Modifier.height(10.dp))
                        }
                        is ReaderBodyBlock.Photo -> key("photo", block.index, block.image) {
                            ReaderArticleImage(
                                image = block.image,
                                modifier = Modifier.padding(top = if (
                                    (bodyBlocks.getOrNull(blockIndex - 1) as? ReaderBodyBlock.Text)?.hasVisibleText == true
                                ) 12.dp else 0.dp),
                                onRemoved = {
                                    if (restoreAnchor == null) restoreAnchor = bodyGeometry.capture(article.contentHash, scroll.value, bodyContentInset)
                                    geometryRestoring = restoreAnchor != null
                                }
                            )
                        }
                    }
                }
                if (!isOffline && reactionState != null) {
                    ArticleReactionSection(reactionState, onReaction, onReactionRetry,
                        modifier = Modifier.padding(top = 28.dp))
                }
                Spacer(Modifier.height(36.dp))
                if (reserveHiddenAnnotationDockSpace) {
                    Spacer(Modifier.height(AnalysisAnnotationDockHeight))
                }
            }
            selected?.let { finding ->
                AnalysisAnnotationDock(
                    finding = finding,
                    feedbackKey = annotationFeedback,
                    onOpenDetail = { target ->
                        if (target.comparisons.isNotEmpty()) {
                            selected = target
                            detailOpen = true
                        }
                    },
                    modifier = Modifier.onGloballyPositioned { annotationDockBounds = it.boundsInRoot() }
                )
            }
        }

        when (coach.step) {
            ReaderCoachStep.TAP_FINDING -> {
                val finding = coachFinding
                val spotlights = finding?.let {
                    if (it.scope == "TITLE") titleLayout?.let { layout ->
                        ReaderTextGeometry(0, article.title.length, layout, titleRootOffset)
                            .fragments(it.markerRange).map { fragment -> fragment.bounds }
                    }.orEmpty()
                    else {
                        val viewport = readerViewportBounds ?: return@let emptyList()
                        bodyGeometry.fragments(it.markerRange).map { fragment ->
                            fragment.bounds.translate(Offset(viewport.left, viewport.top - scroll.value)).intersect(viewport)
                        }.filter { bounds -> bounds.width > 0f && bounds.height > 0f }
                    }
                }.orEmpty()
                if (finding != null && spotlights.isNotEmpty()) {
                    CoachMarkOverlay(
                        spotlightsInRoot = spotlights,
                        stepLabel = "1 / 3",
                        title = "보라색 글씨를 눌러 보세요",
                        body = "다른 언론사와 다르게 쓴 표현이에요. " +
                            "누르면 화면 아래에서 무엇이 다른지 알려 드려요.",
                        primaryLabel = "다음",
                        onPrimary = { selectFinding(finding, openComparison = false) },
                        secondaryLabel = "건너뛰기",
                        onSecondary = coach.onFinish,
                        spotlightClipInRoot = readerViewportBounds,
                        onSpotlightTap = { openFinding(finding) }
                    )
                }
            }
            ReaderCoachStep.ANNOTATION_DOCK -> {
                val finding = selected
                if (finding != null && !detailOpen) {
                    val hasComparisons = finding.comparisons.isNotEmpty()
                    CoachMarkOverlay(
                        spotlightsInRoot = listOfNotNull(annotationDockBounds),
                        stepLabel = if (hasComparisons) "2 / 3" else "2 / 2",
                        title = "여기서 차이를 알려 드려요",
                        body = if (hasComparisons) "앞의 이름표는 어떤 점이 다른지 알려 줘요. 여기를 누르면 다른 언론사가 쓴 표현을 볼 수 있어요."
                            else "앞의 이름표는 어떤 점이 다른지 알려 줘요. 고른 표현의 설명을 여기서 볼 수 있어요.",
                        primaryLabel = if (hasComparisons) "다음" else "완료",
                        onPrimary = {
                            if (hasComparisons) detailOpen = true
                            coach.onAnnotationNext(hasComparisons)
                        },
                        secondaryLabel = "건너뛰기",
                        onSecondary = coach.onFinish,
                        spotlightPadding = 0.dp,
                        spotlightCornerRadius = 0.dp,
                        backLabel = "이전",
                        onBack = coach.onPrevious
                    )
                }
            }
            else -> Unit
        }
    }


    selected?.takeIf { detailOpen }?.let { finding ->
        FindingDetailSheet(
            finding = finding,
            onDismiss = {
                detailOpen = false
                coach.onFinish()
            },
            onOpenArticle = { onOpenComparisonArticle(it, scroll.value, finding.id) },
            coachVisible = coach.step == ReaderCoachStep.COMPARISON,
            onCoachDone = coach.onFinish,
            onCoachBack = {
                detailOpen = false
                coach.onPrevious()
            },
            sourcePublisher = article.publisher.name,
            sourceLogo = article.publisher,
            sourcePage = remember(article, finding) { currentArticlePage(article, finding) },
            onReaderEvent = onReaderEvent
        )
    }
}

@Composable
private fun AnalysisNotice(
    analysis: ArticleAnalysisUi?,
    loading: Boolean,
    error: String?,
    fromComparison: Boolean
) {
    val message = when {
        loading -> "저장된 표현 분석을 불러오는 중이에요. 기사는 그대로 읽을 수 있어요."
        error != null -> "표현 분석을 불러오지 못했어요. 기사는 그대로 읽을 수 있어요."
        analysis?.state == StoredAnalysisState.UPDATING -> "표현 분석을 준비 중이에요."
        analysis?.state == StoredAnalysisState.FAILED || analysis?.state == StoredAnalysisState.NOT_STARTED ->
            "아직 표시할 표현 분석이 없어요."
        analysis?.state == StoredAnalysisState.PARTIAL -> "검토가 끝난 표현만 표시하고 있어요."
        analysis?.state == StoredAnalysisState.READY && analysis.findings.isEmpty() && fromComparison ->
            "이 기사의 별도 표현 분석은 없어요."
        analysis?.state == StoredAnalysisState.READY && analysis.findings.isEmpty() ->
            "이번 분석에서 표시할 표현은 없어요."
        else -> null
    }
    if (message != null) {
        Text(message, fontSize = 12.sp, lineHeight = 18.sp, color = Fl.Muted,
            modifier = Modifier.fillMaxWidth().background(Fl.Inset, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp))
    }
}

@Composable
internal fun FindingText(
    text: AnnotatedString,
    findings: List<FindingUi>,
    fontSize: Int,
    lineHeight: Int,
    fontWeight: FontWeight,
    onFinding: (FindingUi) -> Unit,
    onPlainTextTap: () -> Unit = {},
    modifier: Modifier = Modifier,
    textColor: Color = Fl.Ink,
    textFontFamily: FontFamily = Fl.Serif,
    onTextLayout: (TextLayoutResult) -> Unit = {}
) {
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    var pressedFindingId by remember(text) { mutableStateOf<String?>(null) }
    val currentLayout = rememberUpdatedState(layout)
    val pressColor = Fl.InkDiff.copy(alpha = if (Fl.IsDark) 0.46f else 0.24f)
    val displayedText = remember(text, pressedFindingId, pressColor) {
        val mark = text.getStringAnnotations("finding", 0, text.length)
            .firstOrNull { it.item == pressedFindingId }
        if (mark == null) text else AnnotatedString.Builder(text).apply {
            addStyle(SpanStyle(background = pressColor), mark.start, mark.end)
        }.toAnnotatedString()
    }
    Text(
        text = displayedText,
        modifier = modifier.fillMaxWidth().pointerInput(text, findings) {
            fun findingAt(position: Offset): FindingUi? {
                val offset = currentLayout.value?.getOffsetForPosition(position) ?: return null
                val id = text.getStringAnnotations("finding", offset, (offset + 1).coerceAtMost(text.length))
                    .firstOrNull()?.item
                return findings.firstOrNull { it.id == id }
            }
            detectTapGestures(onPress = { position ->
                pressedFindingId = findingAt(position)?.id
                try { tryAwaitRelease() } finally { pressedFindingId = null }
            }, onTap = { position: Offset ->
                val finding = findingAt(position)
                if (finding != null) onFinding(finding) else onPlainTextTap()
            })
        },
        fontFamily = textFontFamily,
        fontSize = fontSize.sp,
        lineHeight = lineHeight.sp,
        fontWeight = fontWeight,
        color = textColor,
        textAlign = TextAlign.Start,
        style = TextStyle(lineBreak = NewsLineBreak, localeList = NewsTextLocales),
        onTextLayout = { layout = it; onTextLayout(it) }
    )
}

internal fun annotatedFindings(text: String, findings: List<FindingUi>, markerColor: Color = NewsMarker): AnnotatedString = buildAnnotatedString {
    append(text)
    findings.forEach { finding ->
        if (finding.markerRange.isWithin(text)) {
            addStringAnnotation("finding", finding.id, finding.markerRange.start, finding.markerRange.end)
            addStyle(
                SpanStyle(background = markerColor, textDecoration = TextDecoration.Underline,
                    fontWeight = FontWeight.SemiBold),
                finding.markerRange.start,
                finding.markerRange.end
            )
        }
    }
}

private fun annotatedReaderText(
    text: String,
    findings: List<FindingUi>,
    comparisonFocus: ReaderFocus?,
    economicViews: List<EconomicViewUi> = emptyList(),
    selectedFindingId: String? = null,
    ink: Color,
    colors: ReaderHighlightColors
): AnnotatedString = buildAnnotatedString {
    append(annotatedFindings(text, findings, colors.finding))
    findings.firstOrNull { it.id == selectedFindingId }?.markerRange
        ?.takeIf { it.isWithin(text) }
        ?.let { marker ->
            addStyle(
                SpanStyle(
                    background = colors.selected,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline
                ),
                marker.start,
                marker.end
            )
        }
    economicViews.forEach { view ->
        view.sentenceRange?.takeIf { it.isWithin(text) }?.let {
            addStyle(SpanStyle(textDecoration = TextDecoration.Underline, color = ink), it.start, it.end)
        }
        view.phraseRange?.takeIf { it.isWithin(text) }?.let {
            addStyle(SpanStyle(background = colors.economic, fontWeight = FontWeight.SemiBold), it.start, it.end)
        }
    }
    comparisonFocus?.markerRange?.takeIf { it.isWithin(text) }?.let { marker ->
        addStyle(
            SpanStyle(
                background = colors.context,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline
            ),
            marker.start,
            marker.end
        )
    }
}

private fun List<FindingUi>.nonOverlappingByScope(): List<FindingUi> =
    groupBy { it.scope }.values.flatMap { scoped ->
        var end = -1
        scoped.sortedWith(compareBy({ it.markerRange.start }, { it.markerRange.end })).filter { finding ->
            if (finding.markerRange.start < end) false else {
                end = finding.markerRange.end
                true
            }
        }
    }

@Composable
internal fun AnalysisAnnotationDock(
    finding: FindingUi,
    onOpenDetail: (FindingUi) -> Unit,
    modifier: Modifier = Modifier,
    feedbackKey: Int = 0
) {
    val feedback = remember { Animatable(0f) }
    val feedbackTint = Fl.Accent
    LaunchedEffect(feedbackKey) {
        if (feedbackKey > 0) {
            feedback.snapTo(1f)
            feedback.animateTo(0f, tween(260))
        }
    }
    val content = remember(finding) { analysisPeekContent(finding) }
    val comparisonCount = content.comparisons.size + content.remainingPublisherCount
    val hasComparisons = comparisonCount > 0
    Column(
        modifier.fillMaxWidth().height(AnalysisAnnotationDockHeight)
            .background(Fl.Card)
            .drawBehind { drawRect(feedbackTint.copy(alpha = .055f * feedback.value)) }
            .testTag("analysis-annotation-dock")
    ) {
        HorizontalDivider(color = Fl.Line)
        Row(
            Modifier.fillMaxSize()
                .then(
                    if (hasComparisons) {
                        Modifier.clickable(
                            onClickLabel = "비교 상세 보기",
                            role = Role.Button,
                            onClick = { onOpenDetail(finding) }
                        )
                    } else Modifier
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.width(3.dp).height(68.dp)
                    .background(Fl.Accent.copy(alpha = 0.72f), RoundedCornerShape(50))
            )
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        finding.categories.map(::categoryLabel).distinct().joinToString(" · "),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Fl.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (hasComparisons) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("다른 보도 ${comparisonCount}곳", fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold, color = Fl.Accent, maxLines = 1)
                            Icon(painterResource(R.drawable.ic_portal_chevron_right), contentDescription = null,
                                tint = Fl.Accent, modifier = Modifier.padding(start = 3.dp).size(14.dp))
                        }
                    }
                }
                Text(
                    "“${finding.markerText}”",
                    fontFamily = Fl.Serif,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Fl.InkDiff,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    finding.explanation,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = Fl.Ink2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun FindingDetailSheet(
    finding: FindingUi,
    onDismiss: () -> Unit,
    onOpenArticle: (ComparisonArticleUi) -> Unit = {},
    coachVisible: Boolean = false,
    onCoachDone: () -> Unit = {},
    sourcePublisher: String = "",
    sourceLogo: PublisherItem? = null,
    sourcePage: ComparisonArticleUi? = null,
    onReaderEvent: (String, Map<String, Any>) -> Unit = { _, _ -> },
    onCoachBack: () -> Unit = {}
) = EditorialFindingSheet(finding, onDismiss, onOpenArticle, coachVisible, onCoachDone,
    sourcePublisher, sourceLogo, sourcePage, onReaderEvent, onCoachBack)

internal fun shouldDismissDetailSheet(dragDistancePx: Float, thresholdPx: Float): Boolean =
    dragDistancePx > thresholdPx

@Composable
internal fun downwardDismissModifier(onDismiss: () -> Unit): Modifier {
    var dragDistance by remember { mutableFloatStateOf(0f) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    return Modifier.pointerInput(Unit) {
        val threshold = 32.dp.toPx()
        detectVerticalDragGestures(
            onDragStart = { dragDistance = 0f },
            onVerticalDrag = { change, amount ->
                change.consume()
                dragDistance += amount
            },
            onDragEnd = {
                if (shouldDismissDetailSheet(dragDistance, threshold)) currentOnDismiss()
                dragDistance = 0f
            },
            onDragCancel = { dragDistance = 0f }
        )
    }
}

@Composable
internal fun rememberPullDownDismissConnection(
    scroll: ScrollState,
    onDismiss: () -> Unit
): NestedScrollConnection {
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    var pullDistance by remember(scroll) { mutableFloatStateOf(0f) }
    return remember(scroll, threshold) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (scroll.value > 0) {
                    pullDistance = 0f
                    return Offset.Zero
                }
                if (available.y <= 0f && pullDistance <= 0f) return Offset.Zero

                val previous = pullDistance
                pullDistance = (pullDistance + available.y).coerceAtLeast(0f)
                val consumed = pullDistance - previous
                return Offset(0f, consumed)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val shouldDismiss = pullDistance >= threshold
                pullDistance = 0f
                if (shouldDismiss) {
                    currentOnDismiss()
                    return available
                }
                return Velocity.Zero
            }
        }
    }
}

internal const val BASE_TITLE = "가장 담담하게 쓴 표현"
internal const val CURRENT_ARTICLE_BACK = "이 기사로 돌아가기"

/** The article being read as a comparison page: its own passage for [finding], marked like the other outlets'. */
internal fun currentArticlePage(article: ArticleDetail, finding: FindingUi) = ComparisonArticleUi(
    articleId = article.id, publisher = article.publisher, title = article.title,
    publishedAt = article.publishedAt, originalUrl = article.originalUrl, body = article.body,
    evidence = listOf(ComparisonEvidenceUi(finding.scope, finding.sentenceRange, finding.sentenceText,
        finding.markerRange, finding.markerText, owner = "", speakerLabel = null, summary = "")),
    tone = finding.tone
)

private val EconomicInk: Color @Composable get() = Fl.InkSame
private val EconomicTint: Color @Composable get() = Fl.TintSame.copy(alpha = 0.5f)
private val EconomicPhraseMarker = Color(0xFFD5ECE8)
/** How a view sees the event: its evaluation, or the move it reports when it evaluates nothing. */
internal fun economicStanceLabel(stance: String, direction: String? = null): String = when (stance) {
    "CONCERN" -> "우려"
    "OPTIMISM" -> "기대"
    "LIMITED" -> "제한적"
    else -> when (direction) {
        "UP" -> "상승"
        "DOWN" -> "하락"
        "SWING" -> "등락"
        else -> "중립"
    }
}

/** The article's stance toward the event (specs/features/economic-lens.md, Position). */
internal fun economicPositionLabel(stance: String): String = when (stance) {
    "FAVOR" -> "찬성"
    "AGAINST" -> "반대"
    "CONCERN" -> "우려"
    "OPTIMISM" -> "기대"
    else -> "중립"
}

@Composable
private fun EconomicStanceChip(label: String) {
    Text(
        label,
        fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EconomicInk,
        modifier = Modifier
            .border(1.dp, EconomicInk.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

/** Stance label, then the summary line. */
@Composable
private fun EconomicPositionLine(position: EconomicPositionUi, fontSize: Int = 14) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        EconomicStanceChip(economicPositionLabel(position.stance))
        Text(position.summary, fontSize = fontSize.sp, lineHeight = (fontSize + 6).sp, color = Fl.Ink)
    }
}

@Composable
private fun EconomicViewRow(view: EconomicViewUi) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("«${view.phrase}»", fontFamily = Fl.Serif, fontSize = 15.sp, lineHeight = 22.sp,
            fontWeight = FontWeight.Bold, color = Fl.Ink)
        Text(
            economicStanceLabel(view.stance, view.direction),
            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EconomicInk,
            modifier = Modifier.padding(top = 3.dp)
                .border(1.dp, EconomicInk.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun ViewCard(
    card: ViewCardUi,
    currentPublisher: PublisherItem,
    economic: EconomicLensUi?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpenArticle: (String) -> Unit
) {
    if (economic == null) EditorialViewCard(card, onOpenArticle, expanded, onExpandedChange, currentPublisher)
    else EditorialViewCard(card, onOpenArticle, expanded, onExpandedChange, currentPublisher, supportingContent = {
        Spacer(Modifier.height(12.dp))
        EconomicLensCard(economic)
    })
}

/** The event and this article's view of it (specs/features/economic-lens.md). */
@Composable
private fun EconomicLensCard(lens: EconomicLensUi, currentPublisher: PublisherItem? = null) {
    Column(
        Modifier.fillMaxWidth().background(EconomicTint, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = "경제 관점" }
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("경제 관점", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EconomicInk,
                modifier = Modifier.weight(1f))
            ReaderCurrentPublisher(currentPublisher, Modifier.weight(1f, fill = false))
        }
        Spacer(Modifier.height(6.dp))
        Text("사건", fontSize = 11.sp, color = Fl.Muted)
        Text(lens.event, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = Fl.Ink)
        Spacer(Modifier.height(8.dp))
        Text("이 기사의 시각", fontSize = 11.sp, color = Fl.Muted)
        val position = lens.position
        if (position != null) {
            Spacer(Modifier.height(4.dp))
            EconomicPositionLine(position)
        } else if (lens.views.isEmpty()) {
            Text("이 기사에서는 시각을 읽어내지 못했어요.", fontSize = 13.sp, color = Fl.Muted)
        } else lens.views.forEach { EconomicViewRow(it) }
    }
}

internal fun categoryLabel(code: String): String = when (code) {
    "A" -> "보도 태도가 드러나는 표현"
    "B" -> "발언을 규정하는 표현"
    "C" -> "행위를 규정하는 표현"
    "D" -> "정도를 강조하는 표현"
    "E" -> "평가·감정이 담긴 표현"
    "F" -> "한쪽의 명명이 반영된 표현"
    "G" -> "확신·범주화가 드러나는 표현"
    else -> "표현 특징"
}

@Composable
private fun ReaderLoading(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Fl.Card)) {
        IconButton(onClick = onBack, modifier = Modifier.padding(start = 16.dp, top = 10.dp)
            .semantics { contentDescription = "기사 목록으로 돌아가기" }) {
            Icon(painterResource(R.drawable.ic_portal_arrow_back), contentDescription = null,
                tint = Fl.Ink, modifier = Modifier.size(23.dp))
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Fl.Accent)
        }
    }
}

@Composable
private fun ReaderError(message: String, onBack: () -> Unit, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Fl.Card).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("기사를 불러오지 못했어요", fontWeight = FontWeight.Bold, color = Fl.Ink)
        Spacer(Modifier.height(8.dp))
        Text(message, fontSize = 13.sp, color = Fl.Muted)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedPill("목록으로", onBack)
            OutlinedPill("다시 시도", onRetry)
        }
    }
}
