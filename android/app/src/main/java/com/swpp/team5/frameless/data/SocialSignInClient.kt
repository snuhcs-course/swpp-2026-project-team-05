package com.swpp.team5.frameless.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.kakao.sdk.auth.TokenManageable
import com.kakao.sdk.auth.TokenManagerProvider
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.common.KakaoSdk
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import com.kakao.sdk.user.UserApiClient
import com.swpp.team5.frameless.BuildConfig
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

internal class SocialSignInCancelled : Exception()

internal fun configuredSocialProviders(options: AuthOptions): List<String> = buildList {
    if (!options.googleClientId.isNullOrBlank()) add("GOOGLE")
    if (!options.kakaoNativeKey.isNullOrBlank() && options.kakaoNativeKey == BuildConfig.KAKAO_NATIVE_KEY) add("KAKAO")
}

internal fun initializeKakao(context: Context) {
    if (BuildConfig.KAKAO_NATIVE_KEY.isBlank()) return
    KakaoSdk.init(context, BuildConfig.KAKAO_NATIVE_KEY, loggingEnabled = false)
    // The SDK is used only to obtain a one-shot ID token; app sessions stay in our encrypted store.
    TokenManagerProvider.instance.manager = object : TokenManageable {
        private var current: OAuthToken? = null
        override fun getToken() = current
        override fun setToken(token: OAuthToken) { current = token }
        override fun clear() { current = null }
    }
}

internal class SocialSignInClient(private val context: Context) {
    suspend fun idToken(provider: String, challenge: SocialChallenge): String = when (provider) {
        "GOOGLE" -> google(challenge)
        "KAKAO" -> kakao(challenge)
        else -> authUnsupported()
    }

    private suspend fun google(challenge: SocialChallenge): String = try {
        val option = GetSignInWithGoogleOption.Builder(challenge.clientId).setNonce(challenge.nonce).build()
        val result = CredentialManager.create(context).getCredential(context,
            GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
        if (result !is CustomCredential || result.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            throw NewsApiException("INVALID_PROVIDER_TOKEN", "Google 로그인 정보를 확인하지 못했어요.")
        GoogleIdTokenCredential.createFrom(result.data).idToken
    } catch (_: GetCredentialCancellationException) { throw SocialSignInCancelled() }

    private suspend fun kakao(challenge: SocialChallenge): String {
        if (challenge.clientId != BuildConfig.KAKAO_NATIVE_KEY || challenge.clientId.isBlank()) authUnsupported()
        return suspendCancellableCoroutine { continuation ->
            fun callback(token: OAuthToken?, failure: Throwable?) {
                TokenManagerProvider.instance.manager.clear()
                if (!continuation.isActive) return
                when {
                    failure is ClientError && failure.reason == ClientErrorCause.Cancelled ->
                        continuation.resumeWithException(SocialSignInCancelled())
                    failure != null -> continuation.resumeWithException(NewsApiException("PROVIDER_UNAVAILABLE", "카카오 로그인에 연결하지 못했어요. 다시 시도해 주세요."))
                    token?.idToken.isNullOrBlank() -> continuation.resumeWithException(NewsApiException("INVALID_PROVIDER_TOKEN", "카카오 로그인 정보를 확인하지 못했어요."))
                    else -> continuation.resume(token!!.idToken!!)
                }
            }
            fun accountLogin() { UserApiClient.instance.loginWithKakaoAccount(context, nonce = challenge.nonce, callback = ::callback) }
            if (UserApiClient.instance.isKakaoTalkLoginAvailable(context)) {
                UserApiClient.instance.loginWithKakaoTalk(context, nonce = challenge.nonce) { token, failure ->
                    if (!continuation.isActive) TokenManagerProvider.instance.manager.clear()
                    else if (failure != null && !(failure is ClientError && failure.reason == ClientErrorCause.Cancelled)) accountLogin()
                    else callback(token, failure)
                }
            } else accountLogin()
        }
    }
}
