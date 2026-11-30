package com.swpp.team5.frameless.data

internal data class EmailProof(val challengeId: String, val code: String)
internal data class EmailChallenge(val id: String, val expiresAt: String, val retryAfter: Long)
internal data class AuthOptions(val emailEnabled: Boolean = false, val googleClientId: String? = null,
                                val kakaoNativeKey: String? = null)
internal data class AuthMethods(val email: String?, val emailVerified: Boolean, val hasPassword: Boolean,
                                val providers: Set<String>)
internal data class SocialChallenge(val id: String, val nonce: String, val clientId: String)

internal fun authUnsupported(): Nothing = throw NewsApiException("AUTH_UNAVAILABLE", "인증 기능을 불러오지 못했어요. 다시 시도해 주세요.")
