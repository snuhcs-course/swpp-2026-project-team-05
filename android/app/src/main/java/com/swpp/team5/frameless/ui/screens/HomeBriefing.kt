package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalUriHandler
import com.swpp.team5.frameless.data.WeatherSnapshot
import com.swpp.team5.frameless.data.MarketQuote
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.ui.theme.Fl
import java.util.Locale
import kotlin.math.roundToInt

internal enum class WeatherCondition(val label: String, val icon: Int) {
    CLEAR("맑음", R.drawable.ic_weather_clear),
    CLOUDY("흐림", R.drawable.ic_weather_cloudy),
    RAIN("비", R.drawable.ic_weather_rain),
    SNOW("눈", R.drawable.ic_weather_snow)
}

internal data class WeatherBriefing(
    val city: String = "서울",
    val temperature: String = "—",
    val condition: WeatherCondition? = null,
    val highLow: String = "— / —",
    val live: Boolean = false,
    /** When the provider observed these values, already formatted for display; null when unknown. */
    val observedAt: String? = null
)

internal fun WeatherSnapshot.briefing() = WeatherBriefing(city, "${temperature.roundToInt()}°",
    WeatherCondition.valueOf(condition), "${maximum.roundToInt()}° / ${minimum.roundToInt()}°", live = true,
    observedAt = formatNewsTimestamp(observedAt))

/** Today's high and low as shown on the tile ("14° / 4°"); dashes when either is missing. */
internal fun WeatherBriefing.highAndLow(): Pair<String, String> {
    val parts = highLow.split("/").map { it.trim() }
    return (parts.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: "—") to
        (parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: "—")
}

internal enum class MarketDirection { UP, DOWN, FLAT }

internal fun marketDirection(change: Double): MarketDirection = when {
    change > 0 -> MarketDirection.UP
    change < 0 -> MarketDirection.DOWN
    else -> MarketDirection.FLAT
}

internal fun marketChangeLabel(change: Double): String =
    if (change == 0.0) "0.00%" else String.format(Locale.US, "%+.2f%%", change)

internal data class MarketBriefing(
    val label: String,
    val value: String = "—",
    val changePercent: Double? = null,
    val currency: Boolean = false,
    val sourceUrl: String? = null,
    val observedAt: String? = null,
    val closed: Boolean = false
)

private val previewMarkets = listOf(
    MarketBriefing("KOSPI"),
    MarketBriefing("원·달러", currency = true),
    MarketBriefing("NASDAQ"),
    MarketBriefing("S&P 500")
)

internal fun marketBriefings(quotes: List<MarketQuote>): List<MarketBriefing> {
    val definitions = listOf(
        Triple("KOSPI", "KOSPI", "https://m.stock.naver.com/domestic/index/KOSPI"),
        Triple("USD_KRW", "원·달러", "https://m.stock.naver.com/marketindex/exchange/FX_USDKRW"),
        Triple("NASDAQ", "NASDAQ", "https://m.stock.naver.com/worldstock/index/.IXIC"),
        Triple("SP500", "S&P 500", "https://m.stock.naver.com/worldstock/index/.INX")
    )
    return definitions.map { (id, label, url) ->
        val quote = quotes.firstOrNull { it.id == id }
        MarketBriefing(label, quote?.let { String.format(Locale.US, "%,.2f", it.value) } ?: "—",
            quote?.changePercent, id == "USD_KRW", url.takeIf { quote != null }, quote?.observedAt, quote?.isClosed ?: false)
    }
}

/** Missing providers remain unavailable, never fabricated current values. */
@Composable
internal fun HomeBriefingStrip(
    weather: WeatherBriefing = WeatherBriefing(),
    markets: List<MarketBriefing> = previewMarkets
) {
    // Two tiles fill the width between the page margins, and scrolling snaps tile by tile, so at rest the strip
    // lines up with the 18dp margins of the rest of the home screen instead of running past the right edge.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tileWidth = ((maxWidth - BriefingMargin * 2 - BriefingGap) / 2).coerceAtLeast(MinBriefingWidth)
        val state = rememberLazyListState()
        LazyRow(
            state = state,
            modifier = Modifier.testTag("home-briefing"),
            horizontalArrangement = Arrangement.spacedBy(BriefingGap),
            contentPadding = PaddingValues(horizontal = BriefingMargin),
            flingBehavior = rememberSnapFlingBehavior(lazyListState = state)
        ) {
            item { WeatherBriefingCard(weather, tileWidth) }
            items(markets, key = MarketBriefing::label) { MarketBriefingCard(it, tileWidth) }
        }
    }
}

private val BriefingMargin = 18.dp
private val BriefingGap = 10.dp
private val MinBriefingWidth = 140.dp
private val DefaultBriefingWidth = 164.dp

@Composable
private fun briefingTile(weather: Boolean = false, width: Dp = DefaultBriefingWidth): Modifier {
    val shape = RoundedCornerShape(16.dp)
    val colors = when {
        weather && Fl.IsDark -> listOf(Color(0xFF28374A), Color(0xFF29313C))
        weather -> listOf(Color(0xFFEDF4FD), Color(0xFFF4F8FD))
        Fl.IsDark -> listOf(Color(0xFF2B2D31), Color(0xFF2B2D31))
        else -> listOf(Color(0xFFF4F5F7), Color(0xFFF4F5F7))
    }
    return Modifier.width(width).height(112.dp).clip(shape)
        .background(Brush.linearGradient(colors))
}

@Composable
internal fun WeatherBriefingCard(weather: WeatherBriefing, width: Dp = DefaultBriefingWidth) {
    val uri = LocalUriHandler.current
    var showSource by remember { mutableStateOf(false) }
    Column(briefingTile(weather = true, width = width).testTag("weather-briefing")
        .then(if (weather.live) Modifier.clickable { showSource = true } else Modifier)
        .padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(weather.city, fontSize = 11.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold, color = Fl.Ink2)
            Text(weather.condition?.label ?: "날씨", fontSize = 10.sp, lineHeight = 15.sp, color = Fl.Muted)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(weather.temperature, fontSize = 30.sp, lineHeight = 36.sp,
                letterSpacing = (-1.2).sp, fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold, color = Fl.Ink)
            Image(painterResource(weather.condition?.icon ?: R.drawable.ic_weather_unavailable),
                contentDescription = null, modifier = Modifier.size(52.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(weather.highLow, fontSize = 10.sp, lineHeight = 13.sp, color = Fl.Muted)
            if (weather.live) Icon(painterResource(R.drawable.ic_utility_info),
                contentDescription = "날씨 자세히 보기", tint = Fl.Muted,
                modifier = Modifier.size(14.dp))
        }
    }
    if (showSource) AlertDialog(
        onDismissRequest = { showSource = false },
        title = { Text("날씨 정보") },
        text = {
            Column {
                WeatherDetail(weather)
                Spacer(Modifier.height(16.dp))
                Text("${weather.city} 기준의 현재 날씨와 오늘 최고·최저 기온이에요. 온도는 반올림해 표시해요.",
                    fontSize = 12.sp, lineHeight = 18.sp, color = Fl.Muted)
                TextButton(onClick = { uri.openUri("https://open-meteo.com/") }) { Text("Open-Meteo") }
                TextButton(onClick = { uri.openUri("https://creativecommons.org/licenses/by/4.0/") }) {
                    Text("CC BY 4.0")
                }
            }
        },
        confirmButton = { TextButton(onClick = { showSource = false }) { Text("닫기") } },
        containerColor = Fl.Card, titleContentColor = Fl.Ink, textContentColor = Fl.Ink2
    )
}

/**
 * The larger view behind the weather tile: only the values the app already receives (place, current
 * temperature and condition, today's high and low, observation time). Nothing is forecast or estimated.
 */
@Composable
private fun WeatherDetail(weather: WeatherBriefing) {
    val (high, low) = weather.highAndLow()
    Column(Modifier.fillMaxWidth().testTag("weather-detail")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(weather.city, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Fl.Ink2)
                Text(weather.temperature, fontSize = 44.sp, lineHeight = 52.sp, letterSpacing = (-1.5).sp,
                    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, color = Fl.Ink)
                Text(weather.condition?.label ?: "날씨", fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    color = Fl.Ink2)
            }
            Image(painterResource(weather.condition?.icon ?: R.drawable.ic_weather_unavailable),
                contentDescription = null, modifier = Modifier.size(84.dp))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WeatherStat("오늘 최고", high, Modifier.weight(1f))
            WeatherStat("오늘 최저", low, Modifier.weight(1f))
        }
        weather.observedAt?.let {
            Text("$it 관측", fontSize = 12.sp, color = Fl.Muted, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun WeatherStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Fl.Inset)
        .padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, fontSize = 12.sp, color = Fl.Muted)
        Text(value, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif, color = Fl.Ink)
    }
}

@Composable
internal fun MarketBriefingCard(market: MarketBriefing, width: Dp = DefaultBriefingWidth) {
    val uri = LocalUriHandler.current
    val direction = market.changePercent?.let(::marketDirection) ?: MarketDirection.FLAT
    val changeColor = when (direction) {
        MarketDirection.UP -> if (Fl.IsDark) Color(0xFFFF8C83) else Color(0xFFC54642)
        MarketDirection.DOWN -> if (Fl.IsDark) Color(0xFF94B9FF) else Color(0xFF376DB7)
        MarketDirection.FLAT -> Fl.Muted
    }
    Column(briefingTile(width = width).testTag("market-briefing-${market.label}")
        .then(market.sourceUrl?.let { url ->
            Modifier.clickable { uri.openUri(url) }.semantics {
                stateDescription = "${if (market.currency) "은행 고시환율, " else ""}${if (market.closed) "마감, " else ""}${market.observedAt} 기준"
            }
        } ?: Modifier).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(market.label, fontSize = 12.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold, color = Fl.Ink2)
            Icon(painterResource(if (market.currency) R.drawable.ic_utility_exchange else R.drawable.ic_utility_index),
                contentDescription = null, tint = Fl.Muted.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
        }
        Text(market.value, fontSize = 21.sp, lineHeight = 28.sp, letterSpacing = (-0.5).sp,
            fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.SansSerif, color = Fl.Ink,
            style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.background(changeColor.copy(alpha = if (direction == MarketDirection.FLAT) 0f else 0.09f),
                RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (direction != MarketDirection.FLAT) {
                    Icon(painterResource(if (direction == MarketDirection.UP) R.drawable.ic_portal_triangle_up
                        else R.drawable.ic_portal_triangle_down),
                        contentDescription = if (direction == MarketDirection.UP) "상승" else "하락",
                        tint = changeColor, modifier = Modifier.size(7.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(market.changePercent?.let(::marketChangeLabel) ?: "—", color = changeColor,
                    fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}
