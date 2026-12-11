package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.swpp.team5.frameless.data.AppSession
import com.swpp.team5.frameless.data.ArticleAnalysisUi
import com.swpp.team5.frameless.data.ArticleDetail
import com.swpp.team5.frameless.data.ArticleSummary
import com.swpp.team5.frameless.data.AppearanceMode
import com.swpp.team5.frameless.data.ComparisonArticleUi
import com.swpp.team5.frameless.data.ComparisonEvidenceUi
import com.swpp.team5.frameless.data.FeedScope
import com.swpp.team5.frameless.data.FindingUi
import com.swpp.team5.frameless.data.NewsCategory
import com.swpp.team5.frameless.data.NewsUser
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.data.StoredAnalysisState
import com.swpp.team5.frameless.data.TextRange
import com.swpp.team5.frameless.ui.viewmodel.ArticleReaderState
import com.swpp.team5.frameless.ui.viewmodel.NewsFeedState
import com.swpp.team5.frameless.ui.viewmodel.ReaderFocus
import com.swpp.team5.frameless.ui.viewmodel.ReaderCoachStep
import com.swpp.team5.frameless.ui.viewmodel.SearchFilter
import com.swpp.team5.frameless.ui.viewmodel.SearchSectionState
import com.swpp.team5.frameless.ui.viewmodel.SavedArticlesState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NewsScreensInstrumentedTest {
    @get:Rule
    val compose = createComposeRule()

    private val publisher = PublisherItem("yna", "연합뉴스", null)

    @Test
    fun feedShowsEditorialRowAndRoutesSelectedArticle() {
        var selectedId: String? = null
        val state = NewsFeedState(
            publishers = listOf(publisher),
            items = listOf(ArticleSummary(
                "article-1", publisher, "정부, 정책 전격 추진", NewsCategory.POLITICS,
                "2026-10-31T12:00:00+09:00", StoredAnalysisState.READY
            ))
        )
        val session = AppSession(NewsUser("u1", "reader@example.com", "reader", false), "token", "expiry")
        compose.setContent {
            val listState = rememberLazyListState()
            NewsFeedScreen(
                state, session, listState,
                onCategory = {}, onSearchFilter = {}, onScope = {}, onSources = { _, _ -> },
                onRefresh = {}, onRetry = {}, onLoadMore = {}, onLoadMoreSearch = {}, onRetrySearch = {},
                onSearchOpen = {}, onSearchInput = {}, onSearchSubmit = {}, onSearchClose = {},
                onSavedOpen = {}, onArticle = { selectedId = it }, onLogin = {}, onLogout = {}
            )
        }

        compose.onNodeWithText("정부, 정책 전격 추진").assertIsDisplayed().performClick()
        compose.onAllNodesWithText("분석 완료").assertCountEquals(0)
        compose.runOnIdle { assertEquals("article-1", selectedId) }
        compose.onNodeWithContentDescription("계정 메뉴").performClick()
        compose.onNodeWithText("reader").assertIsDisplayed()
    }

    @Test
    fun readerOmitsExternalOriginalLinkAndKeepsArticleBody() {
        setSummaryReader(summaryArticle("reader-original-link", "기사 본문입니다."), emptyList())
        compose.onNodeWithText("원 기사 바로가기").assertDoesNotExist()
        compose.onNodeWithText("기사 본문입니다.").assertExists()
    }

    @Test
    fun profileHidesGeneratedSocialUsernameAndGuestPromptForSignedInAccount() {
        val session = mutableStateOf(AppSession(
            NewsUser("social-user", null, "reader_0123456789abcdefabcd", false),
            "token", "expiry"
        ))
        compose.setContent {
            PortalProfileScreen(
                session = session.value,
                analysisEnabled = false, onAnalysisEnabled = {},
                scrollHapticsEnabled = false, onScrollHaptics = {},
                onLogin = {}, onTutorial = {}, onLogout = {}, onSources = {},
                appearanceMode = AppearanceMode.SYSTEM, onAppearance = {}, onAuthMethods = {}
            )
        }

        compose.onNodeWithText("내 계정").assertIsDisplayed()
        compose.onNodeWithTag("profile-default-avatar").assertIsDisplayed()
        compose.onNodeWithText("내").assertDoesNotExist()
        compose.onNodeWithText("저장한 기사와 구독이 이 계정에 연결돼 있어요.").assertDoesNotExist()
        compose.onNodeWithText("reader_0123456789abcdefabcd").assertDoesNotExist()
        compose.onNodeWithText("로그인하면 구독과 저장 목록을 동기화할 수 있어요.").assertDoesNotExist()
        compose.onNodeWithText("로그인 방법").assertIsDisplayed()
        compose.onNodeWithTag("default-analysis-setting").assertIsDisplayed().assertIsOff()

        compose.runOnIdle {
            session.value = session.value.copy(user = session.value.user.copy(email = "social@example.com"))
        }
        compose.onNodeWithText("내 계정").assertIsDisplayed()
        compose.onNodeWithText("social@example.com").assertIsDisplayed()
        compose.onNodeWithText("reader_0123456789abcdefabcd").assertDoesNotExist()
    }

    @Test
    fun profilePreservesChosenUsernameAndEmail() {
        compose.setContent {
            PortalProfileScreen(
                session = AppSession(NewsUser("user", "reader@example.com", "승민", false), "token", "expiry"),
                analysisEnabled = false, onAnalysisEnabled = {},
                scrollHapticsEnabled = false, onScrollHaptics = {},
                onLogin = {}, onTutorial = {}, onLogout = {}, onSources = {},
                appearanceMode = AppearanceMode.SYSTEM, onAppearance = {}
            )
        }
        compose.onNodeWithText("승민").assertIsDisplayed()
        compose.onNodeWithText("승").assertIsDisplayed()
        compose.onNodeWithTag("profile-default-avatar").assertDoesNotExist()
        compose.onNodeWithText("reader@example.com").assertIsDisplayed()
        compose.onNodeWithText("내 계정").assertDoesNotExist()
    }

    @Test
    fun guestProfileRetainsSignInGuidance() {
        compose.setContent {
            PortalProfileScreen(
                session = null,
                analysisEnabled = false, onAnalysisEnabled = {},
                scrollHapticsEnabled = false, onScrollHaptics = {},
                onLogin = {}, onTutorial = {}, onLogout = {}, onSources = {},
                appearanceMode = AppearanceMode.SYSTEM, onAppearance = {}
            )
        }

        compose.onNodeWithText("FrameLESS 게스트").assertIsDisplayed()
        compose.onNodeWithTag("profile-default-avatar").assertIsDisplayed()
        compose.onNodeWithText("로그인하면 구독과 저장 목록을 동기화할 수 있어요.").assertIsDisplayed()
        compose.onNodeWithText("로그인 또는 회원가입").assertIsDisplayed()
    }

    @Test
    fun profileTogglesDefaultAnalysisInlineWithoutChangingVibration() {
        val enabled = mutableStateOf(true)
        val vibration = mutableStateOf(false)
        val session = mutableStateOf<AppSession?>(null)
        compose.setContent {
            PortalProfileScreen(
                session = session.value,
                analysisEnabled = enabled.value,
                onAnalysisEnabled = { enabled.value = it },
                scrollHapticsEnabled = vibration.value,
                onScrollHaptics = { vibration.value = it },
                onLogin = {}, onTutorial = {}, onLogout = {}, onSources = {},
                appearanceMode = AppearanceMode.SYSTEM, onAppearance = {}
            )
        }

        val analysis = compose.onNodeWithTag("default-analysis-setting")
        val haptics = compose.onNodeWithTag("scroll-haptics-setting")
        analysis.assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText("MY").assertIsDisplayed()
        haptics.assertIsOff()
        compose.runOnIdle {
            session.value = AppSession(NewsUser("user", null, "reader", false), "token", "expiry")
        }
        analysis.assertIsOff().performClick().assertIsOn()
        haptics.assertIsOff()
    }

    @Test
    fun feedWithAnotherPageOffersMoreArticlesButton() {
        var loadMoreCalls = 0
        val state = NewsFeedState(
            publishers = listOf(publisher),
            items = (1..20).map { n ->
                ArticleSummary("article-$n", publisher, "기사 $n", NewsCategory.POLITICS,
                    "2026-10-31T12:00:00+09:00", StoredAnalysisState.READY)
            },
            nextCursor = "next"
        )
        compose.setContent {
            val listState = rememberLazyListState()
            NewsFeedScreen(
                state, null, listState,
                onCategory = {}, onSearchFilter = {}, onScope = {}, onSources = { _, _ -> },
                onRefresh = {}, onRetry = {}, onLoadMore = { loadMoreCalls += 1 }, onLoadMoreSearch = {},
                onRetrySearch = {}, onSearchOpen = {}, onSearchInput = {}, onSearchSubmit = {},
                onSearchClose = {}, onSavedOpen = {}, onArticle = {}, onLogin = {}, onLogout = {}
            )
        }

        // LazyColumn only composes nearby rows, so reveal the pagination row by index first.
        compose.onNodeWithTag("feed-list").performScrollToIndex(21)
        compose.onNodeWithText("기사 더 보기").performClick()
        compose.runOnIdle { assertTrue(loadMoreCalls >= 1) }
    }

    @Test
    fun normalFeedPullRefreshesWithoutAHeaderButton() {
        var refreshCalls = 0
        val state = NewsFeedState(
            publishers = listOf(publisher),
            items = listOf(
                ArticleSummary(
                    "article-refresh", publisher, "당겨서 갱신할 기사", NewsCategory.POLITICS,
                    "2026-10-31T12:00:00+09:00", StoredAnalysisState.READY
                )
            )
        )
        compose.setContent {
            NewsFeedScreen(
                state, null, rememberLazyListState(),
                onCategory = {}, onSearchFilter = {}, onScope = {}, onSources = { _, _ -> },
                onRefresh = { refreshCalls += 1 }, onRetry = {}, onLoadMore = {},
                onLoadMoreSearch = {}, onRetrySearch = {}, onSearchOpen = {},
                onSearchInput = {}, onSearchSubmit = {}, onSearchClose = {}, onSavedOpen = {},
                onArticle = {}, onLogin = {}, onLogout = {}
            )
        }

        compose.onAllNodesWithText("새로고침").assertCountEquals(0)
        compose.onNodeWithTag("feed-list").performTouchInput {
            swipeDown(startY = 80f, endY = height * 0.8f, durationMillis = 500)
        }
        compose.runOnIdle { assertEquals(1, refreshCalls) }
    }

    @Test
    fun savedUsesPullRefreshAndEdgeSwipeBack() {
        var refreshCalls = 0
        var backCalls = 0
        val item = ArticleSummary(
            "saved-article", publisher, "저장한 기사", NewsCategory.POLITICS,
            "2026-10-31T12:00:00+09:00", StoredAnalysisState.READY
        )
        compose.setContent {
            NewsSavedScreen(
                state = SavedArticlesState(items = listOf(item)),
                listState = rememberLazyListState(),
                onBack = { backCalls += 1 },
                onRefresh = { refreshCalls += 1 },
                onRetry = {}, onLoadMore = {}, onArticle = {}
            )
        }

        compose.onAllNodesWithText("새로고침").assertCountEquals(0)
        compose.onNodeWithTag("saved-list").performTouchInput {
            swipeDown(startY = 80f, endY = height * 0.8f, durationMillis = 500)
        }
        compose.runOnIdle { assertEquals(1, refreshCalls) }

        compose.onNodeWithTag("saved-screen").performTouchInput {
            swipe(
                start = Offset(width * 0.35f, centerY),
                end = Offset(width * 0.85f, centerY),
                durationMillis = 350
            )
        }
        compose.runOnIdle { assertEquals(0, backCalls) }

        compose.onNodeWithTag("saved-screen").performTouchInput {
            swipe(
                start = Offset(1f, centerY),
                end = Offset(width * 0.65f, centerY),
                durationMillis = 350
            )
        }
        compose.runOnIdle { assertEquals(1, backCalls) }
    }

    @Test
    fun feedScopeUsesSingleSelectionRadioOptions() {
        var selectedScope: FeedScope? = null
        val state = NewsFeedState(
            publishers = listOf(publisher.copy(isFollowed = true)),
            scope = FeedScope.ALL
        )
        val session = AppSession(NewsUser("u1", "reader@example.com", "reader", false), "token", "expiry")
        compose.setContent {
            NewsFeedScreen(
                state, session, rememberLazyListState(),
                onCategory = {}, onSearchFilter = {}, onScope = { selectedScope = it }, onSources = { _, _ -> },
                onRefresh = {}, onRetry = {}, onLoadMore = {}, onLoadMoreSearch = {}, onRetrySearch = {},
                onSearchOpen = {}, onSearchInput = {}, onSearchSubmit = {}, onSearchClose = {},
                onSavedOpen = {}, onArticle = {}, onLogin = {}, onLogout = {}
            )
        }

        compose.onNodeWithContentDescription("정치 섹션").assertIsDisplayed()
        compose.onNodeWithContentDescription("사회 섹션").assertIsDisplayed()
        val politicsWidth = compose.onNodeWithContentDescription("정치 섹션")
            .fetchSemanticsNode().boundsInRoot.width
        val societyWidth = compose.onNodeWithContentDescription("사회 섹션")
            .fetchSemanticsNode().boundsInRoot.width
        assertEquals(politicsWidth, societyWidth, 0.5f)
        compose.onNodeWithText("최신  ⌄").performClick()
        compose.onNodeWithContentDescription("최신 피드").assertIsSelected()
        compose.onNodeWithContentDescription("팔로잉 피드").assertIsNotSelected().performClick()
        compose.runOnIdle { assertEquals(FeedScope.FOLLOWING, selectedScope) }
    }

    @Test
    fun authFormDismissesKeyboardWhenTheUserTapsOrdinaryContent() {
        compose.setContent {
            LoginScreen(
                identifier = "",
                password = "",
                loading = false,
                error = null,
                onIdentifier = {},
                onPassword = {},
                onLogin = {},
                onRegister = {}
            )
        }

        val identifier = compose.onNodeWithText("이메일 또는 사용자 이름")
        identifier.performClick().assertIsFocused()
        compose.onNodeWithText("다른 보도를\n함께 읽는 뉴스")
            .performTouchInput { click() }
        identifier.assertIsNotFocused()
    }

    @Test
    fun zeroResultSearchOffersOnlyARegularSearchRecovery() {
        val state = NewsFeedState(
            publishers = listOf(publisher),
            isSearchOpen = true,
            searchInput = "없는 기사",
            activeSearchQuery = "없는 기사",
            searchSections = mapOf(
                SearchFilter.ALL to SearchSectionState(filter = SearchFilter.ALL)
            )
        )
        val session = AppSession(NewsUser("u1", "reader@example.com", "reader", false), "token", "expiry")
        compose.setContent {
            NewsFeedScreen(
                state, session, rememberLazyListState(),
                onCategory = {}, onSearchFilter = {}, onScope = {}, onSources = { _, _ -> },
                onRefresh = {}, onRetry = {}, onLoadMore = {}, onLoadMoreSearch = {}, onRetrySearch = {},
                onSearchOpen = {}, onSearchInput = {}, onSearchSubmit = {}, onSearchClose = {},
                onSavedOpen = {}, onArticle = {}, onLogin = {}, onLogout = {}
            )
        }

        compose.onNodeWithText("검색 결과가 없어요").assertIsDisplayed()
        compose.onNodeWithText("기사 링크로 분석하기").assertDoesNotExist()
        compose.onNodeWithText("검색어 다시 입력").assertDoesNotExist()
        compose.onNodeWithContentDescription("기사 검색어").assertIsDisplayed()
        compose.onNodeWithContentDescription("검색어 지우기").assertIsDisplayed()
    }

    @Test
    fun searchUsesAllPoliticsAndSocietyFiltersWithoutCountBadges() {
        val politics = ArticleSummary(
            "politics-1", publisher, "정치 검색 결과", NewsCategory.POLITICS,
            "2026-11-05T12:00:00+09:00", StoredAnalysisState.READY
        )
        val society = ArticleSummary(
            "society-1", publisher, "사회 검색 결과", NewsCategory.SOCIETY,
            "2026-11-05T11:00:00+09:00", StoredAnalysisState.READY
        )
        val state = mutableStateOf(NewsFeedState(
            publishers = listOf(publisher),
            isSearchOpen = true,
            searchInput = "검색어",
            activeSearchQuery = "검색어",
            searchSections = mapOf(
                SearchFilter.ALL to SearchSectionState(
                    SearchFilter.ALL, listOf(politics, society), totalCount = 10
                ),
                SearchFilter.POLITICS to SearchSectionState(
                    SearchFilter.POLITICS, emptyList(), totalCount = 0
                ),
                SearchFilter.SOCIETY to SearchSectionState(
                    SearchFilter.SOCIETY, listOf(society), totalCount = 3
                )
            )
        ))
        val session = AppSession(
            NewsUser("u1", "reader@example.com", "reader", false), "token", "expiry"
        )
        compose.setContent {
            NewsFeedScreen(
                state.value, session, rememberLazyListState(),
                onCategory = {},
                onSearchFilter = { state.value = state.value.copy(searchFilter = it) },
                onScope = {}, onSources = { _, _ -> },
                onRefresh = {}, onRetry = {}, onLoadMore = {}, onLoadMoreSearch = {}, onRetrySearch = {},
                onSearchOpen = {}, onSearchInput = {}, onSearchSubmit = {}, onSearchClose = {},
                onSavedOpen = {}, onArticle = {}, onLogin = {}, onLogout = {}
            )
        }

        compose.onNodeWithContentDescription("전체 검색 필터").assertIsDisplayed()
        compose.onNodeWithContentDescription("정치 검색 필터").assertIsDisplayed()
        compose.onNodeWithContentDescription("사회 검색 필터").assertIsDisplayed()
        compose.onNodeWithText("정치 검색 결과").assertIsDisplayed()
        compose.onNodeWithText("사회 검색 결과").assertIsDisplayed()
        compose.onAllNodesWithText("7").assertCountEquals(0)
        compose.onAllNodesWithText("3").assertCountEquals(0)
        compose.onNodeWithContentDescription("기사 검색어").assertIsFocused()

        compose.onNodeWithContentDescription("정치 검색 필터").performClick()
        compose.onNodeWithContentDescription("기사 검색어").assertIsNotFocused()
        compose.onNodeWithText("정치 분야에는 일치하는 기사가 없어요.").assertIsDisplayed()
        compose.onNodeWithText("전체 검색 결과 보기").assertIsDisplayed().performClick()
        compose.onNodeWithText("정치 검색 결과").assertIsDisplayed()
        compose.onNodeWithText("사회 검색 결과").assertIsDisplayed()

        compose.onNodeWithContentDescription("사회 검색 필터").performClick()
        compose.onNodeWithText("사회 검색 결과").assertIsDisplayed()
        compose.onAllNodesWithText("정치 검색 결과").assertCountEquals(0)
    }

    @Test
    fun readerKeepsArticleReadableAndAnalysisToggleActionableWithoutFindings() {
        var analysisEnabled = true
        val article = ArticleDetail(
            "article-1", publisher, "정부, 정책 전격 추진", "기사 전문입니다.",
            NewsCategory.POLITICS, "2026-10-31T12:00:00+09:00",
            "https://example.com/article-1", StoredAnalysisState.READY
        )
        val state = ArticleReaderState(
            articleId = article.id,
            article = article,
            analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "reviewed-v1", emptyList()),
            analysisEnabled = true
        )
        compose.setContent {
            NewsReaderScreen(
                state = remember { state },
                onBack = {}, onRetry = {}, onAnalysisEnabled = { analysisEnabled = it },
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        compose.onNodeWithText("기사 전문입니다.").assertIsDisplayed()
        compose.onNodeWithText("분석은 완료되었지만 현재 표시할 표현 특징을 확인하지 못했어요.")
            .assertIsDisplayed()
        compose.onNodeWithContentDescription("표현 분석 표시").performClick()
        compose.runOnIdle { assertFalse(analysisEnabled) }
    }

    @Test
    fun comparisonTargetKeepsMarkedContextWithoutExtraNavigationNotice() {
        val body = "조선비즈는 통상 약 12시간 머물렀다고 전했다."
        val marker = "통상 약 12시간"
        val markerStart = body.indexOf(marker)
        val article = ArticleDetail(
            "comparison-article", publisher, "비교 기사", body,
            NewsCategory.SOCIETY, "2026-11-15T09:00:00+09:00",
            "https://example.com/comparison-article", StoredAnalysisState.READY
        )
        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(
                    articleId = article.id,
                    article = article,
                    analysis = ArticleAnalysisUi(
                        StoredAnalysisState.READY, "reviewed-v1", emptyList()
                    ),
                    analysisEnabled = true,
                    comparisonFocus = ReaderFocus(
                        "BODY", TextRange(markerStart, markerStart + marker.length)
                    )
                ),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        compose.onAllNodesWithText("비교 기사에서 이어 읽는 중").assertCountEquals(0)
        compose.onAllNodesWithText("확인한 표현을 본문에 표시했어요.").assertCountEquals(0)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(body).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("The exact comparison marker stays styled", layouts.single().layoutInput.text.spanStyles.any {
            it.start == markerStart && it.end == markerStart + marker.length
        })
        compose.onNodeWithText("이 기사의 별도 표현 분석은 없어요.").assertIsDisplayed()
        compose.onAllNodesWithText("분석은 완료되었지만", substring = true).assertCountEquals(0)
    }

    @Test
    fun comparisonTargetWaitsForLayoutBeforeScrollingToFocusedPassage() {
        val prefix = List(60) { "앞부분 기사 문장입니다." }.joinToString("\n\n")
        val marker = "비교에서 확인한 표현"
        val body = "$prefix\n\n마지막에 $marker 이 있습니다."
        val markerStart = body.indexOf(marker)
        val article = ArticleDetail(
            "long-comparison-article", publisher, "긴 비교 기사", body,
            NewsCategory.SOCIETY, "2026-11-15T09:00:00+09:00",
            "https://example.com/long-comparison-article", StoredAnalysisState.READY
        )
        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(
                    articleId = article.id,
                    article = article,
                    analysis = ArticleAnalysisUi(
                        StoredAnalysisState.READY, "reviewed-v1", emptyList()
                    ),
                    analysisEnabled = true,
                    comparisonFocus = ReaderFocus(
                        "BODY", TextRange(markerStart, markerStart + marker.length)
                    )
                ),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        compose.waitForIdle()
        compose.onAllNodesWithText("비교 기사에서 이어 읽는 중").assertCountEquals(0)
        compose.onNodeWithText(body).assertIsDisplayed()
    }

    @Test
    fun analysisToggleAddsMarkersWithoutMovingArticleContent() {
        val body = "빠르게 확장했다."
        val marker = "빠르게"
        val article = ArticleDetail(
            "article-stable-toggle", publisher, "사업 확장", body,
            NewsCategory.POLITICS, "2026-10-31T12:00:00+09:00",
            "https://example.com/article-stable-toggle", StoredAnalysisState.READY
        )
        val finding = FindingUi(
            id = "finding-stable-toggle",
            categories = listOf("D"),
            scope = "BODY",
            sentenceRange = TextRange(0, body.length),
            sentenceText = body,
            markerRange = TextRange(0, marker.length),
            markerText = marker,
            explanation = "확장 속도를 강조해요.",
            comparisonOverview = "",
            comparisons = emptyList()
        )
        val analysisEnabled = mutableStateOf(false)
        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(
                    articleId = article.id,
                    article = article,
                    analysis = ArticleAnalysisUi(
                        StoredAnalysisState.READY, "reviewed-v1", listOf(finding)
                    ),
                    analysisEnabled = analysisEnabled.value
                ),
                onBack = {}, onRetry = {},
                onAnalysisEnabled = { analysisEnabled.value = it },
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        val bodyNode = compose.onNodeWithText(body)
        val topBefore = bodyNode.fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithContentDescription("표현 분석 표시").performClick()
        compose.waitForIdle()

        assertEquals(topBefore, bodyNode.fetchSemanticsNode().boundsInRoot.top)
        compose.onAllNodesWithText("밑줄 친 표현을 누르면", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun analysisToggleAtArticleBottomKeepsScrollRangeAndOffsetWhenDockHides() {
        val paragraphs = (0 until 28).map { index ->
            if (index == 0) {
                "문단 $index 에서는 중요한 표현을 사용한 기사의 맥락을 설명합니다."
            } else {
                "문단 $index 에서는 사용자가 계속 읽을 수 있도록 충분히 긴 기사 내용을 설명합니다."
            }
        }
        val body = paragraphs.joinToString("\n\n")
        val marker = "중요한 표현"
        val markerStart = body.indexOf(marker)
        val article = ArticleDetail(
            "article-stable-dock-toggle", publisher, "하단 스크롤 위치 고정", body,
            NewsCategory.POLITICS, "2026-12-06T00:00:00+09:00",
            "https://example.com/article-stable-dock-toggle", StoredAnalysisState.READY
        )
        val finding = FindingUi(
            id = "finding-stable-dock-toggle",
            categories = listOf("D"),
            scope = "BODY",
            sentenceRange = TextRange(markerStart, markerStart + marker.length),
            sentenceText = marker,
            markerRange = TextRange(markerStart, markerStart + marker.length),
            markerText = marker,
            explanation = "표현의 차이를 설명해요.",
            comparisonOverview = "",
            comparisons = emptyList()
        )
        val readerState = mutableStateOf(
            ArticleReaderState(
                articleId = article.id,
                article = article,
                analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "reviewed-v1", listOf(finding)),
                analysisEnabled = true
            )
        )
        compose.setContent {
            NewsReaderScreen(
                state = readerState.value,
                onBack = {}, onRetry = {},
                onAnalysisEnabled = { enabled ->
                    readerState.value = readerState.value.copy(analysisEnabled = enabled)
                },
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        compose.waitForIdle()
        compose.onNodeWithTag("analysis-annotation-dock").assertIsDisplayed()
        val reader = compose.onNodeWithTag("article-reader-scroll")
        repeat(32) {
            val range = reader.fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange]
            if (range.value() < range.maxValue()) {
                reader.performTouchInput { swipeUp(durationMillis = 100) }
                compose.waitForIdle()
            }
        }
        val before = reader.fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
        // Axis-range values are live lambdas; snapshot their numbers before recomposition.
        val beforeMax = before.maxValue()
        val beforeOffset = before.value()
        assertTrue("The article must be scrollable", beforeMax > 0f)
        assertEquals(beforeMax, beforeOffset, 0.5f)

        compose.onNodeWithContentDescription("표현 분석 표시").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("analysis-annotation-dock").assertDoesNotExist()
        val after = reader.fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(beforeMax, after.maxValue(), 0.5f)
        assertEquals(beforeOffset, after.value(), 0.5f)

        compose.onNodeWithContentDescription("표현 분석 표시").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("analysis-annotation-dock").assertIsDisplayed()
        val restored = reader.fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(beforeMax, restored.maxValue(), 0.5f)
        assertEquals(beforeOffset, restored.value(), 0.5f)
    }

    @Test
    fun sourceOnlyMarkerTapsAcknowledgeWithoutOpeningDetails() {
        val body = "위원회는 중징계를 결정했다."
        val marker = "중징계"
        val finding = summaryFinding("selected", body, marker, emptyList())
        setSummaryReader(summaryArticle("tap-feedback", body), listOf(finding))
        val dock = compose.onNodeWithTag("analysis-annotation-dock")
        val bounds = dock.fetchSemanticsNode().boundsInRoot
        val initialColor = dock.captureToImage().toPixelMap()[5, 12]
        val text = compose.onNodeWithText(body)
        val textBounds = text.fetchSemanticsNode().boundsInRoot
        val layouts = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val target = layouts.single().getBoundingBox(body.indexOf(marker) + 1).center
        compose.mainClock.autoAdvance = false
        repeat(2) {
            text.performTouchInput { click(target) }
            compose.mainClock.advanceTimeBy(48)
            assertFalse("A repeated selection still acknowledges the tap", initialColor == dock.captureToImage().toPixelMap()[5, 12])
            compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
            compose.onNodeWithText("“$marker”").assertIsDisplayed()
            assertEquals(bounds, dock.fetchSemanticsNode().boundsInRoot)
            assertEquals(textBounds, text.fetchSemanticsNode().boundsInRoot)
            compose.mainClock.advanceTimeBy(400)
            assertEquals(initialColor, dock.captureToImage().toPixelMap()[5, 12])
        }
        compose.mainClock.autoAdvance = true
        compose.onAllNodesWithText("다른 보도", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
    }

    @Test
    fun expressionTapsOpenExactComparisonRegardlessOfCurrentSelection() {
        val body = "위원회는 중징계를 결정했다. 결정은 신속했다."
        val article = summaryArticle("direct-comparison", body).copy(title = "정책을 강행했다")
        val titleFinding = summaryFinding("title", article.title, "강행했다", listOf(
            summaryComparison("kbs", "KBS", "정책을 추진했다.", "추진했다")
        ), overview = "제목 표현의 비교입니다.").copy(scope = "TITLE")
        val bodyFinding = summaryFinding("body", body, "신속했다", listOf(
            summaryComparison("mbc", "MBC", "결정은 졸속이었다.", "졸속이었다")
        ), overview = "본문 표현의 비교입니다.")
        setSummaryReader(article, listOf(titleFinding, bodyFinding))
        val sourceBounds = compose.onNodeWithText(body).fetchSemanticsNode().boundsInRoot
        val dockBounds = compose.onNodeWithTag("analysis-annotation-dock").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("“강행했다”").assertIsDisplayed()

        for ((text, finding) in listOf(body to bodyFinding, body to bodyFinding,
                                      article.title to titleFinding, article.title to titleFinding)) {
            tapReaderText(text, finding.markerText)
            compose.onNodeWithText("다른 보도와 비교").assertIsDisplayed()
            compose.onNodeWithTag("comparison-inline-detail").assertDoesNotExist()
            compose.onNodeWithTag("comparison-current-explanation").assertTextEquals(finding.explanation)
            compose.onNodeWithContentDescription("비교 상세 닫기").performClick()
            compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
            compose.onNodeWithText("“${finding.markerText}”").assertIsDisplayed()
            assertEquals(sourceBounds, compose.onNodeWithText(body).fetchSemanticsNode().boundsInRoot)
            assertEquals(dockBounds, compose.onNodeWithTag("analysis-annotation-dock").fetchSemanticsNode().boundsInRoot)
        }
    }

    @Test
    fun plainTextAndDisabledAnalysisDoNotOpenComparisons() {
        val body = "위원회가 결정을 발표했다. 결정은 신속했다."
        val article = summaryArticle("plain-text", body)
        val finding = summaryFinding("body", body, "신속했다", listOf(
            summaryComparison("mbc", "MBC", "결정은 졸속이었다.", "졸속이었다")
        ))
        val enabled = mutableStateOf(true)
        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(articleId = article.id, article = article,
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "test", listOf(finding)),
                    analysisEnabled = enabled.value),
                onBack = {}, onRetry = {}, onAnalysisEnabled = { enabled.value = it },
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }
        tapReaderText(body, "위원회")
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
        compose.onNodeWithContentDescription("표현 분석 표시").performClick()
        tapReaderText(body, "신속했다")
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
        compose.onNodeWithTag("analysis-annotation-dock").assertDoesNotExist()
    }

    @Test
    fun coachExpressionTapAdvancesToTheVisibleComparisonStep() {
        val body = "위원회는 결정을 강행했다."
        val article = summaryArticle("coach-direct-comparison", body)
        val finding = summaryFinding("body", body, "강행했다", listOf(
            summaryComparison("kbs", "KBS", "위원회가 결정을 내렸다.", "내렸다")
        ))
        val step = mutableStateOf<ReaderCoachStep?>(ReaderCoachStep.TAP_FINDING)
        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(articleId = article.id, article = article,
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "test", listOf(finding))),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null,
                coach = ReaderCoachUi(step = step.value,
                    onFindingOpened = { if (step.value == ReaderCoachStep.TAP_FINDING) step.value = ReaderCoachStep.ANNOTATION_DOCK },
                    onAnnotationNext = { if (step.value == ReaderCoachStep.ANNOTATION_DOCK) step.value = if (it) ReaderCoachStep.COMPARISON else null },
                    onFinish = { step.value = null })
            )
        }
        compose.onNodeWithText("보라색 글씨를 눌러 보세요").assertIsDisplayed()
        tapReaderText(body, finding.markerText)
        compose.runOnIdle { assertEquals(ReaderCoachStep.COMPARISON, step.value) }
        compose.onNodeWithText("다른 보도와 비교").assertIsDisplayed()
        compose.onNodeWithText("3 / 3").assertIsDisplayed()
        compose.onAllNodesWithText("여기서 차이를 알려 드려요").assertCountEquals(0)
        compose.onNodeWithContentDescription("비교 상세 닫기").performClick()
        compose.runOnIdle { step.value = ReaderCoachStep.TAP_FINDING }
        compose.onNodeWithText("다음").performClick()
        compose.runOnIdle { assertEquals(ReaderCoachStep.ANNOTATION_DOCK, step.value) }
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
        compose.onNodeWithText("다음").performClick()
        compose.runOnIdle { assertEquals(ReaderCoachStep.COMPARISON, step.value) }
        compose.onNodeWithText("다른 보도와 비교").assertIsDisplayed()
    }

    private fun tapReaderText(text: String, fragment: String) {
        val node = compose.onNodeWithText(text)
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val position = layouts.single().getBoundingBox(text.indexOf(fragment)).center
        node.performTouchInput { click(position) }
    }

    @Test
    fun readerAnnotationOpensFullComparisonDetail() {
        val body = "빠르게 확장했다"
        val targetBody = "회사는 사업 영역을 넓히고 있다."
        val targetMarker = "넓히고 있다"
        val targetStart = targetBody.indexOf(targetMarker)
        val comparison = ComparisonArticleUi(
            articleId = "comparison-1",
            publisher = publisher,
            title = "사업 영역 확장",
            publishedAt = "2026-10-31T13:00:00+09:00",
            originalUrl = "https://example.com/comparison-1",
            body = targetBody,
            evidence = listOf(ComparisonEvidenceUi(
                scope = "BODY",
                sentenceRange = TextRange(0, targetBody.length),
                sentenceText = targetBody,
                markerRange = TextRange(targetStart, targetStart + targetMarker.length),
                markerText = targetMarker,
                owner = "REPORTER",
                speakerLabel = null,
                summary = "속도를 평가하지 않고 확장 상태를 서술해요."
            ))
        )
        val secondBody = "회사는 사업 영역을 확대하고 있다."
        val secondMarker = "확대하고 있다"
        val secondStart = secondBody.indexOf(secondMarker)
        val secondComparison = ComparisonArticleUi(
            articleId = "comparison-2",
            publisher = PublisherItem("mbc", "MBC", null),
            title = "사업 영역 확대",
            publishedAt = "2026-10-31T14:00:00+09:00",
            originalUrl = "https://example.com/comparison-2",
            body = secondBody,
            evidence = listOf(ComparisonEvidenceUi(
                scope = "BODY",
                sentenceRange = TextRange(0, secondBody.length),
                sentenceText = secondBody,
                markerRange = TextRange(secondStart, secondStart + secondMarker.length),
                markerText = secondMarker,
                owner = "REPORTER",
                speakerLabel = null,
                summary = "확장 상태를 중립적으로 서술해요."
            ))
        )
        val finding = FindingUi(
            id = "finding-1",
            categories = listOf("D"),
            scope = "BODY",
            sentenceRange = TextRange(0, body.length),
            sentenceText = body,
            markerRange = TextRange(0, body.length),
            markerText = body,
            explanation = "확장 속도를 강조하는 표현이에요.",
            comparisonOverview = "한 기사는 빠른 확장을 강조하지만 다른 두 기사는 확장 상태를 중립적으로 전해요.",
            comparisons = listOf(comparison, secondComparison)
        )
        val article = ArticleDetail(
            "article-1", publisher, "사업 확장 소식", body,
            NewsCategory.POLITICS, "2026-10-31T12:00:00+09:00",
            "https://example.com/article-1", StoredAnalysisState.READY
        )
        val state = ArticleReaderState(
            articleId = article.id,
            article = article,
            analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "reviewed-v1", listOf(finding)),
            analysisEnabled = true
        )
        var openedComparison: ComparisonArticleUi? = null
        compose.setContent {
            NewsReaderScreen(
                state = remember { state },
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null,
                onOpenComparisonArticle = { article, _, _ -> openedComparison = article }
            )
        }

        compose.onNodeWithTag("analysis-annotation-dock").assertIsDisplayed()
        compose.onNodeWithText("“$body”").assertIsDisplayed()
        compose.onNodeWithText("다른 보도 2곳", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)

        compose.onNodeWithText("다른 보도 2곳", substring = true).performClick()
        compose.onNodeWithText("다른 보도와 비교").assertIsDisplayed()
        compose.onNodeWithContentDescription("비교 상세 닫기").assertIsDisplayed()
        compose.onAllNodesWithText(finding.comparisonOverview).assertCountEquals(0)
        compose.onAllNodesWithText("기자 표현").assertCountEquals(0)
        compose.onNodeWithTag("comparison-inline-detail").assertDoesNotExist()
        compose.onNodeWithTag("comparison-row-comparison-1").performScrollTo().performClick()
        compose.onNodeWithText("속도를 평가하지 않고 확장 상태를 서술해요.").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("1 / 2").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("다음 비교 기사").assertCountEquals(0)
        compose.onNodeWithText("사업 영역 확장").assertIsDisplayed()

        // Each peer row opens only that outlet's detail.
        compose.onNodeWithText(secondMarker).performClick()
        compose.onNodeWithText("사업 영역 확대").assertIsDisplayed()
        compose.onAllNodesWithText(finding.comparisonOverview).assertCountEquals(0)
        compose.onNodeWithText(targetMarker).performClick()
        compose.onNodeWithText("사업 영역 확장").assertIsDisplayed()

        compose.onNodeWithContentDescription("비교 상세 닫기").performClick()
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
        compose.onNodeWithTag("analysis-annotation-dock").assertIsDisplayed()

        compose.onNodeWithText("다른 보도 2곳", substring = true).performClick()
        compose.onNodeWithTag("comparison-row-comparison-1").performScrollTo().performClick()
        compose.onNodeWithText("이 기사 읽기").performScrollTo().performClick()
        compose.waitUntil { openedComparison != null }
        assertEquals("comparison-1", openedComparison?.articleId)
        assertEquals(targetMarker, openedComparison?.evidence?.single()?.markerText)
    }

    @Test fun readerFlingSelectionEmitsHapticsAfterRelease() = assertFlingFeedback(enabled = true)

    @Test fun readerFlingKeepsSelectionWorkingWithVibrationOff() = assertFlingFeedback(enabled = false)

    private fun assertFlingFeedback(enabled: Boolean) {
        val paragraphs = (0 until 80).map { i -> "문단 $i 의 표현$i 을 차분히 읽으며 다른 보도와 비교합니다." }
        val body = paragraphs.joinToString("\n\n")
        val findings = (2 until 80 step 2).map { i ->
            val marker = "표현$i"
            val start = body.indexOf(marker)
            FindingUi("fling-$i", listOf("D"), "BODY", TextRange(start, start + marker.length), marker,
                TextRange(start, start + marker.length), marker, "표현 설명", "", emptyList())
        }
        val article = ArticleDetail("fling-haptics", publisher, "관성 스크롤 진동", body,
            NewsCategory.POLITICS, "2026-12-04T00:00:00Z", "https://example.com/fling", StoredAnalysisState.READY)
        val calls = mutableListOf<Int>()
        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(articleId = article.id, article = article,
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "fixture", findings)),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                savedPending = false, saveError = null, scrollHapticsEnabled = enabled,
                onScrollHaptic = { calls += it }
            )
        }
        compose.waitForIdle()
        assertTrue(calls.isEmpty()) // Layout and initial selection never vibrate.
        compose.mainClock.autoAdvance = false
        val reader = compose.onNodeWithTag("article-reader-scroll")
        reader.performTouchInput { swipeUp(durationMillis = 100) }
        val countAtRelease = calls.size
        val positionAtRelease = reader.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        repeat(45) { compose.mainClock.advanceTimeByFrame() }
        val positionAfterFling = reader.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue("The article keeps moving after release", positionAfterFling > positionAtRelease)
        compose.onAllNodesWithText("“표현2”").assertCountEquals(0)
        if (enabled) {
            assertTrue("Fling transitions emit feedback after release", calls.size > countAtRelease)
            assertTrue(calls.all { it == android.view.HapticFeedbackConstants.VIRTUAL_KEY })
        } else assertTrue("Selection changes without vibration when off", calls.isEmpty())
        // Stop the gesture and settle: idle frames must not duplicate feedback.
        repeat(180) { compose.mainClock.advanceTimeByFrame() }
        val settledCalls = calls.size
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        assertEquals(settledCalls, calls.size)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun readerKeepsFixedAnnotationDockAndUpdatesItDuringUserScroll() {
        val paragraphs = (0 until 24).map { index ->
            if (index in 2..20 && index % 2 == 0) {
                "문단 $index 에서는 강조표현$index 을 사용한 보도를 설명합니다."
            } else {
                "문단 $index 에서는 일반적인 기사 내용을 차분하게 설명합니다."
            }
        }
        val body = paragraphs.joinToString("\n\n")
        val comparison = summaryComparison(
            id = "auto-target",
            publisherName = "MBC",
            body = "다른 보도는 사업 영역을 넓히고 있다고 전했습니다.",
            marker = "넓히고 있다"
        )
        val findings = (2..20 step 2).map { index ->
            val marker = "강조표현$index"
            val start = body.indexOf(marker)
            FindingUi(
                id = "auto-$index",
                categories = listOf("D"),
                scope = "BODY",
                sentenceRange = TextRange(start, start + marker.length),
                sentenceText = marker,
                markerRange = TextRange(start, start + marker.length),
                markerText = marker,
                explanation = "강조된 표현이에요.",
                comparisonOverview = "두 기사가 확장 상태를 다르게 표현해요.",
                comparisons = listOf(comparison)
            )
        }
        val article = ArticleDetail(
            "auto-peek-article", publisher, "자동 분석 미리보기", body,
            NewsCategory.POLITICS, "2026-11-21T12:00:00+09:00",
            "https://example.com/auto-peek", StoredAnalysisState.READY
        )
        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(
                    articleId = article.id,
                    article = article,
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "reviewed-v1", findings),
                    analysisEnabled = true
                ),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        compose.waitForIdle()
        val dock = compose.onNodeWithTag("analysis-annotation-dock").assertIsDisplayed()
        val heightBefore = dock.fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithText("“강조표현2”").assertIsDisplayed()

        var changed = false
        repeat(10) {
            if (!changed) {
                compose.onNodeWithTag("article-reader-scroll").performTouchInput {
                    swipeUp(startY = centerY + 140f, endY = centerY - 140f, durationMillis = 350)
                }
                compose.waitForIdle()
                changed = (4..20 step 2).any { index ->
                    compose.onAllNodesWithText("“강조표현$index”")
                        .fetchSemanticsNodes().isNotEmpty()
                }
            }
        }
        assertTrue(changed)
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
        compose.waitUntil(timeoutMillis = 2_000) {
            (4..20 step 2).any { index ->
                compose.onAllNodesWithText("“강조표현$index”")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        assertEquals(heightBefore, dock.fetchSemanticsNode().boundsInRoot.height)
        compose.onNodeWithText("다른 보도 1곳", substring = true).assertIsDisplayed()
        val readerScroll = compose.onNodeWithTag("article-reader-scroll")
        repeat(20) {
            if (readerScroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() > 0f) {
                readerScroll.performTouchInput { swipeDown(durationMillis = 300) }
                compose.waitForIdle()
            }
        }
        assertEquals(0f, readerScroll.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value())
        compose.onNodeWithText("“강조표현2”").assertIsDisplayed()
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
    }

    @Test
    fun sourceOnlyFindingStaysInDockWithoutDetailAction() {
        val body = "지역별로 온도차가 있었다."
        val marker = "온도차가 있었다"
        val markerStart = body.indexOf(marker)
        val explanation = "서로 다른 반응을 온도차라는 평가적 표현으로 묶어 설명해요. " +
            "여러 지역의 복잡한 반응을 하나의 스펙트럼 위에 놓은 서술이라는 점을 " +
            "함께 확인할 수 있도록 추가 설명을 충분히 제공해요."
        val finding = FindingUi(
            id = "source-only",
            categories = listOf("E", "G"),
            scope = "BODY",
            sentenceRange = TextRange(0, body.length),
            sentenceText = body,
            markerRange = TextRange(markerStart, markerStart + marker.length),
            markerText = marker,
            explanation = explanation,
            comparisonOverview = "",
            comparisons = emptyList()
        )
        val article = ArticleDetail(
            "article-source-only", publisher, "지역별 반응", body,
            NewsCategory.SOCIETY, "2026-10-31T12:00:00+09:00",
            "https://example.com/source-only", StoredAnalysisState.READY
        )
        compose.setContent {
            NewsReaderScreen(
                state = remember {
                    ArticleReaderState(
                        articleId = article.id,
                        article = article,
                        analysis = ArticleAnalysisUi(
                            StoredAnalysisState.READY, "reviewed-v1", listOf(finding)
                        ),
                        analysisEnabled = true
                    )
                },
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        compose.onNodeWithTag("analysis-annotation-dock").assertIsDisplayed()
        compose.onNodeWithText(explanation).assertIsDisplayed()
        compose.onNodeWithText("평가·감정이 담긴 표현", substring = true).assertIsDisplayed()
        compose.onNodeWithText("확신·범주화가 드러나는 표현", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText("곳과 비교", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)

        compose.onNodeWithText("지역별 반응").performTouchInput { click() }
        compose.onNodeWithText("“$marker”").assertIsDisplayed()
    }

    @Test
    fun readerSnapshotRestoresThePreviouslySelectedFinding() {
        val body = "첫 표현을 사용했다. 이어서 둘째 표현을 사용했다."
        val first = summaryFinding("first", body, "첫 표현", emptyList())
        val second = summaryFinding("second", body, "둘째 표현", emptyList())
        val article = summaryArticle("restored-reader", body)

        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(
                    articleId = article.id,
                    article = article,
                    analysis = ArticleAnalysisUi(
                        StoredAnalysisState.READY, "reviewed-v1", listOf(first, second)
                    ),
                    analysisEnabled = true,
                    initialSelectedFindingId = second.id
                ),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        compose.onNodeWithTag("analysis-annotation-dock").assertIsDisplayed()
        compose.onNodeWithText("“둘째 표현”").assertIsDisplayed()
        compose.onAllNodesWithText("“첫 표현”").assertCountEquals(0)
    }

    private fun summaryComparison(
        id: String,
        publisherName: String,
        body: String,
        marker: String
    ): ComparisonArticleUi {
        val start = body.indexOf(marker)
        return ComparisonArticleUi(
            articleId = id,
            publisher = PublisherItem(id, publisherName, null),
            title = "$publisherName 비교 기사",
            publishedAt = "2026-11-18T10:00:00+09:00",
            originalUrl = "https://example.com/$id",
            body = body,
            evidence = listOf(ComparisonEvidenceUi(
                scope = "BODY",
                sentenceRange = TextRange(0, body.length),
                sentenceText = body,
                markerRange = TextRange(start, start + marker.length),
                markerText = marker,
                owner = "REPORTER",
                speakerLabel = null,
                summary = "같은 내용을 다른 말로 전해요."
            ))
        )
    }

    private fun summaryFinding(
        id: String,
        body: String,
        marker: String,
        comparisons: List<ComparisonArticleUi>,
        overview: String = "한 기사는 징계라고 쓰고 다른 기사는 중징계라고 전해요."
    ): FindingUi {
        val start = body.indexOf(marker)
        return FindingUi(
            id = id,
            categories = listOf("C", "D"),
            scope = "BODY",
            sentenceRange = TextRange(start, start + marker.length),
            sentenceText = marker,
            markerRange = TextRange(start, start + marker.length),
            markerText = marker,
            explanation = "$marker 표현의 특징이에요.",
            comparisonOverview = overview,
            comparisons = comparisons
        )
    }

    private fun summaryArticle(id: String, body: String) = ArticleDetail(
        id, publisher, "윤리위 징계 결정", body,
        NewsCategory.POLITICS, "2026-11-18T09:00:00+09:00",
        "https://example.com/$id", StoredAnalysisState.READY
    )

    private fun setSummaryReader(
        article: ArticleDetail,
        findings: List<FindingUi>,
        onOpenComparison: (ComparisonArticleUi) -> Unit = {}
    ) {
        compose.setContent {
            NewsReaderScreen(
                state = ArticleReaderState(
                    articleId = article.id,
                    article = article,
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "reviewed-v1", findings),
                    analysisEnabled = true
                ),
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null,
                onOpenComparisonArticle = { page, _, _ -> onOpenComparison(page) }
            )
        }
    }

    @Test
    fun readerOmitsTopComparisonPointsWithOrWithoutComparisons() {
        val body = "윤리위는 의장에게 징계를 내렸다. 결정은 신속했다."
        val first = summaryFinding("f1", body, "징계", listOf(
            summaryComparison("kbs", "KBS", "윤리위가 중징계를 결정했다.", "중징계")
        ))
        val other = summaryFinding("f2", body, "신속했다", listOf(
            summaryComparison("mbc", "MBC", "결정은 졸속이었다.", "졸속이었다")
        ))
        val article = summaryArticle("article-no-top-points", body)
        val state = mutableStateOf(ArticleReaderState(articleId = article.id, article = article))
        compose.setContent {
            NewsReaderScreen(
                state = state.value,
                onBack = {}, onRetry = {}, onAnalysisEnabled = {},
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }

        for (findings in listOf(listOf(first, other), listOf(first.copy(comparisons = emptyList())), emptyList())) {
            compose.runOnIdle {
                state.value = state.value.copy(
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "reviewed-v1", findings)
                )
            }
            compose.onNodeWithText(article.title).assertIsDisplayed()
            compose.onNodeWithText(body).assertIsDisplayed()
            compose.onAllNodesWithText("비교 포인트").assertCountEquals(0)
            compose.onAllNodesWithText("표현 비교 보기", substring = true).assertCountEquals(0)
            compose.onAllNodesWithText("연합뉴스  “징계”", substring = true).assertCountEquals(0)
            if (findings.isEmpty()) {
                compose.onNodeWithTag("analysis-annotation-dock").assertDoesNotExist()
            } else {
                compose.onNodeWithTag("analysis-annotation-dock").assertIsDisplayed().assertHeightIsEqualTo(118.dp)
                compose.onNodeWithText(first.explanation).assertIsDisplayed()
            }
        }
    }

    @Test
    fun readerHeaderStaysInPlaceWhenAnalysisArrivesAndToggles() {
        val body = "윤리위는 의장에게 징계를 내렸다."
        val article = summaryArticle("article-delayed-analysis", body)
        val finding = summaryFinding("f1", body, "징계", listOf(
            summaryComparison("kbs", "KBS", "윤리위가 중징계를 결정했다.", "중징계")
        ))
        val state = mutableStateOf(ArticleReaderState(
            articleId = article.id, article = article, isAnalysisLoading = true
        ))
        compose.setContent {
            NewsReaderScreen(
                state = state.value,
                onBack = {}, onRetry = {},
                onAnalysisEnabled = { enabled -> state.value = state.value.copy(analysisEnabled = enabled) },
                onToggleSaved = { _, _ -> }, savedPending = false, saveError = null
            )
        }
        val titleTop = compose.onNodeWithText(article.title).fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle {
            state.value = state.value.copy(
                isAnalysisLoading = false,
                analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "reviewed-v1", listOf(finding))
            )
        }
        assertEquals(titleTop, compose.onNodeWithText(article.title).fetchSemanticsNode().boundsInRoot.top, 0.5f)
        repeat(2) {
            compose.onNodeWithContentDescription("표현 분석 표시").performClick()
            assertEquals(titleTop, compose.onNodeWithText(article.title).fetchSemanticsNode().boundsInRoot.top, 0.5f)
            compose.onAllNodesWithText("비교 포인트").assertCountEquals(0)
            compose.onAllNodesWithText("표현 비교 보기", substring = true).assertCountEquals(0)
        }
    }

    @Test
    fun readerDockKeepsComparisonNavigationWithoutTopPoints() {
        val body = "윤리위는 의장에게 징계를 내렸다."
        val finding = summaryFinding("f1", body, "징계", listOf(
            summaryComparison("kbs", "KBS", "윤리위가 중징계를 결정했다.", "중징계"),
            summaryComparison("mbc", "MBC", "윤리위가 탈당권고를 의결했다.", "탈당권고")
        ))
        var opened: ComparisonArticleUi? = null
        setSummaryReader(summaryArticle("article-route", body), listOf(finding)) { opened = it }

        compose.onNodeWithText("다른 보도 2곳", substring = true).performClick()
        compose.onNodeWithText("다른 보도와 비교").assertIsDisplayed()
        compose.onNodeWithContentDescription("비교 상세 닫기").assertIsDisplayed()
        compose.onAllNodesWithText(finding.comparisonOverview).assertCountEquals(0)
        compose.onNodeWithContentDescription("MBC").assertIsDisplayed()
        // The fixed annotation dock remains visible behind the detail sheet by design.
        compose.onAllNodesWithText(finding.explanation).assertCountEquals(1)

        compose.onNodeWithContentDescription("비교 상세 닫기").performClick()
        compose.onAllNodesWithText("다른 보도와 비교").assertCountEquals(0)
        compose.onAllNodesWithText("비교 포인트").assertCountEquals(0)

        compose.onNodeWithText("다른 보도 2곳", substring = true).performClick()
        compose.onNodeWithText("이 기사 읽기").performClick()
        compose.waitUntil { opened != null }
        assertEquals("kbs", opened?.articleId)
    }
}
