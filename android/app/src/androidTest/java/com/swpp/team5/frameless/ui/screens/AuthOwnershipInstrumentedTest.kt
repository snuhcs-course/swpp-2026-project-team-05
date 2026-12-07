package com.swpp.team5.frameless.ui.screens

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.swpp.team5.frameless.data.AuthMethods
import com.swpp.team5.frameless.ui.theme.Fl
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AuthOwnershipInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun deletionRequiresExplicitConfirmationAndLocksWhilePending() {
        val dark = mutableStateOf(false)
        val password = mutableStateOf("")
        val confirmed = mutableStateOf(false)
        val loading = mutableStateOf(false)
        var deletions = 0
        compose.setContent {
            FrameLESSTheme(darkTheme = dark.value) {
                AccountDeletionScreen(AuthMethods("reader@example.com", true, true, emptySet()), emptyList(),
                    password.value, confirmed.value, loading.value, null,
                    { password.value = it }, { confirmed.value = it }, { deletions++ }, {}, {})
            }
        }
        for (isDark in listOf(false, true)) {
            compose.runOnIdle { dark.value = isDark; password.value = ""; confirmed.value = false; loading.value = false }
            compose.onNodeWithTag("account-delete-submit").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithTag("account-delete-password").performScrollTo().performTextInput("current-password")
            compose.onNodeWithTag("account-delete-submit").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithTag("account-delete-confirm").performScrollTo().performClick()
            compose.onNodeWithTag("account-delete-submit").performScrollTo().assertIsEnabled().performClick()
            compose.runOnIdle { loading.value = true }
            compose.onNodeWithTag("account-delete-submit").assertIsNotEnabled()
            compose.onNodeWithTag("account-delete-confirm").performScrollTo().assertIsNotEnabled()
        }
        compose.runOnIdle { assertEquals(2, deletions) }
    }

    @Test fun providerButtonsRemainReadableInBothThemesAndLargeText() {
        val dark = mutableStateOf(false)
        val scale = mutableStateOf(1f)
        val clicks = mutableListOf<String>()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                FrameLESSTheme(darkTheme = dark.value) {
                    LoginScreen("", "", false, null, {}, {}, {}, {},
                        socialProviders = listOf("GOOGLE", "KAKAO"), onSocial = { clicks += it }, onRecovery = {})
                }
            }
        }
        for (isDark in listOf(false, true)) for (fontScale in listOf(1f, 1.5f)) {
            compose.runOnIdle { dark.value = isDark; scale.value = fontScale }
            for ((provider, label) in listOf("GOOGLE" to "Google로 계속하기", "KAKAO" to "카카오로 계속하기")) {
                val button = compose.onNodeWithTag("auth-social-$provider").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                val text = compose.onNodeWithText(label, useUnmergedTree = true)
                val layouts = mutableListOf<TextLayoutResult>()
                text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                val result = layouts.single()
                assertEquals(fontScale, result.layoutInput.density.fontScale, .001f)
                assertFalse(result.didOverflowHeight)
                assertEquals(1, result.lineCount)
                val bounds = button.fetchSemanticsNode().boundsInRoot
                val textBounds = text.fetchSemanticsNode().boundsInRoot
                assertTrue(textBounds.top >= bounds.top && textBounds.bottom <= bounds.bottom)
                val glyphs = label.indices.map(result::getBoundingBox)
                assertTrue(glyphs.minOf { it.left } >= -1 && glyphs.maxOf { it.right } <= result.size.width + 1)
            }
            capture("auth-providers-$isDark-$fontScale.png")
        }
        compose.onNodeWithTag("auth-social-GOOGLE").performScrollTo().performClick()
        compose.onNodeWithTag("auth-social-KAKAO").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("GOOGLE", "KAKAO"), clicks) }
    }

    @Test fun registrationSharesProviderActionsAndRetryAcrossThemes() {
        val dark = mutableStateOf(false)
        val scale = mutableStateOf(1f)
        val loading = mutableStateOf(false)
        val providers = mutableStateOf(listOf("GOOGLE", "KAKAO"))
        val clicks = mutableListOf<String>()
        var retries = 0
        var logins = 0
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale.value)) {
                FrameLESSTheme(darkTheme = dark.value) {
                    RegistrationScreen("draft@example.com", "draft", "", "", loading.value, null,
                        emptyMap(), {}, {}, {}, {}, {}, {}, socialProviders = providers.value,
                        onSocial = { clicks += it }, onLogin = { logins++ },
                        onReloadProviders = if (providers.value.isEmpty()) ({ retries++ }) else null)
                }
            }
        }
        for (isDark in listOf(false, true)) for (fontScale in listOf(1f, 1.5f)) {
            compose.runOnIdle { dark.value = isDark; scale.value = fontScale }
            for ((provider, label) in listOf("GOOGLE" to "Google로 계속하기", "KAKAO" to "카카오로 계속하기")) {
                val button = compose.onNodeWithTag("auth-social-$provider").performScrollTo()
                    .assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                val text = compose.onNodeWithText(label, useUnmergedTree = true)
                val layouts = mutableListOf<TextLayoutResult>()
                text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertEquals(fontScale, layouts.single().layoutInput.density.fontScale, .001f)
                assertFalse(layouts.single().didOverflowHeight)
                assertFalse(layouts.single().isLineEllipsized(0))
                val b = button.fetchSemanticsNode().boundsInRoot
                val t = text.fetchSemanticsNode().boundsInRoot
                assertTrue(t.top >= b.top && t.bottom <= b.bottom)
                button.performClick()
            }
            compose.onNodeWithTag("auth-switch-login").performScrollTo().performClick()
            compose.onNodeWithContentDescription("뒤로").performScrollTo()
            capture("auth-signup-$isDark-$fontScale.png")
        }
        compose.runOnIdle { assertEquals(4, logins); assertEquals(List(4) { listOf("GOOGLE", "KAKAO") }.flatten(), clicks); loading.value = true }
        compose.onNodeWithTag("auth-social-GOOGLE").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("auth-social-KAKAO").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("auth-switch-login").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("auth-primary-action").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("처리하는 중…").assertIsDisplayed()
        compose.runOnIdle { loading.value = false; providers.value = emptyList() }
        compose.onNodeWithText("또는 이메일로 가입").assertDoesNotExist()
        compose.onNodeWithTag("auth-provider-retry").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }

    @Test fun emailCodeSupportsPasteAndPreservesInputOnFailure() {
        val code = mutableStateOf("")
        var confirmations = 0
        var resends = 0
        compose.setContent {
            FrameLESSTheme(darkTheme = true) {
                EmailCodeScreen("reader@example.com", code.value, "SIGNUP", false, "인증번호를 확인해 주세요.", 42,
                    onCode = { code.value = it }, onSubmit = { confirmations++ }, onResend = { resends++ }, onBack = {})
            }
        }
        compose.onNodeWithTag("auth-verification-code").performTextInput("12a345678")
        compose.onNodeWithTag("auth-verification-code").assertTextContains("123456")
        compose.onNodeWithText("42초 후 다시 보내기").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("auth-primary-action").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, confirmations); assertEquals(0, resends); assertEquals("123456", code.value) }
        capture("auth-code-dark.png")
    }

    @Test fun legacyAccountCanVerifyAndConnectWithoutLosingItsAccount() {
        val methods = AuthMethods("legacy@example.com", false, true, setOf("GOOGLE"))
        var verifies = 0
        val links = mutableListOf<String>()
        compose.setContent {
            FrameLESSTheme {
                Surface(color = Fl.Bg) {
                    AuthMethodsScreen(methods, listOf("GOOGLE", "KAKAO"), false, null, null, true,
                        onVerify = { verifies++ }, onSocial = { links += it }, onRetry = {}, onBack = {})
                }
            }
        }
        compose.onNodeWithText("legacy@example.com").assertIsDisplayed()
        compose.onNodeWithText("인증하기").performClick()
        compose.onNodeWithTag("auth-social-GOOGLE").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("auth-social-KAKAO").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, verifies); assertEquals(listOf("KAKAO"), links) }
        capture("auth-methods-light.png")
    }

    private fun capture(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.cacheDir, name).outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
