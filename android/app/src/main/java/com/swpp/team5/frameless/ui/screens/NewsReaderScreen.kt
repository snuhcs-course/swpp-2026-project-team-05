package com.swpp.team5.frameless.ui.screens

import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import com.swpp.team5.frameless.ui.components.ReaderArticleImage
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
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
import com.swpp.team5.frameless.data.ViewCardItemUi
import androidx.compose.foundation.layout.widthIn
import com.swpp.team5.frameless.data.ViewCardUi
import com.swpp.team5.frameless.ui.components.LogoItem
import com.swpp.team5.frameless.ui.components.PackedLogos
import com.swpp.team5.frameless.ui.components.PublisherLogo
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.draw.clip
import com.swpp.team5.frameless.data.EconomicPositionUi
import com.swpp.team5.frameless.data.EconomicViewUi
import com.swpp.team5.frameless.data.FindingUi
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.data.StoredAnalysisState
import com.swpp.team5.frameless.telemetry.TelemetryEvent
import com.swpp.team5.frameless.ui.theme.Caption
import com.swpp.team5.frameless.ui.components.ArticleBookmarkIcon
import com.swpp.team5.frameless.ui.components.edgeSwipeBack
import com.swpp.team5.frameless.ui.components.CoachMarkOverlay
import com.swpp.team5.frameless.ui.components.CoachTooltip
import com.swpp.team5.frameless.ui.theme.FilledPill
import com.swpp.team5.frameless.ui.theme.Fl
import com.swpp.team5.frameless.ui.theme.OutlinedPill
import com.swpp.team5.frameless.ui.theme.SourceLink
import com.swpp.team5.frameless.ui.theme.ORIGINAL_ARTICLE_LINK
import androidx.compose.runtime.ReadOnlyComposable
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
    scrollHapticsEnabled: Boolean = true,
    onScrollHaptic: ((Int) -> Unit)? = null
) {
    when {
        state.isArticleLoading -> {
            BackHandler(onBack = onBack)
            ReaderLoading(onBack)
        }
        state.articleError != null || state.article == null -> {
            BackHandler(onBack = onBack)
            ReaderError(state.articleError ?: "기사를 불러오지 못했어요.", onBack, onRetry)
        }
        else -> NewsReaderContent(state.article, state.analysis, state.analysisEnabled,
            state.isAnalysisLoading, state.analysisError, state.isOffline, onBack, onAnalysisEnabled,
            onToggleSaved, savedPending, saveError, state.comparisonFocus,
            state.initialScrollOffset, state.initialSelectedFindingId,
            onOpenComparisonArticle, onOpenRelatedArticle, coach, reactionState, onReaction, onReactionRetry, onComparisonShown, onReaderEvent, state.readingAnchor, onReadingAnchor, scrollHapticsEnabled, onScrollHaptic)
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
    onScrollHaptic: ((Int) -> Unit)?
) {
    val uriHandler = LocalUriHandler.current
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
    var detailOpen by remember(article.id) { mutableStateOf(false) }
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

    BackHandler(enabled = !detailOpen, onBack = onBack)
    BackHandler(enabled = coach.step != null && coach.step != ReaderCoachStep.COMPARISON) {
        coach.onFinish()
    }

    Box(
        Modifier.fillMaxSize()
            .edgeSwipeBack(enabled = !detailOpen && coach.step == null, onBack = onBack)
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
                    .verticalScroll(scroll)
                    .padding(horizontal = bodyContentPadding, vertical = bodyContentPadding)
            ) {
                if (comparisonFocus != null) {
                    Row(
                        Modifier.fillMaxWidth()
                            .background(Fl.Inset, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier.size(width = 3.dp, height = 30.dp)
                                .background(Fl.InkDiff, RoundedCornerShape(50))
                        )
                        Column {
                            Text("비교 기사에서 이어 읽는 중", fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold, color = Fl.Ink)
                            Text("확인한 표현을 본문에 표시했어요.", fontSize = 11.sp,
                                lineHeight = 16.sp, color = Fl.Muted)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Caption("${article.publisher.name} · ${formatNewsTimestamp(article.publishedAt)} · ${article.category.label}")
                Spacer(Modifier.height(10.dp))
                FindingText(
                    text = titleText,
                    findings = titleFindings,
                    fontSize = 26,
                    lineHeight = 34,
                    fontWeight = FontWeight.Bold,
                    onFinding = openFinding,
                    onPlainTextTap = {},
                    modifier = Modifier.onGloballyPositioned {
                        titleRootOffset = it.positionInRoot()
                        titleContentOrigin = it.positionInParent() + Offset(bodyContentInset, bodyContentInset)
                    },
                    onTextLayout = { titleLayout = it }
                )
                SourceLink(onClick = {
                    onReaderEvent(TelemetryEvent.ORIGINAL_OPEN, mapOf("from" to "reader"))
                    uriHandler.openUri(article.originalUrl)
                })
                AnalysisNotice(
                    analysis,
                    analysisLoading,
                    analysisError,
                    fromComparison = comparisonFocus != null
                )
                economic?.let {
                    Spacer(Modifier.height(12.dp))
                    EconomicLensCard(it)
                }
                viewCard?.let {
                    Spacer(Modifier.height(12.dp))
                    ViewCard(it, onOpenArticle = { id -> onOpenRelatedArticle(id, scroll.value, selected?.id) })
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = Fl.Line)
                Spacer(Modifier.height(20.dp))
                bodyBlocks.forEachIndexed { blockIndex, block ->
                    when (block) {
                        is ReaderBodyBlock.Text -> if (block.hasVisibleText) key("text", block.start, block.end) {
                            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                            var origin by remember { mutableStateOf(Offset.Zero) }
                            FindingText(
                                text = bodyText.subSequence(block.displayStart, block.displayEnd), findings = bodyFindings,
                                fontSize = when { block.isCaption -> 13; block.isSummary -> 14; else -> 16 },
                                lineHeight = when { block.isCaption -> 20; block.isSummary -> 22; else -> 29 },
                                fontWeight = if (block.isSummary) FontWeight.SemiBold else FontWeight.Normal,
                                textColor = if (block.isCaption || block.isSummary) Fl.Muted else Fl.Ink,
                                textFontFamily = if (block.isCaption || block.isSummary) FontFamily.SansSerif else Fl.Serif,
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

        val focusViewport = readerViewportBounds
        AnimatedVisibility(
            visible = analysisEnabled && bodyFindings.isNotEmpty() && userScrollArmed &&
                scroll.isScrollInProgress && !detailOpen &&
                coach.step == null && focusViewport != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            val focusY = focusViewport?.let {
                it.top - readerRootTopPx + it.height * PeekAnchorFraction
            } ?: 0f
            Box(
                Modifier.offset { IntOffset(0, focusY.roundToInt()) }
                    .padding(end = 8.dp)
                    .width(30.dp)
                    .height(2.dp)
                    .background(Fl.Accent.copy(alpha = 0.34f), RoundedCornerShape(50))
            )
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
                        title = "읽는 위치에 맞춰 바뀌어요",
                        body = "스크롤하면 가까운 보라색 표현의 설명을 아래에 보여줘요. " +
                            "보라색 표현을 누르면 다른 보도와 바로 비교할 수 있어요.",
                        primaryLabel = "하단 설명 보기",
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
                        title = "설명 바에서 비교해요",
                        body = if (hasComparisons) "라벨은 표현 차이의 종류예요. 이 바를 누르면 다른 보도의 표현을 함께 볼 수 있어요."
                            else "라벨은 표현 차이의 종류예요. 선택된 표현에 대한 설명을 이곳에서 확인해요.",
                        primaryLabel = if (hasComparisons) "다음" else "완료",
                        onPrimary = {
                            if (hasComparisons) detailOpen = true
                            coach.onAnnotationNext(hasComparisons)
                        },
                        secondaryLabel = "건너뛰기",
                        onSecondary = coach.onFinish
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
            "분석은 완료되었지만 현재 표시할 표현 특징을 확인하지 못했어요."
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
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
internal fun FindingDetailSheet(
    finding: FindingUi,
    onDismiss: () -> Unit,
    onOpenArticle: (ComparisonArticleUi) -> Unit = {},
    coachVisible: Boolean = false,
    onCoachDone: () -> Unit = {},
    sourcePublisher: String = "",
    sourceLogo: PublisherItem? = null,
    /** The article being read, shown as a page left of the first comparison so its own row opens its passage. */
    sourcePage: ComparisonArticleUi? = null,
    onReaderEvent: (String, Map<String, Any>) -> Unit = { _, _ -> }
) {
    if (finding.comparisons.isEmpty()) return
    // Pages of the same tone (or category) sit together, so the glance list's groups and the pager follow one order.
    @Suppress("NAME_SHADOWING")
    val finding = remember(finding) { finding.copy(comparisons = pagesInGlanceOrder(finding)) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Pager index = comparison index + lead; with a source page, index 0 is the current article.
    val lead = if (sourcePage != null) 1 else 0
    val pagerState = rememberPagerState(initialPage = lead, pageCount = { finding.comparisons.size + lead })
    val shownComparison = pagerState.currentPage - lead
    // The first page is counted by comparison_open; each later page the reader moves to is one comparison_page.
    LaunchedEffect(pagerState.settledPage) {
        val page = pagerState.settledPage - lead
        if (page > 0) {
            onReaderEvent(TelemetryEvent.COMPARISON_PAGE,
                mapOf("page" to page + 1, "pages" to finding.comparisons.size))
        }
    }
    val comparisonOverview = finding.comparisonOverview.ifBlank { finding.explanation }
    // Pages carry their own category and reason: the glance list replaces the single overview line, which would
    // only repeat the first page's reason.
    val pairRationales = remember(finding) {
        groupsByTone(finding) ||
            finding.comparisons.any { page -> page.evidence.any { pairRationale(it.summary) != null } }
    }
    // Stored message groups: the 기준 box and a vertical line of groups replace the tone / category glance.
    val sections = remember(finding) { glanceSections(finding) }
    val scope = rememberCoroutineScope()
    var dismissing by remember { mutableStateOf(false) }
    val closeSheet: (() -> Unit) -> Unit = { afterClose ->
        if (!dismissing) {
            dismissing = true
            scope.launch {
                sheetState.hide()
                onDismiss()
                afterClose()
            }
        }
    }
    val dismissSheet: () -> Unit = { closeSheet {} }
    val showComparison: (Int) -> Unit = { index -> scope.launch { pagerState.animateScrollToPage(index + lead) } }
    // The current article's own row opens its page when there is one; otherwise it takes the reader back to it.
    val showCurrent: () -> Unit = if (sourcePage != null) {
        { scope.launch { pagerState.animateScrollToPage(0) } }
    } else dismissSheet
    val handleDismissModifier = downwardDismissModifier(dismissSheet)
    val sectionDismissModifier = downwardDismissModifier(dismissSheet)
    ModalBottomSheet(
        onDismissRequest = dismissSheet,
        sheetState = sheetState,
        // Material never moves the sheet directly. App-owned regions arbitrate
        // dismissal: fixed headers accept a downward drag, and comparison content
        // accepts it only after its own scroll reaches the top.
        sheetGesturesEnabled = false,
        dragHandle = {
            Box(
                Modifier.fillMaxWidth().height(48.dp)
                    .then(handleDismissModifier),
                contentAlignment = Alignment.Center
            ) {
                BottomSheetDefaults.DragHandle()
            }
        },
        containerColor = HomeTokens.OffWhite,
        contentColor = Fl.Ink
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().then(sectionDismissModifier)
                    .padding(start = 20.dp, end = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("같은 내용을 다른 기사에서는", fontFamily = Fl.Serif, fontSize = 17.sp,
                        fontWeight = FontWeight.Bold, color = HomeTokens.Navy, modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = dismissSheet,
                        modifier = Modifier.semantics { contentDescription = "비교 상세 닫기" }
                    ) {
                        Icon(painterResource(R.drawable.ic_portal_close), contentDescription = null,
                            tint = Fl.Muted, modifier = Modifier.size(22.dp))
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    finding.categories.map(::categoryLabel).distinct().forEach { label ->
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Fl.InkDiff)
                    }
                    if (sourcePublisher.isNotBlank()) {
                        Text("현재 기사 · $sourcePublisher", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = Fl.Ink, modifier = Modifier.testTag("comparison-current-publisher"))
                    }
                }
                if (sections != null) {
                    // Every outlet's wording at a glance, grouped by what it wants to say; a row opens its page.
                    GroupedGlance(sections, finding, sourcePublisher, sourceLogo, shownComparison,
                        onCurrent = showCurrent, onSelect = showComparison)
                } else {
                    if (!pairRationales && comparisonOverview.isNotBlank()) {
                        // Stored overview, unchanged; set as a quiet editorial note with a navy rule.
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                                .padding(end = 12.dp, bottom = 12.dp)
                        ) {
                            Box(Modifier.width(2.dp).fillMaxHeight()
                                .background(HomeTokens.Navy.copy(alpha = 0.55f), RoundedCornerShape(1.dp)))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                comparisonOverview,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = Fl.Ink2
                            )
                        }
                    }
                    // Every outlet's wording of this point at a glance; a row opens that outlet's page. With no page
                    // navigator, the list is how a reader reaches each page by touch.
                    if (pairRationales || finding.comparisons.size > 1) {
                        AllOutletsAtAGlance(finding, sourcePublisher, sourceLogo, shownComparison,
                            onCurrent = showCurrent, onSelect = showComparison)
                    }
                }
                if (coachVisible) {
                    CoachTooltip(
                        stepLabel = "3 / 3",
                        title = "다른 언론사는 이렇게 썼어요",
                        body = "위아래 표현과 문맥을 비교해 보세요.",
                        primaryLabel = "완료",
                        onPrimary = onCoachDone,
                        secondaryLabel = null,
                        onSecondary = {},
                        modifier = Modifier.padding(end = 12.dp, bottom = 12.dp),
                        extra = {
                            CoachTermRow("이 기사 읽기", "앱에서 이 기사 전체를 읽어요")
                            CoachTermRow(ORIGINAL_ARTICLE_LINK, "언론사 사이트에서 원 기사를 열어요")
                        }
                    )
                }
            }
            // Pages move by swiping or by tapping a row of the glance list above; there is no separate navigator.
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                verticalAlignment = Alignment.Top) { pagerIndex ->
                val index = pagerIndex - lead
                val current = index < 0 && sourcePage != null
                NewsComparisonPage(
                    page = if (current) sourcePage!! else finding.comparisons[index],
                    sheetState = sheetState,
                    onDismiss = dismissSheet,
                    // The current article is already open behind the sheet: closing the sheet goes back to it.
                    onOpenArticle = if (current) { _ -> dismissSheet() } else { page -> closeSheet { onOpenArticle(page) } },
                    current = current,
                    section = sections?.let {
                        if (current) it.firstOrNull { s -> s.versions.any(GlanceVersion::includesCurrent) }
                        else sectionOfPage(it, index)
                    },
                    onOriginalOpen = {
                        onReaderEvent(TelemetryEvent.ORIGINAL_OPEN, mapOf("from" to "comparison"))
                    }
                )
            }
        }
    }
}

internal fun shouldDismissDetailSheet(dragDistancePx: Float, thresholdPx: Float): Boolean =
    dragDistancePx > thresholdPx

@Composable
private fun downwardDismissModifier(onDismiss: () -> Unit): Modifier {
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
private fun rememberPullDownDismissConnection(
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

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun NewsComparisonPage(
    page: ComparisonArticleUi,
    sheetState: SheetState,
    onDismiss: () -> Unit,
    onOpenArticle: (ComparisonArticleUi) -> Unit,
    section: GlanceSection? = null,
    current: Boolean = false,
    onOriginalOpen: () -> Unit = {}
) {
    val uriHandler = LocalUriHandler.current
    val scroll = rememberScrollState()
    val titleEvidence = page.evidence.filter { it.scope == "TITLE" }
    val highlightColors = readerHighlightColors()
    val title = remember(page, highlightColors) { annotatedTarget(page.title, titleEvidence, highlightColors) }
    val pullDismissConnection = rememberPullDownDismissConnection(scroll, onDismiss)
    val speakerLabels = remember(page.evidence) {
        page.evidence.mapNotNull { it.speakerLabel?.takeIf(String::isNotBlank) }
            .distinct()
    }
    val evidence = remember(page) { pairEvidence(page) }
    val rationale = remember(evidence) { evidence?.let { pairRationale(it.summary) } }
    // The compared sentence with the sentence before and after it, instead of the whole article.
    val excerpt = remember(page, evidence, highlightColors) {
        evidence?.takeIf { it.scope == "BODY" }
            ?.let { passageExcerpt(page.body, it.sentenceRange, it.markerRange) }
            ?.let { annotatedExcerpt(it, highlightColors) }
    }

    Column(
        Modifier.fillMaxWidth().nestedScroll(pullDismissConnection)
            .verticalScroll(scroll, enabled = sheetState.currentValue == SheetValue.Expanded)
            .padding(bottom = 16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
            if (section != null) {
                // The page's place in the grouped glance: 기준, or its group's stance and message.
                when (section.kind) {
                    GlanceKind.BASE -> {
                        Text("기준", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = HomeTokens.Navy)
                        Spacer(Modifier.height(2.dp))
                        Text(BASE_TITLE, fontSize = 13.sp, lineHeight = 19.sp, color = Fl.Ink)
                        Spacer(Modifier.height(12.dp))
                    }
                    GlanceKind.GROUP -> {
                        Text(stanceLabel(section.stance), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = stanceColor(section.stance))
                        Spacer(Modifier.height(2.dp))
                        Text(section.headline, fontFamily = Fl.Serif, fontSize = 16.sp, lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold, color = Fl.Ink)
                        Spacer(Modifier.height(12.dp))
                    }
                    GlanceKind.OTHER -> Unit
                }
            } else rationale?.let { (category, reason) ->
                Text(category, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = HomeTokens.Navy)
                Spacer(Modifier.height(4.dp))
                Text(reason, fontSize = 13.sp, lineHeight = 19.sp, color = Fl.Ink)
                Spacer(Modifier.height(12.dp))
            }
            if (speakerLabels.isNotEmpty()) {
                Caption(speakerLabels.joinToString(" · ") { "$it 표현" }, color = Fl.InkDiff)
            }
            Caption((if (current) "현재 기사 · " else "") +
                "${page.publisher.name} · ${formatNewsTimestamp(page.publishedAt)}")
            Text(title, fontFamily = Fl.Serif, fontSize = 18.sp, lineHeight = 25.sp,
                fontWeight = FontWeight.Bold, color = Fl.Ink)
            excerpt?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, fontFamily = Fl.Serif, fontSize = 15.sp, lineHeight = 24.sp, color = Fl.Ink2,
                    modifier = Modifier.fillMaxWidth()
                        .background(Fl.Inset, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("comparison-excerpt"))
                Spacer(Modifier.height(6.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledPill(text = if (current) CURRENT_ARTICLE_BACK else "이 기사 읽기", onClick = { onOpenArticle(page) })
                SourceLink(onClick = {
                    onOriginalOpen()
                    uriHandler.openUri(page.originalUrl)
                })
            }
        }
    }
}

/**
 * The current article in its own box, then one box per category with its outlets' logos and words. Pages arrive
 * ordered by category ([pagesByCategory]); pages without a category share the last box, without a heading.
 */
@Composable
private fun AllOutletsAtAGlance(
    finding: FindingUi,
    sourcePublisher: String,
    sourceLogo: PublisherItem?,
    currentPage: Int,
    onCurrent: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val groups = remember(finding) {
        finding.comparisons.indices.fold(mutableListOf<Pair<String?, MutableList<Int>>>()) { acc, index ->
            val category = glanceHeading(finding, finding.comparisons[index])
            val last = acc.lastOrNull()
            if (last != null && last.first == category) last.second += index
            else acc += category to mutableListOf(index)
            acc
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 12.dp)
            .testTag("comparison-glance")
            .semantics { contentDescription = "모든 언론사 표현 한눈에 보기" },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GlanceBox(tinted = true) {
            GlanceRow(listOf(sourcePublisher.ifBlank { "현재 기사" }), finding.markerText,
                toneLabel(finding.tone)?.let { "현재 기사 · $it" } ?: "현재 기사",
                selected = currentPage < 0, onClick = onCurrent, logos = listOfNotNull(sourceLogo))
        }
        groups.forEach { (category, indices) ->
            GlanceBox(tinted = false) {
                if (category != null) {
                    Text(category, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HomeTokens.Navy,
                        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp).semantics { heading() })
                }
                // Outlets with the very same words share one row, their logos packed together.
                indices.groupBy { pairEvidence(finding.comparisons[it])?.markerText?.trim().orEmpty().ifEmpty { "#$it" } }
                    .values.forEach { same ->
                        val pages = same.map { finding.comparisons[it] }
                        GlanceRow(
                            pages.map { it.publisher.name }, pairEvidence(pages.first())?.markerText.orEmpty(), "",
                            selected = currentPage in same, onClick = { onSelect(same.first()) },
                            logos = pages.map { it.publisher }
                        )
                    }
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

/** A message group's stance colour; red and blue are left out as they read as party colours. */
@Composable
@ReadOnlyComposable
private fun stanceColor(stance: String): Color = when (stance) {
    "AGAINST" -> if (Fl.IsDark) Color(0xFFF0A27E) else Color(0xFF9A3412)
    "FAVOR" -> if (Fl.IsDark) Color(0xFF8FD0A8) else Color(0xFF22663F)
    else -> Fl.Muted
}

/**
 * The grouped glance ([glanceSections]): the 기준 box with the plainest wording, then a vertical line with one stop per
 * message group (stance and headline) and its wordings. A row lists every outlet with that wording (logos packed
 * together) and opens the first one's page.
 */
@Composable
private fun GroupedGlance(
    sections: List<GlanceSection>,
    finding: FindingUi,
    sourcePublisher: String,
    sourceLogo: PublisherItem?,
    currentPage: Int,
    onCurrent: () -> Unit,
    onSelect: (Int) -> Unit
) {
    @Composable
    fun versionRow(version: GlanceVersion, framed: Boolean) {
        val pages = version.pages.map { finding.comparisons[it] }
        val names = (if (version.includesCurrent) listOf(sourcePublisher.ifBlank { "현재 기사" }) else emptyList()) +
            pages.map { it.publisher.name }
        val logos = (if (version.includesCurrent) listOfNotNull(sourceLogo) else emptyList()) + pages.map { it.publisher }
        // A row shared with other outlets opens the first of them; the current article's own row opens its passage
        // (or, without a page for it, goes back to it).
        val currentOnly = version.includesCurrent && pages.isEmpty()
        GlanceRow(names, version.phrase, if (version.includesCurrent) "현재 기사" else "",
            selected = currentPage in version.pages || (currentOnly && currentPage < 0),
            onClick = if (currentOnly) onCurrent else version.pages.firstOrNull()?.let { first -> { onSelect(first) } },
            logos = logos, framed = framed)
    }
    Column(
        Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 12.dp)
            .testTag("comparison-glance")
            .semantics { contentDescription = "모든 언론사 표현 한눈에 보기" }
    ) {
        val rail = sections.filter { it.kind != GlanceKind.BASE }
        sections.firstOrNull { it.kind == GlanceKind.BASE }?.let { base ->
            GlanceBox(tinted = true) {
                Text("기준 · $BASE_TITLE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Fl.Ink,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp).semantics { heading() })
                base.versions.forEach { versionRow(it, framed = false) }
            }
        }
        rail.forEachIndexed { i, section ->
            val color = if (section.kind == GlanceKind.GROUP) stanceColor(section.stance) else Fl.Line
            RailStop(color, last = i == rail.lastIndex, modifier = Modifier.testTag("glance-group")) {
                if (section.kind == GlanceKind.GROUP) {
                    Text(stanceLabel(section.stance), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
                    Text(section.headline, fontFamily = Fl.Serif, fontSize = 18.sp, lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold, color = Fl.Ink, modifier = Modifier.semantics { heading() })
                } else {
                    Text("그 밖의 표현", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Fl.Muted)
                }
                section.versions.forEach { versionRow(it, framed = true) }
            }
        }
    }
}

/** One stop on the vertical line under a top box: a dot in [color], the line running on unless [last], and content. */
@Composable
private fun RailStop(color: Color, last: Boolean, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(20.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(2.dp).height(16.dp).background(Fl.Line))
            Box(Modifier.padding(top = 2.dp).size(14.dp).border(1.dp, color, RoundedCornerShape(7.dp))
                .padding(3.dp).background(color, RoundedCornerShape(4.dp)))
            if (!last) Box(Modifier.width(2.dp).weight(1f).background(Fl.Line))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = 12.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** One group of the glance list: the current article (tinted) or one category's outlets. */
@Composable
private fun GlanceBox(tinted: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(if (tinted) Fl.TintDiff.copy(alpha = 0.18f) else Fl.Inset, RoundedCornerShape(10.dp))
            .border(1.dp, Fl.Line, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        content = content
    )
}

/**
 * The outlets that use one wording (their logos packed together, or the name when no logo item is known) and the
 * words; the names are the row's accessible label. [framed] rows sit on the vertical line as their own small cards.
 */
@Composable
private fun GlanceRow(
    publishers: List<String>,
    phrase: String,
    note: String,
    selected: Boolean,
    onClick: (() -> Unit)?,
    logos: List<PublisherItem> = emptyList(),
    framed: Boolean = false
) {
    val shape = RoundedCornerShape(if (framed) 8.dp else 6.dp)
    Row(
        Modifier.fillMaxWidth()
            .then(if (framed) Modifier.border(1.dp, if (selected) Fl.InkDiff.copy(alpha = 0.45f) else Fl.Line, shape)
                else Modifier)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(when {
                selected -> Fl.TintDiff.copy(alpha = 0.35f)
                framed -> Fl.Inset
                else -> Color.Transparent
            })
            .padding(horizontal = if (framed) 8.dp else 4.dp, vertical = if (framed) 6.dp else 4.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = publishers.joinToString(", ")
                if (onClick != null) role = Role.Button
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (logos.isNotEmpty()) {
            PackedLogos(logos.map { LogoItem(it) })
            Spacer(Modifier.width(10.dp))
        } else {
            Text(publishers.joinToString(", "), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Fl.Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(76.dp))
        }
        Text("“$phrase”", fontFamily = Fl.Serif, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Fl.InkDiff,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (note.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(note, fontSize = 10.5.sp, color = Fl.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 132.dp))
        }
    }
}

private fun annotatedExcerpt(excerpt: PassageExcerpt, colors: ReaderHighlightColors) =
    buildAnnotatedString {
        append(excerpt.text)
        addStyle(SpanStyle(background = colors.finding, textDecoration = TextDecoration.Underline),
            excerpt.sentence.first, excerpt.sentence.last + 1)
        addStyle(SpanStyle(background = colors.selected, fontWeight = FontWeight.Bold),
            excerpt.marker.first, excerpt.marker.last + 1)
    }

private fun annotatedTarget(text: String, evidence: List<com.swpp.team5.frameless.data.ComparisonEvidenceUi>, colors: ReaderHighlightColors) =
    buildAnnotatedString {
        append(text)
        evidence.forEach { row ->
            if (row.sentenceRange.isWithin(text)) {
                addStyle(SpanStyle(background = colors.finding, textDecoration = TextDecoration.Underline),
                    row.sentenceRange.start, row.sentenceRange.end)
            }
            if (row.markerRange.isWithin(text)) {
                addStyle(SpanStyle(background = colors.selected, fontWeight = FontWeight.Bold),
                    row.markerRange.start, row.markerRange.end)
            }
        }
    }

@Composable
private fun CoachTermRow(term: String, meaning: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(term, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Fl.Ink,
            modifier = Modifier.width(76.dp))
        Text(meaning, fontSize = 13.sp, lineHeight = 19.sp, color = Fl.Ink2)
    }
}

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

/** A view-card side's colour: favor / against as in the comparison glance, this article's side in the analysis tint. */
@Composable
@ReadOnlyComposable
private fun sideColor(side: String): Color = when (side) {
    "favor" -> stanceColor("FAVOR")
    "against" -> stanceColor("AGAINST")
    "same" -> Fl.InkDiff
    "opposite" -> Fl.InkSame
    else -> Fl.Muted
}

/**
 * What a politics or society article focuses on and how the other outlets lean (server/view_card.py), laid out like
 * the comparison glance: the article's view in a top box, then a vertical line with one stop per side (its title as
 * the label) and, under it, each label with the logos of the outlets carrying it packed together. A logo opens its
 * article; the publisher name is its accessible label.
 */
@Composable
private fun ViewCard(card: ViewCardUi, onOpenArticle: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "이 기사의 시각" }) {
        Column(
            Modifier.fillMaxWidth()
                .background(Fl.TintDiff.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                .border(1.dp, Fl.Line, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text("이 기사의 시각", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Fl.Ink,
                modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(6.dp))
            Text(card.sentence, fontFamily = Fl.Serif, fontSize = 15.sp, lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold, color = Fl.Ink)
            if (card.sides.isEmpty() && card.others.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "다른 언론사  " + card.others.joinToString(" · ") { "${it.label} ${it.count}" },
                    fontSize = 12.sp, lineHeight = 18.sp, color = Fl.Muted
                )
            }
        }
        card.sides.forEachIndexed { i, side ->
            val color = sideColor(side.side)
            RailStop(color, last = i == card.sides.lastIndex) {
                Text(side.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color,
                    modifier = Modifier.semantics { heading() })
                if (side.items.isEmpty()) Text("없음", fontSize = 13.sp, color = Fl.Muted)
                side.items.forEach { item -> ViewCardItemRow(item, onOpenArticle) }
            }
        }
    }
}

/** One label of a side, then the logos of the outlets carrying it in a row, a little apart; each opens its article. */
@Composable
private fun ViewCardItemRow(item: ViewCardItemUi, onOpenArticle: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(item.label, fontFamily = Fl.Serif, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold,
            color = Fl.Ink)
        PackedLogos(item.articles.map { article ->
            LogoItem(article.publisher, "${article.publisher.name} 기사 열기", "view-card-article-${article.articleId}") {
                onOpenArticle(article.articleId)
            }
        }, spacing = 3.dp)
    }
}

/** The event and this article's view of it (specs/features/economic-lens.md). */
@Composable
private fun EconomicLensCard(lens: EconomicLensUi) {
    Column(
        Modifier.fillMaxWidth().background(EconomicTint, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = "경제 관점" }
    ) {
        Text("경제 관점", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EconomicInk)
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
