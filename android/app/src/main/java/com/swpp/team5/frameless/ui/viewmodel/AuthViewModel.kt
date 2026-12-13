package com.swpp.team5.frameless.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.swpp.team5.frameless.data.AppSession
import com.swpp.team5.frameless.data.AuthDataSource
import com.swpp.team5.frameless.data.NewsApiException
import com.swpp.team5.frameless.data.AuthOptions
import com.swpp.team5.frameless.data.AuthMethods
import com.swpp.team5.frameless.data.EmailChallenge
import com.swpp.team5.frameless.data.EmailProof
import com.swpp.team5.frameless.data.SocialChallenge
import com.swpp.team5.frameless.data.SocialSignInCancelled
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException

internal class AuthViewModel(
    private val repository: AuthDataSource,
    private val clock: () -> Long = android.os.SystemClock::elapsedRealtime
) : ViewModel() {
    private var loginUntil = 0L
    private var registrationUntil = 0L
    private var loginWait: Job? = null
    private var registrationWait: Job? = null
    var loginCoolingDown by mutableStateOf(false)
        private set
    var registrationCoolingDown by mutableStateOf(false)
        private set
    var session by mutableStateOf(repository.currentSession())
        private set
    var isRestoring by mutableStateOf(session != null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var pane by mutableStateOf<AuthPane?>(null)
        private set
    val showLogin get() = pane != null
    val showRegistration get() = pane == AuthPane.REGISTRATION || (pane == AuthPane.CODE && codePurpose == "SIGNUP")
    var options by mutableStateOf(AuthOptions())
        private set
    var optionsFailed by mutableStateOf(false)
        private set
    var methods by mutableStateOf<AuthMethods?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var challenge by mutableStateOf<EmailChallenge?>(null)
        private set
    var codePurpose by mutableStateOf("")
        private set
    var challengeEmail by mutableStateOf("")
        private set
    var verificationCode by mutableStateOf("")
    var recoveryEmail by mutableStateOf("")
    var resendSeconds by mutableStateOf(0L)
        private set
    private var resendUntil = 0L
    private var resendWait: Job? = null
    private var optionsJob: Job? = null
    private var registrationFromLogin = true
    var error by mutableStateOf<String?>(null)
        private set
    var fieldErrors by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    var deletionPassword by mutableStateOf("")
    var deletionConfirmed by mutableStateOf(false)

    var identifier by mutableStateOf("")
    var password by mutableStateOf("")
    var registrationEmail by mutableStateOf("")
    var registrationUsername by mutableStateOf("")
    var registrationPassword by mutableStateOf("")
    var registrationConfirmation by mutableStateOf("")

    val isLoggedIn: Boolean get() = session != null

    init {
        if (session != null) {
            viewModelScope.launch {
                try {
                    session = repository.restore()
                } catch (failure: NewsApiException) {
                    if (failure.code == "AUTH_REQUIRED" || failure.code == "SECURE_STORAGE_UNAVAILABLE") {
                        session = null
                        error = if (failure.code == "AUTH_REQUIRED")
                            "로그인이 만료됐어요. 다시 로그인해 주세요." else failure.message
                    }
                } finally {
                    isRestoring = false
                }
            }
        }
    }

    fun openRegistration(fromLogin: Boolean = true) {
        refreshCooldowns()
        if (isLoading) return
        registrationFromLogin = fromLogin
        pane = AuthPane.REGISTRATION
        clearProof()
        loadOptions()
        error = cooldownMessage(registrationCoolingDown)
        fieldErrors = emptyMap()
    }

    fun closeRegistration() {
        if (isLoading) return
        pane = if (registrationFromLogin) AuthPane.LOGIN else null
        clearProof()
        error = cooldownMessage(loginCoolingDown)
        fieldErrors = emptyMap()
    }

    fun openLogin() {
        refreshCooldowns()
        if (isLoading) return
        pane = AuthPane.LOGIN
        clearProof()
        loadOptions()
        error = cooldownMessage(loginCoolingDown)
        fieldErrors = emptyMap()
    }

    fun closeLogin() {
        if (isLoading) return
        pane = null
        clearProof()
        error = null
        fieldErrors = emptyMap()
    }

    fun login() {
        refreshCooldowns()
        if (loginCoolingDown || isLoading) return
        if (identifier.isBlank() || password.isBlank()) {
            error = "이메일 또는 사용자 이름과 비밀번호를 입력해 주세요."
            return
        }
        submit(false) { repository.login(identifier.trim(), password) }
    }

    fun register() {
        refreshCooldowns()
        if (registrationCoolingDown || isLoading) return
        if (registrationEmail.isBlank() || registrationUsername.isBlank() ||
            registrationPassword.isBlank() || registrationConfirmation.isBlank()) {
            error = "모든 항목을 입력해 주세요."
            return
        }
        if (registrationPassword != registrationConfirmation) {
            fieldErrors = mapOf("password_confirmation" to "비밀번호가 일치하지 않습니다.")
            return
        }
        if (pane != AuthPane.CODE) {
            if (challenge != null && registrationEmail.trim().lowercase() == challengeEmail) {
                pane = AuthPane.CODE
                return
            }
            sendCode("SIGNUP")
        } else {
            val proof = emailProof() ?: return
            if (registrationEmail.trim().lowercase() != challengeEmail) {
                backFromCode()
                error = "이메일이 변경됐어요. 인증번호를 다시 받아 주세요."
                return
            }
            submit(true) { repository.register(registrationEmail.trim(), registrationUsername.trim(),
                registrationPassword, registrationConfirmation, proof) }
        }
    }

    fun loadOptions() {
        optionsJob?.cancel()
        optionsJob = viewModelScope.launch {
            try { options = repository.authOptions(); optionsFailed = false }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { optionsFailed = true }
        }
    }

    fun openRecovery() {
        if (isLoading) return
        pane = AuthPane.RECOVERY
        clearProof()
        error = null
        registrationPassword = ""; registrationConfirmation = ""
    }

    fun openMethods() {
        if (isLoading || session == null) return
        pane = AuthPane.METHODS
        methods = null
        notice = null; error = null
        loadOptions()
        action { methods = repository.authMethods() }
    }

    fun openPrivacy() {
        if (isLoading) return
        pane = AuthPane.PRIVACY; error = null
    }

    fun openDeletion() {
        if (isLoading || session == null) return
        deletionPassword = ""; deletionConfirmed = false; error = null; notice = null
        pane = AuthPane.DELETE
        if (methods == null) action { methods = repository.authMethods() }
    }

    fun closeDeletion() {
        if (isLoading) return
        deletionPassword = ""; deletionConfirmed = false; error = null
        pane = AuthPane.METHODS
    }

    fun deleteAccount(onDeleted: (String) -> Unit) {
        if (isLoading || !deletionConfirmed || deletionPassword.isBlank()) return
        val userId = session?.user?.id ?: return
        action {
            repository.deleteAccount(password = deletionPassword)
            finishDeletion(userId, onDeleted)
        }
    }

    fun deleteWithProvider(provider: String, obtainToken: suspend (SocialChallenge) -> String, onDeleted: (String) -> Unit) {
        if (isLoading || !deletionConfirmed || provider !in methods?.providers.orEmpty()) return
        val userId = session?.user?.id ?: return
        action {
            val proof = repository.deletionChallenge(provider)
            val idToken = obtainToken(proof)
            repository.deleteAccount(challenge = proof, idToken = idToken)
            finishDeletion(userId, onDeleted)
        }
    }

    private fun finishDeletion(userId: String, onDeleted: (String) -> Unit) {
        session = null; methods = null; clearSecrets(); pane = null
        onDeleted(userId)
    }

    fun sendCode(purpose: String = codePurpose) {
        refreshCooldowns()
        if (isLoading || (pane == AuthPane.CODE && resendSeconds > 0)) return
        val email = when (purpose) {
            "SIGNUP" -> registrationEmail
            "RESET" -> recoveryEmail
            "VERIFY" -> methods?.email.orEmpty()
            else -> return
        }.trim().lowercase()
        if (email.isBlank()) { error = "이메일을 입력해 주세요."; return }
        action(mail = true) {
            val next = repository.startEmail(email, purpose)
            challenge = next; challengeEmail = email; codePurpose = purpose
            verificationCode = ""; pane = AuthPane.CODE
            beginResendWait(next.retryAfter)
        }
    }

    fun backFromCode() {
        if (isLoading) return
        pane = when (codePurpose) { "SIGNUP" -> AuthPane.REGISTRATION; "RESET" -> AuthPane.RECOVERY; else -> AuthPane.METHODS }
        verificationCode = ""; error = null
    }

    private fun emailProof(): EmailProof? {
        val id = challenge?.id ?: return null
        if (verificationCode.length != 6 || verificationCode.any { it !in '0'..'9' }) {
            error = "6자리 인증번호를 입력해 주세요."; return null
        }
        return EmailProof(id, verificationCode)
    }

    fun confirmEmail() {
        if (isLoading) return
        if (codePurpose == "SIGNUP") { register(); return }
        val proof = emailProof() ?: return
        val purpose = codePurpose
        action {
            if (purpose == "VERIFY") {
                methods = repository.verifyEmail(proof)
                clearProof(); pane = AuthPane.METHODS
                notice = "이메일 인증을 완료했어요."
            } else if (purpose == "RESET") {
                repository.resetPassword(proof, registrationPassword, registrationConfirmation)
                clearSecrets(); pane = AuthPane.LOGIN
                notice = "비밀번호를 변경했어요. 새 비밀번호로 로그인해 주세요."
            }
        }
    }

    fun socialSignIn(provider: String, obtainToken: suspend (SocialChallenge) -> String) {
        if (isLoading) return
        val link = pane == AuthPane.METHODS
        action {
            val challenge = repository.socialChallenge(provider, link)
            val idToken = obtainToken(challenge)
            if (link) {
                methods = repository.linkSocial(challenge, idToken)
                notice = "로그인 방법을 연결했어요."
            } else completeSession(repository.socialLogin(challenge, idToken))
        }
    }

    private fun beginResendWait(seconds: Long) {
        resendUntil = clock() + seconds.coerceIn(1, 3600) * 1000
        resendWait?.cancel()
        refreshCooldowns()
        resendWait = viewModelScope.launch {
            while (clock() < resendUntil) { delay(1000); refreshCooldowns() }
            refreshCooldowns()
        }
    }

    private fun clearProof() {
        challenge = null; verificationCode = ""; codePurpose = ""; challengeEmail = ""
    }

    private fun clearSecrets() {
        deletionPassword = ""; deletionConfirmed = false
        password = ""; registrationPassword = ""; registrationConfirmation = ""
        clearProof()
    }

    private fun completeSession(next: AppSession) {
        session = next; clearSecrets(); pane = null
    }

    private fun cooldownMessage(blocked: Boolean) = if (blocked) "요청이 많아요. 잠시 후 다시 시도해 주세요." else null

    fun refreshCooldowns() {
        loginCoolingDown = clock() < loginUntil
        registrationCoolingDown = clock() < registrationUntil
        resendSeconds = ((resendUntil - clock() + 999) / 1000).coerceAtLeast(0)
    }

    private fun waitAfterLimit(registration: Boolean, seconds: Long?) {
        val wait = (seconds ?: 60L).coerceIn(1L, 3600L) * 1000
        if (registration) {
            registrationUntil = clock() + wait
            registrationWait?.cancel()
            registrationWait = viewModelScope.launch { delay(wait); refreshCooldowns() }
        } else {
            loginUntil = clock() + wait
            loginWait?.cancel()
            loginWait = viewModelScope.launch { delay(wait); refreshCooldowns() }
        }
        refreshCooldowns()
    }

    private fun submit(registration: Boolean, block: suspend () -> AppSession) = action(registration) { completeSession(block()) }

    private fun action(registration: Boolean? = null, mail: Boolean = false, block: suspend () -> Unit) {
        if (isLoading) return
        isLoading = true; error = null; notice = null; fieldErrors = emptyMap()
        viewModelScope.launch {
            try { block() }
            catch (_: SocialSignInCancelled) { /* Stay on the original screen. */ }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: NewsApiException) {
                if (failure.code == "RATE_LIMITED") {
                    if (registration != null) waitAfterLimit(registration, failure.retryAfterSeconds)
                    if (mail) beginResendWait(failure.retryAfterSeconds ?: 60)
                }
                if (pane == AuthPane.DELETE && failure.code == "AUTH_REQUIRED") sessionExpired()
                else { error = failure.message; fieldErrors = failure.fields }
            } catch (_: Exception) { error = "요청을 처리하지 못했어요. 다시 시도해 주세요." }
            finally { isLoading = false }
        }
    }

    fun logout() {
        if (isLoading) return
        isLoading = true
        viewModelScope.launch {
            try {
                repository.logout()
            } catch (_: Exception) {
                // Local logout must still complete when the server is unreachable.
            } finally {
                session = null
                clearSecrets()
                methods = null
                pane = null
                isLoading = false
            }
        }
    }

    fun sessionExpired() {
        repository.clear()
        session = null
        clearSecrets()
        methods = null
        pane = null
        error = "로그인이 만료됐어요. 다시 로그인해 주세요."
    }
}

internal enum class AuthPane { LOGIN, REGISTRATION, CODE, RECOVERY, METHODS, DELETE, PRIVACY }
