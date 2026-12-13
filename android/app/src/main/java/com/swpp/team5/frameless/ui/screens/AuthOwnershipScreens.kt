package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.data.AuthMethods
import com.swpp.team5.frameless.ui.components.BrandRow
import com.swpp.team5.frameless.ui.theme.Fl
import com.swpp.team5.frameless.ui.theme.UiCopyStyle

@Composable
internal fun AuthDivider(label: String, compact: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 14.dp else 22.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        HorizontalDivider(Modifier.weight(1f), color = Fl.Line)
        Text(label, fontSize = 11.sp, color = Fl.Muted)
        HorizontalDivider(Modifier.weight(1f), color = Fl.Line)
    }
}

@Composable
internal fun AuthProviderSection(providers: List<String>, loading: Boolean, onSocial: (String) -> Unit,
                                 label: String, onReloadProviders: (() -> Unit)? = null,
                                 afterEmail: Boolean = false) {
    if (providers.isNotEmpty()) {
        if (afterEmail) AuthDivider(label, compact = true)
        SocialAuthButtons(providers, loading, onSocial)
        if (!afterEmail) AuthDivider(label)
    }
    if (onReloadProviders != null) TextButton(onClick = onReloadProviders, enabled = !loading,
        modifier = Modifier.testTag("auth-provider-retry")) {
        Text("다른 로그인 방법 다시 불러오기", fontSize = 12.sp, color = Fl.Muted)
    }
}

@Composable
internal fun SocialAuthButtons(providers: List<String>, loading: Boolean, onSocial: (String) -> Unit,
                               connected: Set<String> = emptySet()) {
    val dark = Fl.Bg.luminance() < 0.5f
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        providers.forEach { provider ->
            val google = provider == "GOOGLE"
            val isConnected = provider in connected
            val background = if (google) (if (dark) Color(0xFF131314) else Color.White) else Color(0xFFFEE500)
            val foreground = if (google && dark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F)
            Button(onClick = { onSocial(provider) }, enabled = !loading && !isConnected,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("auth-social-$provider"),
                shape = RoundedCornerShape(13.dp),
                border = if (google || isConnected) BorderStroke(1.dp, if (isConnected) Fl.Line else Color(0xFF747775)) else null,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = background, contentColor = foreground,
                    disabledContainerColor = if (isConnected) Fl.Card else background.copy(alpha = .55f),
                    disabledContentColor = if (isConnected) Fl.Muted else foreground.copy(alpha = .65f))) {
                Icon(painterResource(if (google) R.drawable.ic_auth_google else R.drawable.ic_auth_kakao), null,
                    tint = if (google) Color.Unspecified else Color(0xFF191919), modifier = Modifier.size(20.dp))
                Text(if (isConnected) "${if (google) "Google" else "카카오"} 연결됨" else if (google) "Google로 계속하기" else "카카오로 계속하기",
                    fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (isConnected) Icon(painterResource(R.drawable.ic_portal_check), null, Modifier.size(18.dp))
                else Spacer(Modifier.width(20.dp))
            }
        }
    }
}

@Composable
private fun OwnershipHeading(title: String, description: String, onBack: () -> Unit, loading: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, enabled = !loading) {
            Icon(painterResource(R.drawable.ic_portal_arrow_back), "뒤로", tint = Fl.Ink)
        }
        Spacer(Modifier.weight(1f))
        BrandRow(compact = true)
    }
    Spacer(Modifier.height(30.dp))
    Text(title, fontFamily = Fl.Serif, fontSize = 28.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, color = Fl.Ink)
    Spacer(Modifier.height(10.dp))
    Text(description, style = UiCopyStyle, fontSize = 14.sp, lineHeight = 22.sp, color = Fl.Muted)
    Spacer(Modifier.height(28.dp))
}

@Composable
private fun OwnershipMessages(error: String?, notice: String? = null) {
    val message = error ?: notice ?: return
    Text(message, fontSize = 13.sp, lineHeight = 20.sp, color = if (error != null) Fl.Danger else Fl.Ink2,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
internal fun EmailCodeScreen(email: String, code: String, purpose: String, loading: Boolean, error: String?,
                             resendSeconds: Long, onCode: (String) -> Unit, onSubmit: () -> Unit,
                             onResend: () -> Unit, onBack: () -> Unit, password: String = "",
                             confirmation: String = "", onPassword: (String) -> Unit = {},
                             onConfirmation: (String) -> Unit = {}, fromProfile: Boolean = false) {
    AuthFrame(onBack = { if (!loading) onBack() },
        profileTitle = "이메일 인증".takeIf { fromProfile }, backEnabled = !loading) {
        val instructions = "아래 주소로 보낸 인증번호 6자리를 입력해 주세요."
        if (fromProfile) Text(instructions, style = UiCopyStyle, fontSize = 14.sp, lineHeight = 22.sp,
            color = Fl.Muted, modifier = Modifier.padding(bottom = 8.dp))
        else OwnershipHeading("이메일을 확인해 주세요", instructions, onBack, loading)
        Text(email, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Fl.Ink,
            modifier = Modifier.padding(bottom = 24.dp))
        OutlinedTextField(code, { onCode(it.filter { char -> char in '0'..'9' }.take(6)) },
            modifier = Modifier.fillMaxWidth().testTag("auth-verification-code"),
            label = { Text("인증번호") }, placeholder = { Text("6자리 숫자", fontSize = 15.sp) },
            textStyle = TextStyle(color = Fl.Ink, fontSize = 24.sp, letterSpacing = 7.sp, fontWeight = FontWeight.Medium),
            enabled = !loading, singleLine = true, shape = RoundedCornerShape(13.dp), colors = authFieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (purpose == "RESET") ImeAction.Next else ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!loading) onSubmit() }))
        Text("인증번호는 10분 동안 사용할 수 있어요.", fontSize = 12.sp, lineHeight = 19.sp, color = Fl.Muted,
            modifier = Modifier.padding(top = 10.dp))
        if (purpose == "RESET") {
            Spacer(Modifier.height(22.dp))
            PasswordField(password, onPassword, "새 비밀번호", ImeAction.Next, onSubmit, enabled = !loading)
            Spacer(Modifier.height(12.dp))
            PasswordField(confirmation, onConfirmation, "새 비밀번호 확인", ImeAction.Done, onSubmit, enabled = !loading)
            Text("10자 이상 · 영문, 숫자, 기호를 조합해 주세요.", color = Fl.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        OwnershipMessages(error)
        Spacer(Modifier.height(26.dp))
        AuthPrimaryButton(if (loading) "확인하는 중…" else if (purpose == "SIGNUP") "인증하고 가입하기"
            else if (purpose == "RESET") "비밀번호 변경" else "인증 완료", loading, onSubmit)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = onResend, enabled = !loading && resendSeconds == 0L) {
                Text(if (resendSeconds > 0) "${resendSeconds}초 후 다시 보내기" else "인증번호 다시 보내기", fontSize = 13.sp)
            }
        }
        Text("메일이 보이지 않으면 스팸함도 확인해 주세요.", color = Fl.Muted, fontSize = 12.sp, lineHeight = 19.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
internal fun PasswordRecoveryScreen(email: String, loading: Boolean, error: String?, coolingDown: Boolean,
                                    onEmail: (String) -> Unit, onSubmit: () -> Unit, onBack: () -> Unit,
                                    fromProfile: Boolean = false) {
    AuthFrame(onBack = { if (!loading) onBack() },
        profileTitle = "비밀번호 재설정".takeIf { fromProfile }, backEnabled = !loading) {
        val instructions = "이메일 인증을 완료한 계정의 주소를 입력해 주세요."
        if (fromProfile) Text(instructions, style = UiCopyStyle, fontSize = 14.sp, lineHeight = 22.sp,
            color = Fl.Muted, modifier = Modifier.padding(bottom = 14.dp))
        else OwnershipHeading("비밀번호 재설정", instructions, onBack, loading)
        OutlinedTextField(email, onEmail, modifier = Modifier.fillMaxWidth(), label = { Text("이메일") },
            enabled = !loading, singleLine = true, shape = RoundedCornerShape(13.dp), colors = authFieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!loading) onSubmit() }))
        OwnershipMessages(error)
        Spacer(Modifier.height(24.dp))
        AuthPrimaryButton(if (loading) "인증메일 보내는 중…" else "인증번호 받기", loading, onSubmit, coolingDown)
        Text("기존 계정은 평소 쓰던 방법으로 계속 로그인할 수 있어요. 이메일 인증은 로그인 후 MY에서 할 수 있어요.",
            color = Fl.Muted, fontSize = 12.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 20.dp))
    }
}

@Composable
internal fun AuthMethodsScreen(methods: AuthMethods?, providers: List<String>, loading: Boolean, error: String?, notice: String?,
                               mailEnabled: Boolean, onVerify: () -> Unit, onSocial: (String) -> Unit,
                               onRetry: () -> Unit, onBack: () -> Unit, onDelete: (() -> Unit)? = null) {
    AuthFrame(onBack = { if (!loading) onBack() }) {
        OwnershipHeading("로그인 방법", "지금 계정에 로그인 방법을 연결해 이어서 사용하세요.", onBack, loading)
        if (methods == null) {
            if (loading) CircularProgressIndicator(Modifier.size(24.dp), color = Fl.Accent, strokeWidth = 2.dp)
            else TextButton(onClick = onRetry) { Text("다시 불러오기") }
        } else {
            Text("이메일", color = Fl.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Text(methods.email ?: "소셜 계정으로 로그인 중", fontSize = 16.sp, lineHeight = 24.sp, color = Fl.Ink, fontWeight = FontWeight.SemiBold)
            if (methods.email != null) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (methods.emailVerified) "인증된 이메일" else "기존 계정 · 이메일 미인증", fontSize = 12.sp, color = Fl.Muted,
                        modifier = Modifier.weight(1f))
                    if (!methods.emailVerified && mailEnabled) TextButton(onClick = onVerify, enabled = !loading) { Text("인증하기", fontSize = 13.sp) }
                }
            }
            val visible = (methods.providers.sorted() + providers).distinct()
            if (visible.isNotEmpty()) {
                AuthDivider("소셜 계정 연결")
                SocialAuthButtons(visible, loading, onSocial, methods.providers)
                Text("연결해도 저장한 기사와 구독 목록은 그대로 유지돼요.", color = Fl.Muted, fontSize = 12.sp,
                    lineHeight = 19.sp, modifier = Modifier.padding(top = 16.dp))
            }
        }
        OwnershipMessages(error, notice)
        if (methods != null && onDelete != null) TextButton(onClick = onDelete, enabled = !loading,
            modifier = Modifier.padding(top = 28.dp).testTag("account-delete-entry")) {
            Text("회원 탈퇴", color = Fl.Muted, fontSize = 12.sp)
        }
    }
}


@Composable
internal fun AccountDeletionScreen(methods: AuthMethods?, providers: List<String>, password: String, confirmed: Boolean,
                                  loading: Boolean, error: String?, onPassword: (String) -> Unit,
                                  onConfirm: (Boolean) -> Unit, onDelete: () -> Unit,
                                  onSocial: (String) -> Unit, onBack: () -> Unit) {
    AuthFrame(onBack = { if (!loading) onBack() }) {
        OwnershipHeading("회원 탈퇴", "계정과 저장한 기사, 구독, 반응 내역이 삭제되며 복구할 수 없어요.", onBack, loading)
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = confirmed, onCheckedChange = onConfirm, enabled = !loading,
                modifier = Modifier.testTag("account-delete-confirm"))
            Text("안내를 확인했으며 계정을 삭제할게요.", color = Fl.Ink, fontSize = 13.sp, lineHeight = 21.sp,
                modifier = Modifier.weight(1f))
        }
        if (methods?.hasPassword == true) {
            OutlinedTextField(password, onPassword, modifier = Modifier.fillMaxWidth().testTag("account-delete-password"),
                label = { Text("현재 비밀번호") }, enabled = !loading, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(13.dp),
                colors = authFieldColors(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            Spacer(Modifier.height(16.dp))
            Button(onClick = onDelete, enabled = !loading && confirmed && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("account-delete-submit"),
                shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Text(if (loading) "처리 중…" else "회원 탈퇴", fontWeight = FontWeight.SemiBold)
            }
        }
        val linked = providers.filter { it in methods?.providers.orEmpty() }
        if (linked.isNotEmpty()) {
            AuthDivider("연결된 계정으로 본인 확인")
            SocialAuthButtons(linked, loading || !confirmed, onSocial)
        }
        if (methods != null && !methods.hasPassword && linked.isEmpty()) Text(
            "연결된 로그인 방법을 사용할 수 없어요. dl2026team28@gmail.com으로 문의해 주세요.",
            color = Fl.Muted, fontSize = 13.sp, lineHeight = 21.sp)
        OwnershipMessages(error)
        TextButton(onClick = onBack, enabled = !loading, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text("돌아가기", color = Fl.Muted)
        }
    }
}

@Composable
internal fun PrivacyInfoScreen(onBack: () -> Unit) {
    AuthFrame(onBack = onBack) {
        OwnershipHeading("개인정보 처리 안내", "FrameLESS의 계정 정보와 이용 기록 처리 안내예요.", onBack, false)
        listOf(
            "계정과 이용 기록" to "이메일과 계정 식별자, 저장·구독·반응 및 최근 열람 기록을 서비스 제공에 사용해요. 비밀번호는 해시로 보관하며, 소셜 로그인 제공자의 비밀번호는 받지 않아요.",
            "서비스 진단" to "Firebase를 통해 앱 이용 이벤트, 오류와 성능 정보를 확인해요. 인증번호·비밀번호·로그인 토큰은 진단 이벤트에 넣지 않아요.",
            "보관과 삭제" to "회원 탈퇴 시 계정과 연결된 개인 이용 기록을 삭제해요. 보안용 요청 제한 기록은 단기 만료되며, 백업과 외부 진단 서비스의 기록은 별도 보관 정책이 적용돼요. 공개 기사와 분석은 계정 삭제 대상이 아니에요.",
            "문의" to "개인정보 확인·삭제 문의: dl2026team28@gmail.com"
        ).forEach { (title, body) ->
            Text(title, color = Fl.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 7.dp))
            Text(body, color = Fl.Muted, fontSize = 13.sp, lineHeight = 23.sp)
        }
    }
}
