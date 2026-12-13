package com.swpp.team5.frameless.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.sp

// Neutral Unicode line rules allow Hangul syllable breaks. Some OEMs keep whole
// Korean words even with WordBreak.Default for a Korean layout locale. This is
// typography only: the source string, app language and accessibility text stay intact.
internal val NewsLineBreak = LineBreak(LineBreak.Strategy.Simple,
    LineBreak.Strictness.Loose, LineBreak.WordBreak.Default)
internal val NewsTextLocales = LocaleList(Locale("und"))

// Short app guidance is easier to scan when Hangul wraps at word boundaries.
internal val UiCopyStyle = TextStyle(
    lineBreak = LineBreak.Heading.copy(wordBreak = LineBreak.WordBreak.Phrase),
    localeList = LocaleList(Locale("ko")),
    hyphens = Hyphens.None
)

val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
        lineBreak = NewsLineBreak,
        localeList = NewsTextLocales,
        hyphens = Hyphens.None
    )
    /* Other default text styles to override
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
    */
)
