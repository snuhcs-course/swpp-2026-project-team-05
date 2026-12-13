package com.swpp.team5.frameless.ui.screens

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelStore
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.swpp.team5.frameless.BuildConfig
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.FrameLESSApp
import com.swpp.team5.frameless.ui.viewmodel.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Real root navigation with in-memory services; never opens a provider or sends mail. */
class AuthEntryInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val models = ViewModelStore()
    private val service = GuestNews()
    private val credentials = GuestAuth()
    private lateinit var auth: AuthViewModel
    private lateinit var news: NewsViewModel
    private lateinit var tutorial: TutorialViewModel

    private fun start() {
        lateinit var appearance: AppearanceViewModel
        compose.runOnUiThread {
            auth = AuthViewModel(credentials)
            news = NewsViewModel(service)
            tutorial = TutorialViewModel(object : TutorialStore {
                override var introSeen = true
                override var readerCoachSeen = true
            })
            appearance = AppearanceViewModel(object : AppearanceStore { override var mode = AppearanceMode.LIGHT })
            models.put("auth", auth); models.put("news", news)
            models.put("tutorial", tutorial); models.put("appearance", appearance)
        }
        compose.setContent { FrameLESSApp(news, auth, tutorial, appearance) }
    }

    @After fun clearModels() { compose.runOnUiThread { models.clear() } }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun providers() {
        compose.onNodeWithTag("auth-social-GOOGLE").performScrollTo().assertIsDisplayed()
        if (BuildConfig.KAKAO_NATIVE_KEY.isNotBlank()) {
            compose.onNodeWithTag("auth-social-KAKAO").performScrollTo().assertIsDisplayed()
        } else compose.onNodeWithTag("auth-social-KAKAO").assertDoesNotExist()
    }

    @Test fun guestEntriesShareProvidersAndReturnToTheirOrigin() {
        start()
        compose.onNodeWithContentDescription("저장 탭").performClick()
        compose.onNodeWithText("회원가입", substring = false).performClick()
        providers()
        back()
        compose.onNodeWithText("저장한 기사를 한곳에서").assertIsDisplayed()
        compose.runOnIdle { assertNull(auth.pane) }

        compose.onNodeWithText("로그인", substring = false).performClick()
        compose.onNodeWithText("회원가입", substring = false).performScrollTo().performClick()
        providers()
        back()
        compose.runOnIdle { assertEquals(AuthPane.LOGIN, auth.pane) }
        back()
        compose.onNodeWithText("저장한 기사를 한곳에서").assertIsDisplayed()

        compose.onNodeWithContentDescription("MY 탭").performClick()
        compose.onNodeWithText("로그인 또는 회원가입").performScrollTo().performClick()
        compose.onNodeWithText("회원가입", substring = false).performScrollTo().performClick()
        providers(); back(); back()
        compose.onNodeWithText("로그인 또는 회원가입").assertIsDisplayed()

        compose.runOnUiThread { tutorial.replay() }
        compose.onNodeWithText("로그인하러 가기").performClick()
        compose.onNodeWithText("회원가입", substring = false).performScrollTo().performClick()
        providers(); back(); back()
        compose.onNodeWithText("로그인 또는 회원가입").assertIsDisplayed()

        compose.runOnUiThread { tutorial.finishReaderCoach(); news.openArticle("article-1") }
        compose.onNodeWithTag("reader-screen").assertIsDisplayed()
        compose.onNodeWithContentDescription("기사 저장").performClick()
        compose.onNodeWithTag("contextual-auth-register").performClick()
        providers(); back()
        compose.onNodeWithTag("reader-screen").assertIsDisplayed()
        compose.runOnIdle { assertNull(auth.pane); assertEquals(0, credentials.registrations) }
    }

    @Test fun myAuthKeepsSettingsHeaderAcrossSignupAndRecovery() {
        start()
        compose.onNodeWithContentDescription("MY 탭").performClick()
        compose.onNodeWithText("로그인 또는 회원가입").performScrollTo().performClick()
        compose.onNodeWithContentDescription("뒤로").assertIsDisplayed()
        compose.onNodeWithText("다른 보도를", substring = true).assertDoesNotExist()
        compose.onNodeWithText("로그인 없이 둘러보기").assertDoesNotExist()
        val email = compose.onNodeWithText("이메일 또는 사용자 이름")
        val google = compose.onNodeWithTag("auth-social-GOOGLE")
        email.assertIsDisplayed()
        google.performScrollTo().assertIsDisplayed()
        assertTrue(email.fetchSemanticsNode().boundsInRoot.top < google.fetchSemanticsNode().boundsInRoot.top)

        compose.onNodeWithText("회원가입", substring = false).performScrollTo().performClick()
        compose.onNodeWithContentDescription("뒤로").assertIsDisplayed()
        compose.onNodeWithText("회원가입", substring = false).assertIsDisplayed()
        compose.onNodeWithContentDescription("뒤로").performClick()

        compose.onNodeWithText("비밀번호를 잊었나요?").performScrollTo().performClick()
        compose.onNodeWithText("비밀번호 재설정").assertIsDisplayed()
        compose.onNodeWithContentDescription("뒤로").performClick()
        compose.onNodeWithContentDescription("뒤로").performClick()
        compose.onNodeWithText("로그인 또는 회원가입", substring = false).assertIsDisplayed()

        compose.runOnUiThread { tutorial.replay() }
        compose.onNodeWithText("로그인하러 가기").performClick()
        compose.onNodeWithText("다른 보도를", substring = true).assertIsDisplayed()
    }

    @Test fun readerBackKeepsTheNewsListAtItsOriginalPosition() {
        service.feedSize = 40
        start()
        compose.onNodeWithContentDescription("뉴스 탭").performClick()
        val list = compose.onNodeWithTag("news-story-feed")
        list.performScrollToIndex(20)
        val article = compose.onNodeWithText("목록 기사 24", substring = false)
        val rowTop = article.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        article.performClick()
        compose.onNodeWithTag("reader-screen").assertIsDisplayed()
        list.assertDoesNotExist()

        compose.runOnUiThread {
            news.setReaderPerspectiveExpanded(true)
            news.openRelatedArticle("related", sourceScrollOffset = 0)
        }
        compose.onNodeWithTag("reader-screen").assertIsDisplayed()
        back()
        compose.runOnIdle {
            assertEquals("article-24", news.reader.articleId)
            assertTrue(news.reader.isPerspectiveExpanded)
        }

        val dispatcher = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread {
            dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.4f, BackEventCompat.EDGE_LEFT))
        }
        list.assertDoesNotExist()
        compose.runOnIdle { assertEquals(NewsRoute.READER, news.route) }
        back()
        list.assertIsDisplayed()
        assertEquals(rowTop, article.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    @Test fun scrollHapticsSwitchWorksForGuestsAndTracksPreference() {
        start()
        compose.onNodeWithContentDescription("MY 탭").performClick()
        compose.onNodeWithTag("scroll-haptics-setting").performScrollTo().assertIsOn().performClick().assertIsOff()
        compose.runOnIdle {
            assertFalse(news.scrollHapticsEnabled)
            assertFalse(service.scrollHaptics)
            assertTrue(news.reader.analysisEnabled)
        }
        compose.onNodeWithContentDescription("뉴스 탭").performClick()
        compose.onNodeWithContentDescription("MY 탭").performClick()
        compose.onNodeWithTag("scroll-haptics-setting").performScrollTo().assertIsOff().performClick().assertIsOn()
        compose.runOnIdle { assertTrue(news.scrollHapticsEnabled); assertTrue(service.scrollHaptics) }
    }

    @Test fun savedSignupReturnsToSavedAfterEmailVerification() {
        start()
        compose.onNodeWithContentDescription("저장 탭").performClick()
        compose.onNodeWithText("회원가입", substring = false).performClick()
        providers()
        // Switching methods must retain the Saved destination and its back stack.
        compose.onNodeWithTag("auth-switch-login").performScrollTo().performClick()
        compose.onNodeWithText("회원가입", substring = false).performScrollTo().performClick()
        completeEmailSignup()
        compose.runOnIdle {
            assertEquals(NewsRoute.SAVED, news.route)
            assertEquals("member", auth.session?.user?.id)
            assertNull(auth.pane)
            assertEquals(1, credentials.registrations)
            assertTrue(service.savedReads > 0)
        }
    }

    private fun subscriptionSignup() {
        compose.onNodeWithContentDescription("뉴스 탭").performClick()
        compose.onNodeWithText("언론사", substring = false).performClick()
        compose.onNodeWithTag("subscription-button-test").performScrollTo().performClick()
        compose.onNodeWithTag("contextual-auth-register").performClick()
        providers()
    }

    @Test fun cancelledSubscriptionDoesNotLeakIntoALaterLogin() {
        start(); subscriptionSignup(); back()
        compose.onNodeWithTag("publisher-block-test").assertIsDisplayed()
        compose.onNodeWithContentDescription("MY 탭").performClick()
        compose.onNodeWithText("로그인 또는 회원가입").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("이메일 또는 사용자 이름")).performScrollTo().performTextInput("member")
        compose.onNode(hasSetTextAction() and hasText("비밀번호", substring = false)).performScrollTo().performTextInput("fixture-password")
        compose.onNodeWithTag("auth-primary-action").performScrollTo().performClick()
        compose.runOnIdle { assertNotNull(auth.session); assertTrue(service.follows.isEmpty()) }
    }

    @Test fun subscriptionSignupResumesTheRequestedFollowOnce() {
        start(); subscriptionSignup(); completeEmailSignup()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(listOf(setOf("test")), service.follows) }
        compose.onNodeWithContentDescription("MY 탭").performClick()
        compose.onNodeWithContentDescription("뉴스 탭").performClick()
        compose.runOnIdle { assertEquals(listOf(setOf("test")), service.follows) }
    }

    private fun completeEmailSignup() {
        for ((label, value) in listOf("이메일" to "new@example.com", "사용자 이름" to "member",
            "비밀번호" to "fixture-password", "비밀번호 확인" to "fixture-password")) {
            compose.onNode(hasSetTextAction() and hasText(label, substring = false))
                .performScrollTo().performTextInput(value)
        }
        compose.onNodeWithTag("auth-primary-action").performScrollTo().performClick()
        compose.onNodeWithTag("auth-verification-code").performTextInput("123456")
        compose.onNodeWithTag("auth-primary-action").performScrollTo().performClick()
    }

    private class GuestAuth : AuthDataSource {
        private var current: AppSession? = null
        var registrations = 0
        private val member = AppSession(NewsUser("member", "new@example.com", "member", false), "fixture-session", "2099-01-01T00:00:00Z")
        override fun currentSession() = current
        override suspend fun restore() = current
        override suspend fun authOptions() = AuthOptions(true, "fixture-google-client", BuildConfig.KAKAO_NATIVE_KEY)
        override suspend fun startEmail(email: String, purpose: String) = EmailChallenge("proof", "2099-01-01T00:00:00Z", 60)
        override suspend fun register(email: String, username: String, password: String, confirmation: String, proof: EmailProof): AppSession {
            check(proof == EmailProof("proof", "123456"))
            registrations++
            return member.also { current = it }
        }
        override suspend fun login(identifier: String, password: String) = member.also { current = it }
        override suspend fun logout() { current = null }
        override fun clear() { current = null }
    }

    private class GuestNews : NewsDataSource {
        var scrollHaptics = true
        val follows = mutableListOf<Set<String>>()
        var savedReads = 0
        var feedSize = 0
        private var selected = emptySet<String>()
        private val publisher = PublisherItem("test", "테스트뉴스", null)
        private val article = ArticleDetail("article-1", publisher, "테스트 기사", "기사를 읽습니다.",
            NewsCategory.POLITICS, "2026-12-01T00:00:00Z", "https://example.com/article", StoredAnalysisState.READY)
        override suspend fun publishers(refresh: Boolean) = listOf(publisher.copy(isFollowed = "test" in selected))
        override suspend fun replaceFollowedPublishers(publisherCodes: Set<String>): List<String> {
            follows += publisherCodes; selected = publisherCodes; return selected.toList()
        }
        override suspend fun articles(category: NewsCategory?, scope: FeedScope, cursor: String?, query: String?, refresh: Boolean) =
            ArticlePage((1..feedSize).map { index ->
                ArticleSummary("article-$index", publisher, "목록 기사 $index", article.category,
                    article.publishedAt, StoredAnalysisState.READY)
            }, null)
        override suspend fun article(articleId: String, refresh: Boolean) = article.copy(id = articleId)
        override suspend fun analysis(article: ArticleDetail, refresh: Boolean) = ArticleAnalysisUi(StoredAnalysisState.READY, "fixture", emptyList())
        override suspend fun savedArticles(cursor: String?, refresh: Boolean): ArticlePage { savedReads++; return ArticlePage(emptyList(), null) }
        override suspend fun setArticleSaved(articleId: String, saved: Boolean) = Unit
        override fun savedCategory() = NewsCategory.POLITICS
        override fun savedAnalysisEnabled() = true
        override fun savedScrollHapticsEnabled() = scrollHaptics
        override fun saveScrollHapticsEnabled(enabled: Boolean) { scrollHaptics = enabled }
        override fun saveCategory(category: NewsCategory) = Unit
        override fun saveAnalysisEnabled(enabled: Boolean) = Unit
    }
}
