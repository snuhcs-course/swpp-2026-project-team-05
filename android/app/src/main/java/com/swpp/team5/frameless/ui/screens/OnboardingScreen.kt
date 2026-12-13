package com.swpp.team5.frameless.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.ui.components.BrandRow
import com.swpp.team5.frameless.ui.theme.Fl
import com.swpp.team5.frameless.ui.theme.UiCopyStyle
import com.swpp.team5.frameless.ui.theme.OutlinedPill
import kotlin.math.roundToInt

private const val ExampleEntranceMillis = 680
private const val ExamplePauseMillis = 450
private const val SecondExampleStartMillis = ExampleEntranceMillis + ExamplePauseMillis
private const val ComparisonNoteStartMillis = SecondExampleStartMillis + ExampleEntranceMillis + ExamplePauseMillis
private const val ComparisonNoteEntranceMillis = 380
private const val ComparisonLiftStartMillis = ComparisonNoteStartMillis + ComparisonNoteEntranceMillis + 1600
private const val ComparisonLiftEndMillis = ComparisonLiftStartMillis + 560
private const val IntroCopyStartMillis = ComparisonLiftEndMillis + 110
private const val IntroSecondLineStartMillis = IntroCopyStartMillis + 890
private const val IntroActionsStartMillis = IntroSecondLineStartMillis + 890
private const val IntroDurationMillis = IntroActionsStartMillis + 390

@Composable
internal fun OnboardingScreen(
    onFinish: () -> Unit,
    onBack: () -> Unit = onFinish,
    onLogin: () -> Unit,
    showLogin: Boolean = true
) {
    val entrance = remember { Animatable(0f) }
    val elapsedMillis = remember { { entrance.value } }
    val cardLift = remember {
        derivedStateOf { introProgress(entrance.value, ComparisonLiftStartMillis, ComparisonLiftEndMillis) }
    }
    LaunchedEffect(Unit) {
        entrance.animateTo(
            IntroDurationMillis.toFloat(),
            tween(durationMillis = IntroDurationMillis, easing = LinearEasing)
        )
    }
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize().background(Fl.Card)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandRow(modifier = Modifier.weight(1f), compact = true)
            Text(
                "건너뛰기",
                fontSize = 14.sp,
                color = Fl.Muted,
                modifier = Modifier.heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onFinish)
                    .padding(horizontal = 10.dp, vertical = 14.dp)
            )
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val viewportHeight = (maxHeight - 32.dp).coerceAtLeast(0.dp)
            val arrangement = remember(viewportHeight) {
                IntroArrangement(viewportHeight) { cardLift.value }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = arrangement
            ) {
                ComparisonExamples(elapsedMillis)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "FrameLESS는 같은 사건을 전한 기사들의 표현을 나란히 보여줘요.",
                        modifier = Modifier.introEntrance(IntroCopyStartMillis, IntroCopyStartMillis + 700, elapsedMillis),
                        style = UiCopyStyle,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = Fl.Ink2
                    )
                    Text(
                        "판단은 여러분의 몫이에요.",
                        modifier = Modifier.introEntrance(
                            IntroSecondLineStartMillis, IntroSecondLineStartMillis + 680, elapsedMillis
                        ),
                        style = UiCopyStyle,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = Fl.Ink2
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)
                .introEntrance(IntroActionsStartMillis, IntroDurationMillis, elapsedMillis),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Fl.Accent, RoundedCornerShape(percent = 50))
                    .clickable(role = Role.Button, onClick = onFinish)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("시작하기", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Fl.OnAccent)
                Icon(painterResource(R.drawable.ic_portal_arrow_forward), contentDescription = null,
                    tint = Fl.OnAccent, modifier = Modifier.size(16.dp).testTag("onboarding-start-arrow"))
            }
            if (showLogin) {
                OutlinedPill("로그인하러 가기", onLogin, Modifier.fillMaxWidth().heightIn(min = 48.dp))
            }
        }
    }
}

@Composable
private fun ComparisonExamples(elapsedMillis: () -> Float) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ExampleCard(
            "조세일보 · 정치",
            "대통령은 개혁 과제를 둘러싼 ",
            "여권 내부의 반발과 이견",
            "을 비판했다.",
            Modifier.introEntrance(0, ExampleEntranceMillis, elapsedMillis)
        )
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("비교 포인트: ") }
                append("조세일보는 여권 내부의 이견을, 경기일보는 반발에 ‘편승’한 인물들의 행동을 강조해요.")
            },
            modifier = Modifier.fillMaxWidth().introEntrance(
                ComparisonNoteStartMillis,
                ComparisonNoteStartMillis + ComparisonNoteEntranceMillis,
                elapsedMillis
            )
                .background(Fl.TintDiff, RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            style = UiCopyStyle,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            color = Fl.InkDiff
        )
        ExampleCard(
            "경기일보 · 정치",
            "대통령은 개혁에 따른 ",
            "반발에 편승하는 공인들",
            "을 향해 경고했다.",
            Modifier.introEntrance(
                SecondExampleStartMillis,
                SecondExampleStartMillis + ExampleEntranceMillis,
                elapsedMillis
            )
        )
    }
}

private class IntroArrangement(
    private val viewportHeight: Dp,
    private val cardLift: () -> Float
) : Arrangement.Vertical {
    private val finalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
    override val spacing: Dp get() = finalArrangement.spacing

    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        with(finalArrangement) { arrange(totalSize, sizes, outPositions) }
        val comparisonHeight = sizes.firstOrNull() ?: return
        // Start inside the viewport even if larger text makes the full column scroll.
        val centeredTop = (viewportHeight.roundToPx() - comparisonHeight) / 2
        val distance = (centeredTop - outPositions[0]).coerceAtLeast(0)
        outPositions[0] += (distance * (1f - cardLift())).roundToInt()
    }
}

// Reserve space within each scene while keeping unrevealed elements out of the UI.
private fun Modifier.introEntrance(startMillis: Int, endMillis: Int, elapsedMillis: () -> Float): Modifier =
    layout { measurable, constraints ->
        val item = measurable.measure(constraints)
        layout(item.width, item.height) {
            if (elapsedMillis() >= startMillis) item.placeRelative(0, 0)
        }
    }.graphicsLayer {
        val progress = introProgress(elapsedMillis(), startMillis, endMillis)
        alpha = progress
        translationY = 8.dp.toPx() * (1f - progress)
    }

private fun introProgress(elapsedMillis: Float, startMillis: Int, endMillis: Int): Float =
    FastOutSlowInEasing.transform(((elapsedMillis - startMillis) / (endMillis - startMillis)).coerceIn(0f, 1f))

@Composable
private fun ExampleCard(
    caption: String,
    before: String,
    marked: String,
    after: String,
    modifier: Modifier = Modifier
) {
    val marker = Fl.TintDiff
    Column(
        modifier.fillMaxWidth()
            .background(Fl.Bg, RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(caption, fontSize = 12.sp, color = Fl.Muted)
        Text(
            buildAnnotatedString {
                append(before)
                withStyle(SpanStyle(background = marker, fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline)) { append(marked) }
                append(after)
            },
            fontFamily = Fl.Serif, fontSize = 16.sp, lineHeight = 27.sp, color = Fl.Ink
        )
    }
}
