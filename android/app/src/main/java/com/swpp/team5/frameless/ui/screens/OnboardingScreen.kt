package com.swpp.team5.frameless.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.ui.components.BrandRow
import com.swpp.team5.frameless.ui.theme.Fl

@Composable
internal fun OnboardingScreen(
    onFinish: () -> Unit,
    onBack: () -> Unit = onFinish,
    onLogin: () -> Unit,
    showLogin: Boolean = true
) {
    BackHandler(onBack = onBack)

    Column(
        Modifier.fillMaxSize().background(Fl.Card),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandRow(modifier = Modifier.weight(1f), compact = true)
            IntroTextAction("건너뛰기", onFinish)
        }
        BoxWithConstraints(Modifier.weight(1f).widthIn(max = 480.dp).fillMaxWidth()) {
            val viewportHeight = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .heightIn(min = viewportHeight).padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                IntroExamples()
                Column(
                    Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .background(Fl.Accent, RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onFinish)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("뉴스 읽기 시작", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Fl.OnAccent)
                        Icon(painterResource(R.drawable.ic_portal_arrow_forward), null,
                            tint = Fl.OnAccent, modifier = Modifier.size(16.dp))
                    }
                    if (showLogin) IntroTextAction("로그인하러 가기", onLogin)
                }
            }
        }
    }
}

@Composable
private fun IntroTextAction(label: String, onClick: () -> Unit) {
    Text(
        label, fontSize = 13.sp, color = Fl.Muted,
        modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 14.dp)
    )
}

@Composable
private fun IntroExamples() {
    val highlight = Fl.InkDiff
    Column {
        Text(
            buildAnnotatedString {
                append("같은 사건,\n")
                withStyle(SpanStyle(color = highlight)) { append("다른 표현.") }
            },
            modifier = Modifier.semantics { heading() }.padding(bottom = 22.dp),
            fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-1.2).sp,
            fontWeight = FontWeight.ExtraBold, color = Fl.Ink
        )
        HorizontalDivider(color = Fl.Line)
        IntroExample("조세일보", "대통령은 개혁 과제를 둘러싼 ", "여권 내부의 반발과 이견", "을 비판했다.")
        HorizontalDivider(color = Fl.Line)
        IntroExample("경기일보", "대통령은 개혁에 따른 ", "반발에 편승하는 공인들", "을 향해 경고했다.")
        HorizontalDivider(color = Fl.Line)
        Text(
            "조세일보는 여권 내부의 이견을, 경기일보는 그 반발에 편승한 인물들의 행동을 강조했어요.",
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
                .drawBehind {
                    val stroke = 2.dp.toPx()
                    drawLine(highlight, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
                }
                .padding(start = 11.dp),
            fontSize = 13.sp, lineHeight = 21.sp, color = Fl.Ink2
        )
    }
}

@Composable
private fun IntroExample(publisher: String, before: String, phrase: String, after: String) {
    val highlight = Fl.InkDiff
    val tint = Fl.TintDiff
    Column(
        Modifier.fillMaxWidth().padding(vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(publisher, fontSize = 11.sp, color = Fl.Muted, fontWeight = FontWeight.SemiBold)
        Text(
            buildAnnotatedString {
                append(before)
                withStyle(SpanStyle(color = highlight, background = tint, fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline)) { append(phrase) }
                append(after)
            },
            fontSize = 15.sp, lineHeight = 24.sp, color = Fl.Ink
        )
    }
}
