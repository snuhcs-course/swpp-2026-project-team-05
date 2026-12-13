package com.swpp.team5.frameless.ui.viewmodel

import android.os.Looper
import com.swpp.team5.frameless.data.AppSession
import com.swpp.team5.frameless.data.AuthDataSource
import com.swpp.team5.frameless.data.NewsApiException
import com.swpp.team5.frameless.data.NewsUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@LooperMode(LooperMode.Mode.PAUSED)
class AuthViewModelTest {
    @Test
    fun registrationBackRespectsItsEntryAndCodeRoundTrip() {
        for (fromLogin in listOf(false, true)) {
            val repository = FakeAuthDataSource()
            val vm = AuthViewModel(repository)
            vm.openRegistration(fromLogin); mainLooper.idle()
            vm.registrationEmail = "reader@example.com"; vm.registrationUsername = "reader"
            vm.registrationPassword = "private-password"; vm.registrationConfirmation = "private-password"
            vm.register(); mainLooper.idle()
            assertEquals(AuthPane.CODE, vm.pane)
            vm.backFromCode()
            assertEquals(AuthPane.REGISTRATION, vm.pane)
            assertEquals("reader@example.com", vm.registrationEmail)
            vm.closeRegistration()
            assertEquals(if (fromLogin) AuthPane.LOGIN else null, vm.pane)
            assertEquals(0, repository.registerCalls)
            vm.openRegistration(false); vm.openLogin(); vm.openRegistration()
            vm.closeRegistration()
            assertEquals(AuthPane.LOGIN, vm.pane)
        }
    }

    @Test
    fun signupSocialCancellationPreservesDraftAndSuccessUsesTheSameLoginFlow() {
        for (provider in listOf("GOOGLE", "KAKAO")) {
            val repository = FakeAuthDataSource()
            val vm = AuthViewModel(repository)
            vm.openRegistration(false); mainLooper.idle()
            vm.registrationEmail = "draft@example.com"; vm.registrationPassword = "private-draft"
            vm.socialSignIn(provider) { throw com.swpp.team5.frameless.data.SocialSignInCancelled() }
            mainLooper.idle()
            assertEquals(AuthPane.REGISTRATION, vm.pane)
            assertEquals("draft@example.com", vm.registrationEmail)
            assertEquals("private-draft", vm.registrationPassword)
            assertNull(vm.error)
            assertEquals(0, repository.mailCalls)
            assertEquals(0, repository.linkCalls)
            vm.socialSignIn(provider) { "provider-token" }; mainLooper.idle()
            assertEquals(session, vm.session)
            assertNull(vm.pane)
            assertEquals("", vm.registrationPassword)
            assertEquals(1, repository.loginCalls)
            assertEquals(0, repository.registerCalls)
            assertEquals(0, repository.mailCalls)
            assertEquals(0, repository.linkCalls)
        }
    }

    @Test
    fun rateLimitWaitIsBoundedSeparatePerFormAndNeverReplaysCredentials() {
        var now = 0L
        val repository = FakeAuthDataSource().apply {
            loginFailure = NewsApiException("RATE_LIMITED", "limited", retryAfterSeconds = 2)
        }
        val vm = AuthViewModel(repository) { now }
        vm.openLogin()
        vm.identifier = "reader"
        vm.password = "private-password"
        vm.login()
        mainLooper.idle()
        assertTrue(vm.loginCoolingDown)
        assertFalse(vm.isLoading)
        vm.login()
        assertEquals(1, repository.loginCalls)
        assertEquals("private-password", vm.password)
        vm.closeLogin()
        vm.openRegistration()
        assertFalse(vm.registrationCoolingDown)
        vm.closeRegistration()
        assertTrue(vm.loginCoolingDown)
        now = 2000
        mainLooper.idleFor(2, java.util.concurrent.TimeUnit.SECONDS)
        assertFalse(vm.loginCoolingDown)
        assertEquals(1, repository.loginCalls)
        repository.loginFailure = NewsApiException("AUTH_UNAVAILABLE", "try later")
        vm.login()
        mainLooper.idle()
        assertFalse(vm.loginCoolingDown)
        assertFalse(vm.isLoading)
        assertEquals("private-password", vm.password)
    }

    @Test
    fun cooldownRefreshHandlesSleepAndErrorsNeverClearAnExistingSession() {
        var now = 1000L
        val repository = FakeAuthDataSource().apply {
            current = session
            loginFailure = NewsApiException("RATE_LIMITED", "limited", retryAfterSeconds = Long.MAX_VALUE)
        }
        val vm = AuthViewModel(repository) { now }
        mainLooper.idle()
        vm.identifier = "reader"; vm.password = "password"
        vm.login(); mainLooper.idle()
        assertEquals(session, vm.session)
        assertTrue(vm.loginCoolingDown)
        now += 3_600_000
        vm.refreshCooldowns()
        assertFalse(vm.loginCoolingDown)
        assertEquals(1, repository.loginCalls)
        repository.loginFailure = NewsApiException("AUTH_UNAVAILABLE", "try later")
        vm.login(); mainLooper.idle()
        assertEquals(session, vm.session)
        assertFalse(vm.isLoading)
        assertFalse(vm.loginCoolingDown)
    }

    @Test
    fun registrationCooldownPreservesTheDraftAndDoesNotBlockGuestOrLoginNavigation() {
        var now = 0L
        val repository = FakeAuthDataSource().apply {
            registerFailure = NewsApiException("RATE_LIMITED", "limited", retryAfterSeconds = -1)
        }
        val vm = AuthViewModel(repository) { now }
        vm.openRegistration()
        vm.registrationEmail = "reader@example.com"; vm.registrationUsername = "reader"
        vm.registrationPassword = "private-password"; vm.registrationConfirmation = "private-password"
        vm.register(); mainLooper.idle()
        assertEquals(AuthPane.CODE, vm.pane)
        assertEquals(0, repository.registerCalls)
        vm.verificationCode = "246801"
        vm.confirmEmail(); mainLooper.idle()
        assertTrue(vm.registrationCoolingDown)
        assertEquals("reader@example.com", vm.registrationEmail)
        vm.register()
        assertEquals(1, repository.registerCalls)
        vm.closeRegistration()
        assertFalse(vm.loginCoolingDown)
        vm.closeLogin()
        assertFalse(vm.showLogin)
        now = 1000L
        vm.refreshCooldowns()
        assertFalse(vm.registrationCoolingDown)
        assertEquals(1, repository.registerCalls)
    }
    private val mainLooper get() = shadowOf(Looper.getMainLooper())
    private val session = AppSession(
        NewsUser("user-1", "reader@example.com", "reader", false),
        "token", "2099-11-30T00:00:00+09:00"
    )

    @Test
    fun cleanInstallStartsAsGuestWithoutOpeningLogin() {
        val viewModel = AuthViewModel(FakeAuthDataSource())

        assertNull(viewModel.session)
        assertFalse(viewModel.isRestoring)
        assertFalse(viewModel.showLogin)
    }

    @Test
    fun blankLoginIsRejectedAndSuccessfulLoginClearsPassword() {
        val repository = FakeAuthDataSource()
        val viewModel = AuthViewModel(repository)
        viewModel.login()
        assertTrue(viewModel.error.orEmpty().contains("비밀번호"))
        assertEquals(0, repository.loginCalls)

        viewModel.identifier = "  reader  "
        viewModel.password = "password"
        viewModel.login()
        mainLooper.idle()

        assertEquals("reader", repository.lastIdentifier)
        assertEquals(session, viewModel.session)
        assertEquals("", viewModel.password)
        assertFalse(viewModel.isLoading)
    }

    @Test
    fun registrationValidatesFieldsAndSurfacesServerFieldErrors() {
        val repository = FakeAuthDataSource()
        val viewModel = AuthViewModel(repository)
        viewModel.openRegistration()
        assertTrue(viewModel.showRegistration)
        viewModel.register()
        assertEquals("모든 항목을 입력해 주세요.", viewModel.error)

        repository.registerFailure = NewsApiException(
            "VALIDATION_ERROR", "입력 내용을 확인해 주세요.", mapOf("email" to "이미 사용 중입니다.")
        )
        viewModel.registrationEmail = " reader@example.com "
        viewModel.registrationUsername = " reader2 "
        viewModel.registrationPassword = "password"
        viewModel.registrationConfirmation = "password"
        viewModel.register()
        mainLooper.idle()
        assertEquals(AuthPane.CODE, viewModel.pane)
        assertEquals(0, repository.registerCalls)
        viewModel.verificationCode = "246801"
        viewModel.confirmEmail()
        mainLooper.idle()
        assertEquals("이미 사용 중입니다.", viewModel.fieldErrors["email"])
        assertTrue(viewModel.showRegistration)

        repository.registerFailure = null
        viewModel.register()
        mainLooper.idle()
        assertEquals(session, viewModel.session)
        assertFalse(viewModel.showRegistration)
        assertEquals("", viewModel.registrationPassword)
        assertEquals("", viewModel.registrationConfirmation)
    }

    @Test
    fun savedSessionRestoresAndExpiredRestoreReturnsToLogin() {
        val repository = FakeAuthDataSource().apply { current = session }
        val restored = AuthViewModel(repository)
        mainLooper.idle()
        assertEquals(session, restored.session)
        assertFalse(restored.isRestoring)

        val expiredRepository = FakeAuthDataSource().apply {
            current = session
            restoreFailure = NewsApiException("AUTH_REQUIRED", "expired")
        }
        val expired = AuthViewModel(expiredRepository)
        mainLooper.idle()
        assertNull(expired.session)
        assertTrue(expired.error.orEmpty().contains("만료"))
    }

    @Test
    fun temporaryRestoreFailureKeepsTheUnexpiredLocalSession() {
        val repository = FakeAuthDataSource().apply {
            current = session
            restoreFailure = NewsApiException("NETWORK_ERROR", "offline")
        }

        val viewModel = AuthViewModel(repository)
        mainLooper.idle()

        assertEquals(session, viewModel.session)
        assertFalse(viewModel.isRestoring)
    }

    @Test
    fun genericFailureLogoutAndSessionExpiredAreHandledConservatively() {
        val repository = FakeAuthDataSource().apply {
            loginFailure = IllegalStateException()
        }
        val viewModel = AuthViewModel(repository)
        viewModel.identifier = "reader"
        viewModel.password = "password"
        viewModel.login()
        mainLooper.idle()
        assertEquals("요청을 처리하지 못했어요. 다시 시도해 주세요.", viewModel.error)

        repository.loginFailure = null
        viewModel.login()
        mainLooper.idle()
        viewModel.logout()
        mainLooper.idle()
        assertNull(viewModel.session)
        assertEquals(1, repository.logoutCalls)

        viewModel.sessionExpired()
        assertEquals(1, repository.clearCalls)
        assertTrue(viewModel.error.orEmpty().contains("만료"))
        viewModel.closeRegistration()
        assertFalse(viewModel.showRegistration)
        assertTrue(viewModel.fieldErrors.isEmpty())
    }

    @Test fun signupRequiresCodeAndResendReplacesTheProofWithoutAutomaticSignup() {
        var now = 0L
        val repository = FakeAuthDataSource()
        val vm = AuthViewModel(repository) { now }
        vm.openRegistration()
        vm.registrationEmail = "reader@example.com"; vm.registrationUsername = "reader"
        vm.registrationPassword = "private-password"; vm.registrationConfirmation = "private-password"
        vm.register(); mainLooper.idle()
        assertEquals(AuthPane.CODE, vm.pane)
        assertEquals(0, repository.registerCalls)
        vm.verificationCode = "123"
        vm.confirmEmail(); mainLooper.idle()
        assertEquals(0, repository.registerCalls)
        vm.backFromCode(); vm.register(); mainLooper.idle()
        assertEquals(1, repository.mailCalls)
        assertEquals(AuthPane.CODE, vm.pane)
        now = 60_000
        mainLooper.idleFor(60, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals(1, repository.mailCalls)
        vm.sendCode(); mainLooper.idle()
        assertEquals(2, repository.mailCalls)
        assertEquals("", vm.verificationCode)
        vm.verificationCode = "135790"
        vm.confirmEmail(); mainLooper.idle()
        assertEquals(com.swpp.team5.frameless.data.EmailProof("challenge-2", "135790"), repository.lastProof)
        assertEquals(session, vm.session)
        assertEquals("", vm.registrationPassword)
        assertEquals("", vm.verificationCode)
    }

    @Test fun failedMailPreservesSignupWithoutCreatingAnAccountOrBlockingLegacyLogin() {
        val repository = FakeAuthDataSource().apply { mailFailure = NewsApiException("RATE_LIMITED", "wait", retryAfterSeconds = 60) }
        val vm = AuthViewModel(repository) { 0L }
        vm.openRegistration()
        vm.registrationEmail = "reader@example.com"; vm.registrationUsername = "reader"
        vm.registrationPassword = "private-password"; vm.registrationConfirmation = "private-password"
        vm.register(); mainLooper.idle()
        assertEquals(AuthPane.REGISTRATION, vm.pane)
        assertEquals(0, repository.registerCalls)
        assertEquals("private-password", vm.registrationPassword)
        assertFalse(vm.loginCoolingDown)
        vm.closeRegistration(); vm.identifier = "reader"; vm.password = "legacy-password"
        vm.login(); mainLooper.idle()
        assertEquals(session, vm.session)
    }

    @Test fun legacyVerificationAndSocialLinkingKeepTheExistingSessionAndCancelQuietly() {
        val repository = FakeAuthDataSource().apply { current = session }
        val vm = AuthViewModel(repository)
        mainLooper.idle()
        vm.openMethods(); mainLooper.idle()
        vm.socialSignIn("KAKAO") { throw com.swpp.team5.frameless.data.SocialSignInCancelled() }
        mainLooper.idle()
        assertEquals(AuthPane.METHODS, vm.pane)
        assertNull(vm.error)
        assertEquals(0, repository.linkCalls)
        vm.socialSignIn("KAKAO") { "one-use-provider-token" }; mainLooper.idle()
        assertEquals(1, repository.linkCalls)
        assertEquals(session, vm.session)
        assertEquals(setOf("GOOGLE", "KAKAO"), vm.methods?.providers)
        vm.sendCode("VERIFY"); mainLooper.idle()
        vm.verificationCode = "246801"; vm.confirmEmail(); mainLooper.idle()
        assertEquals(true, vm.methods?.emailVerified)
        assertEquals(session, vm.session)
        assertEquals(AuthPane.METHODS, vm.pane)
        assertEquals(0, repository.loginCalls)
    }

    @Test fun passwordRecoveryReturnsToLoginAndClearsSecretsWithoutAutomaticLogin() {
        val repository = FakeAuthDataSource()
        val vm = AuthViewModel(repository)
        vm.openRecovery(); vm.recoveryEmail = "reader@example.com"
        vm.sendCode("RESET"); mainLooper.idle()
        vm.verificationCode = "246801"; vm.registrationPassword = "updated-password"
        vm.registrationConfirmation = "updated-password"
        vm.confirmEmail(); mainLooper.idle()
        assertEquals(1, repository.resetCalls)
        assertEquals(0, repository.loginCalls)
        assertNull(vm.session)
        assertEquals(AuthPane.LOGIN, vm.pane)
        assertEquals("", vm.registrationPassword)
        assertEquals("", vm.verificationCode)
        assertTrue(vm.notice.orEmpty().contains("변경"))
    }

    @Test fun deletionRequiresConfirmationAndClearsOnlyAfterSuccess() {
        val repo = FakeAuthDataSource().apply { current = session }
        val vm = AuthViewModel(repo); mainLooper.idle(); vm.openDeletion(); mainLooper.idle()
        val deleted = mutableListOf<String>()
        vm.deletionPassword = "current-secret"
        vm.deleteAccount { deleted += it }; mainLooper.idle()
        assertEquals(0, repo.deleteCalls)
        vm.deletionConfirmed = true
        repo.deleteFailure = NewsApiException("REAUTH_REQUIRED", "check password")
        vm.deleteAccount { deleted += it }; mainLooper.idle()
        assertEquals(session, vm.session); assertEquals("current-secret", vm.deletionPassword)
        assertTrue(deleted.isEmpty())
        repo.deleteFailure = null
        vm.deleteAccount { deleted += it }; vm.deleteAccount { deleted += it }; mainLooper.idle()
        assertEquals(listOf(session.user.id), deleted); assertNull(vm.session); assertNull(vm.pane)
        assertEquals("", vm.deletionPassword); assertFalse(vm.deletionConfirmed)
        assertEquals(2, repo.deleteCalls)
    }

    @Test fun deletionProviderCancellationAndSessionExpiryAreDistinct() {
        val repo = FakeAuthDataSource().apply { current = session }
        val vm = AuthViewModel(repo); mainLooper.idle(); vm.openDeletion(); mainLooper.idle()
        vm.deletionConfirmed = true
        vm.deleteWithProvider("GOOGLE", { throw com.swpp.team5.frameless.data.SocialSignInCancelled() }) { error("deleted") }
        mainLooper.idle()
        assertNull(vm.error); assertEquals(session, vm.session); assertEquals(0, repo.deleteCalls)
        assertEquals(1, repo.closeChallengeCalls); assertEquals(0, repo.loginCalls); assertEquals(0, repo.linkCalls)
        vm.closeDeletion(); assertFalse(vm.deletionConfirmed); assertEquals(AuthPane.METHODS, vm.pane)
        vm.openDeletion(); mainLooper.idle(); vm.deletionConfirmed = true; vm.deletionPassword = "secret"
        repo.deleteFailure = NewsApiException("AUTH_REQUIRED", "expired")
        vm.deleteAccount { error("deleted") }; mainLooper.idle()
        assertNull(vm.session); assertEquals("", vm.deletionPassword); assertEquals(1, repo.clearCalls)
    }

    @Test fun linkedProviderDeletionUsesDedicatedProofAndCompletesOnce() {
        val repo = FakeAuthDataSource().apply { current = session }
        val vm = AuthViewModel(repo); mainLooper.idle(); vm.openDeletion(); mainLooper.idle()
        vm.deletionConfirmed = true
        var finished = 0
        vm.deleteWithProvider("KAKAO", { error("unlinked") }) { finished++ }
        assertEquals(0, repo.closeChallengeCalls)
        vm.deleteWithProvider("GOOGLE", { assertEquals("close", it.id); "provider-token" }) { finished++ }
        mainLooper.idle()
        assertEquals(1, finished); assertNull(vm.session); assertEquals(1, repo.deleteCalls)
        assertEquals(0, repo.loginCalls); assertEquals(0, repo.linkCalls)
    }

    private inner class FakeAuthDataSource : AuthDataSource {
        override suspend fun authOptions() = com.swpp.team5.frameless.data.AuthOptions(emailEnabled = true)
        var deleteFailure: Exception? = null
        var deleteCalls = 0
        var closeChallengeCalls = 0
        override suspend fun deletionChallenge(provider: String): com.swpp.team5.frameless.data.SocialChallenge {
            closeChallengeCalls++
            return com.swpp.team5.frameless.data.SocialChallenge("close", "nonce", "client")
        }
        override suspend fun deleteAccount(password: String?, challenge: com.swpp.team5.frameless.data.SocialChallenge?, idToken: String?) {
            deleteCalls++; deleteFailure?.let { throw it }; current = null
        }
        var mailCalls = 0
        var mailFailure: Exception? = null
        var lastProof: com.swpp.team5.frameless.data.EmailProof? = null
        var linkCalls = 0
        var resetCalls = 0
        private var verified = false
        override suspend fun startEmail(email: String, purpose: String): com.swpp.team5.frameless.data.EmailChallenge {
            mailCalls++
            mailFailure?.let { throw it }
            return com.swpp.team5.frameless.data.EmailChallenge("challenge-$mailCalls", "2099-11-30T00:00:00Z", 60)
        }
        override suspend fun authMethods() = com.swpp.team5.frameless.data.AuthMethods("reader@example.com", verified, true, setOf("GOOGLE"))
        override suspend fun verifyEmail(proof: com.swpp.team5.frameless.data.EmailProof): com.swpp.team5.frameless.data.AuthMethods {
            lastProof = proof; verified = true; return authMethods()
        }
        override suspend fun socialChallenge(provider: String, link: Boolean) = com.swpp.team5.frameless.data.SocialChallenge("social", "nonce", "client")
        override suspend fun socialLogin(challenge: com.swpp.team5.frameless.data.SocialChallenge, idToken: String): AppSession {
            loginCalls++; return session
        }
        override suspend fun linkSocial(challenge: com.swpp.team5.frameless.data.SocialChallenge, idToken: String): com.swpp.team5.frameless.data.AuthMethods {
            linkCalls++; return authMethods().copy(providers = setOf("GOOGLE", "KAKAO"))
        }
        override suspend fun resetPassword(proof: com.swpp.team5.frameless.data.EmailProof, password: String, confirmation: String) { resetCalls++; lastProof = proof }
        var current: AppSession? = null
        var loginFailure: Exception? = null
        var registerFailure: Exception? = null
        var restoreFailure: Exception? = null
        var loginCalls = 0
        var registerCalls = 0
        var logoutCalls = 0
        var clearCalls = 0
        var lastIdentifier: String? = null

        override fun currentSession() = current
        override suspend fun login(identifier: String, password: String): AppSession {
            loginCalls += 1
            lastIdentifier = identifier
            loginFailure?.let { throw it }
            current = session
            return session
        }
        override suspend fun register(email: String, username: String, password: String,
                                      confirmation: String, proof: com.swpp.team5.frameless.data.EmailProof): AppSession {
            registerCalls++
            lastProof = proof
            registerFailure?.let { throw it }
            current = session
            return session
        }
        override suspend fun restore(): AppSession? {
            restoreFailure?.let { throw it }
            return current
        }
        override suspend fun logout() {
            logoutCalls += 1
            current = null
        }
        override fun clear() {
            clearCalls += 1
            current = null
        }
    }
}
