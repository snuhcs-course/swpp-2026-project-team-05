package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.data.ComparisonArticleUi
import com.swpp.team5.frameless.data.ComparisonEvidenceUi
import com.swpp.team5.frameless.data.FindingUi
import com.swpp.team5.frameless.data.TextRange
import com.swpp.team5.frameless.ui.theme.Fl

/** One side of a paired expression, taken verbatim from stored finding or comparison evidence. */
internal data class ExpressionSide(
    /** Publisher name as stored; may be blank for the current article if the reader has none. */
    val publisher: String,
    val phrase: String,
    /** Surrounding sentence, possibly windowed with a leading "…"; empty when it would only repeat [phrase]. */
    val context: String,
    /** Where [phrase] sits inside [context], or null if it does not occur there. */
    val phraseInContext: IntRange?
)

/** [category] and [reason]: the pair's own A–G label and one-line reason, when its stored summary carries them. */
internal data class ExpressionPairUi(
    val current: ExpressionSide,
    val compared: ExpressionSide,
    val category: String? = null,
    val reason: String? = null
)

/** The rubric labels a stored comparison summary may start with ("<label>: <reason>"); see [categoryLabel]. */
private val PairCategoryLabels = "ABCDEFG".map { categoryLabel(it.toString()) }

/** Splits a comparison summary written as "<category label>: <reason>"; null for any other summary. */
internal fun pairRationale(summary: String): Pair<String, String>? {
    val label = PairCategoryLabels.firstOrNull { summary.startsWith("$it:") } ?: return null
    val reason = summary.removePrefix("$label:").trim()
    return if (reason.isEmpty()) null else label to reason
}

internal const val PAIR_HEADING = "표현 비교"
internal const val PAIR_CURRENT_ROLE = "현재 기사"
internal const val PAIR_COMPARED_ROLE = "다른 보도"
internal const val PAIR_CONNECTOR = "같은 내용을 이렇게 다르게"

/**
 * Pairs the selected finding's phrase with the matching phrase in one compared article.
 *
 * The compared side uses the page's first BODY evidence with a non-blank marker (the same passage the page
 * scrolls to), falling back to the first evidence of any scope. Returns null when either phrase is missing; no
 * text is ever generated or paraphrased.
 */
internal fun expressionPairFor(
    finding: FindingUi,
    sourcePublisher: String,
    page: ComparisonArticleUi
): ExpressionPairUi? {
    if (finding.markerText.isBlank()) return null
    val evidence = pairEvidence(page) ?: return null
    val rationale = pairRationale(evidence.summary)
    return ExpressionPairUi(
        current = expressionSide(sourcePublisher, finding.markerText, finding.sentenceText),
        compared = expressionSide(page.publisher.name, evidence.markerText, evidence.sentenceText),
        category = rationale?.first,
        reason = rationale?.second
    )
}

/** The compared side of a page: its first BODY evidence with words, else its first evidence with words. */
internal fun pairEvidence(page: ComparisonArticleUi): ComparisonEvidenceUi? =
    page.evidence.firstOrNull { it.scope == "BODY" && it.markerText.isNotBlank() }
        ?: page.evidence.firstOrNull { it.markerText.isNotBlank() }

/** A stretch of an article: [text], and where the compared [sentence] and [marker] lie in it. */
internal data class PassageExcerpt(val text: String, val sentence: IntRange, val marker: IntRange)

private fun endsSentence(body: String, i: Int): Boolean =
    body[i] == '\n' || (body[i] in ".?!" && (i + 1 == body.length || body[i + 1].isWhitespace()))

/**
 * The compared sentence of [body] with up to [around] sentences before and after it, each side capped at [maxSide]
 * characters (cut with "…"). Null when the ranges do not fit the body. Characters are never altered.
 */
internal fun passageExcerpt(
    body: String,
    sentence: TextRange,
    marker: TextRange,
    around: Int = 1,
    maxSide: Int = 220
): PassageExcerpt? {
    if (!sentence.isWithin(body) || !marker.isWithin(body) || marker.start < sentence.start || marker.end > sentence.end) {
        return null
    }
    var start = sentence.start
    repeat(around) {
        var j = start - 1
        while (j >= 0 && body[j].isWhitespace()) j--
        if (j < 0) return@repeat
        j--
        while (j >= 0 && !endsSentence(body, j)) j--
        start = j + 1
    }
    while (start < sentence.start && body[start].isWhitespace()) start++
    var end = sentence.end
    repeat(around) {
        var j = end
        while (j < body.length && body[j].isWhitespace()) j++
        if (j >= body.length) return@repeat
        while (j < body.length && !endsSentence(body, j)) j++
        end = if (j < body.length && body[j] != '\n') j + 1 else j
    }
    while (end > sentence.end && body[end - 1].isWhitespace()) end--
    val cutStart = start < sentence.start - maxSide
    val cutEnd = end > sentence.end + maxSide
    if (cutStart) start = sentence.start - maxSide
    if (cutEnd) end = sentence.end + maxSide
    // A run of blank lines between paragraphs (left where images or boxes were) reads as one line break.
    fun tidy(part: String) = part.replace(BlankLines, "\n")
    val before = (if (cutStart) "…" else "") + tidy(body.substring(start, sentence.start))
    val text = before + body.substring(sentence.start, sentence.end) +
        tidy(body.substring(sentence.end, end)) + if (cutEnd) "…" else ""
    val shift = before.length - sentence.start
    return PassageExcerpt(
        text,
        (sentence.start + shift) until (sentence.end + shift),
        (marker.start + shift) until (marker.end + shift)
    )
}

private val BlankLines = Regex("[ \\t]*\\n\\s*")

/** The short name of a wording's tone (server/wording_tone.py); null for no or an unknown tone. */
internal fun toneLabel(tone: String): String? = when (tone) {
    "POS" -> "기대·긍정"
    "FACT" -> "사실 전달"
    "NEG" -> "우려·비판"
    else -> null
}

/** The glance-list heading for the outlets whose wording has [tone]. */
internal fun toneTitle(tone: String): String? = when (tone) {
    "POS" -> "기대·긍정으로 전한 곳"
    "FACT" -> "사실만 전한 곳"
    "NEG" -> "우려·비판으로 전한 곳"
    else -> null
}

/** Whether the glance list groups this highlight's outlets by tone (any page has one) rather than by category. */
internal fun groupsByTone(finding: FindingUi): Boolean = finding.comparisons.any { toneTitle(it.tone) != null }

/** The glance-list heading a page sits under: its tone's heading, or its category when the list is by category. */
internal fun glanceHeading(finding: FindingUi, page: ComparisonArticleUi): String? =
    if (groupsByTone(finding)) toneTitle(page.tone) else pageCategory(page)

/**
 * The comparison pages in glance-list order. By tone: the current article's own tone first, then 사실 전달, then the
 * other tone (for a 사실 전달 article: 우려·비판, then 기대·긍정); pages without a tone last. Otherwise by category
 * ([pagesByCategory]). Pages are only reordered.
 */
internal fun pagesInGlanceOrder(finding: FindingUi): List<ComparisonArticleUi> {
    finding.groups?.let { groups ->
        val order = (groups.base + groups.groups.flatMap { g -> g.versions.flatten() }).distinct()
        return finding.comparisons.sortedBy { page -> order.indexOf(page.articleId).let { if (it < 0) order.size else it } }
    }
    if (!groupsByTone(finding)) return pagesByCategory(finding.comparisons)
    val order = when (finding.tone) {
        "POS" -> listOf("POS", "FACT", "NEG")
        "NEG" -> listOf("NEG", "FACT", "POS")
        else -> listOf("FACT", "NEG", "POS")
    }
    return finding.comparisons.sortedBy { page -> order.indexOf(page.tone).let { if (it < 0) order.size else it } }
}

/** The label of a message group's stance toward the highlight's target (SemEval-2016 favor / against / none). */
internal fun stanceLabel(stance: String): String = when (stance) {
    "AGAINST" -> "비판·우려"
    "FAVOR" -> "옹호·기대"
    else -> "중립"
}

internal enum class GlanceKind { BASE, GROUP, OTHER }

/**
 * One row of the grouped glance: outlets that share one wording. [pages] are their pager indices (the current
 * article has none); [phrase] is the shared wording.
 */
internal data class GlanceVersion(val pages: List<Int>, val includesCurrent: Boolean, val phrase: String)

/** A section of the grouped glance: the 기준 box, one message group (with [stance] and [headline]), or the rest. */
internal data class GlanceSection(
    val kind: GlanceKind,
    val versions: List<GlanceVersion>,
    val stance: String = "",
    val headline: String = ""
)

/**
 * The grouped glance of [finding] (pages already in [pagesInGlanceOrder]): the 기준 version, each message group with
 * its versions, then any page the stored groups do not cover (one row each, so every page stays reachable).
 * Null when the highlight has no stored groups.
 */
internal fun glanceSections(finding: FindingUi): List<GlanceSection>? {
    val groups = finding.groups ?: return null
    val index = finding.comparisons.withIndex().associate { (i, page) -> page.articleId to i }
    val covered = mutableSetOf<String>()
    fun version(ids: List<String>): GlanceVersion? {
        val pages = ids.mapNotNull(index::get)
        val current = finding.currentArticleId.isNotEmpty() && finding.currentArticleId in ids
        if (pages.isEmpty() && !current) return null
        covered += ids
        val phrase = if (current) finding.markerText
            else pages.firstNotNullOfOrNull { pairEvidence(finding.comparisons[it])?.markerText }.orEmpty()
        return GlanceVersion(pages, current, phrase)
    }
    val sections = mutableListOf<GlanceSection>()
    version(groups.base)?.let { sections += GlanceSection(GlanceKind.BASE, listOf(it)) }
    groups.groups.forEach { group ->
        val versions = group.versions.mapNotNull(::version)
        if (versions.isNotEmpty()) sections += GlanceSection(GlanceKind.GROUP, versions, group.stance, group.headline)
    }
    val rest = finding.comparisons.indices.filter { finding.comparisons[it].articleId !in covered }
    if (rest.isNotEmpty()) {
        sections += GlanceSection(GlanceKind.OTHER, rest.map { i ->
            GlanceVersion(listOf(i), false, pairEvidence(finding.comparisons[i])?.markerText.orEmpty())
        })
    }
    return sections
}

/** The section a pager page sits in, for the page's own heading. */
internal fun sectionOfPage(sections: List<GlanceSection>, page: Int): GlanceSection? =
    sections.firstOrNull { section -> section.versions.any { page in it.pages } }

/** A page's own category label from its stored summary; null when the summary carries none. */
internal fun pageCategory(page: ComparisonArticleUi): String? = pairEvidence(page)?.let { pairRationale(it.summary)?.first }

/**
 * The comparison pages with pages of the same category next to each other: categories in the order their first
 * page appears, pages without a category last. Pages are only reordered; none is added, dropped, or changed.
 */
internal fun pagesByCategory(pages: List<ComparisonArticleUi>): List<ComparisonArticleUi> {
    val order = pages.mapNotNull(::pageCategory).distinct()
    return pages.sortedBy { page -> pageCategory(page)?.let(order::indexOf) ?: order.size }
}

private fun expressionSide(publisher: String, phrase: String, sentence: String): ExpressionSide {
    val cleanPhrase = phrase.trim()
    val cleanSentence = sentence.trim()
    if (cleanSentence.isEmpty() || cleanSentence == cleanPhrase) {
        return ExpressionSide(publisher.trim(), cleanPhrase, "", null)
    }
    val (context, range) = contextWindow(cleanSentence, cleanPhrase)
    return ExpressionSide(publisher.trim(), cleanPhrase, context, range)
}

/**
 * Keeps the phrase visible in a short context preview: when the phrase starts more than [lead] characters into
 * the sentence, the sentence is cut to start [lead] characters before it, prefixed with "…". Characters are
 * never altered otherwise.
 */
internal fun contextWindow(sentence: String, phrase: String, lead: Int = 18): Pair<String, IntRange?> {
    val start = if (phrase.isEmpty()) -1 else sentence.indexOf(phrase)
    if (start < 0) return sentence to null
    if (start <= lead) return sentence to (start until start + phrase.length)
    val cut = start - lead
    val windowed = "…" + sentence.substring(cut)
    val shifted = start - cut + 1
    return windowed to (shifted until shifted + phrase.length)
}

private object PairTokens {
    val Card: Color @Composable @ReadOnlyComposable get() = Fl.Inset
    val CardBorder: Color @Composable @ReadOnlyComposable get() = Fl.Line
    val PhraseMark: Color @Composable @ReadOnlyComposable get() = Fl.TintDiff
    val Rule: Color @Composable @ReadOnlyComposable get() = Fl.Line
}

/**
 * Compact comparison card at the top of a comparison page: heading, then one off-white card with the current
 * article's expression, a centred connector between hairlines, and the other report's expression. Both sides use
 * one shared layout (pill, publisher, phrase, one context line); the filled versus outlined pill only marks which
 * article is open, never a judgment. Each side is read by screen readers as one unit; the hairlines are silent.
 */
@Composable
internal fun ExpressionPairPanel(pair: ExpressionPairUi, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp)) {
        Text(PAIR_HEADING, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HomeTokens.Navy)
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth()
                .background(PairTokens.Card, shape)
                .border(1.dp, PairTokens.CardBorder, shape)
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 14.dp)
        ) {
            ExpressionSideBlock(PAIR_CURRENT_ROLE, filledTag = true, side = pair.current)
            PairConnector()
            ExpressionSideBlock(PAIR_COMPARED_ROLE, filledTag = false, side = pair.compared)
        }
        if (pair.category != null && pair.reason != null) {
            Spacer(Modifier.height(10.dp))
            PairRationale(pair.category, pair.reason)
        }
    }
}

/** Why this pair was marked: its rubric label and the one-line reason written for this pair. */
@Composable
private fun PairRationale(category: String, reason: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
        SideTag(category, filled = false)
        Spacer(Modifier.height(6.dp))
        Text(reason, fontSize = 13.sp, lineHeight = 19.sp, color = Fl.Ink)
    }
}

@Composable
private fun SideTag(text: String, filled: Boolean) {
    val shape = RoundedCornerShape(5.dp)
    // Same size either way: both carry the 1dp border; only the fill differs.
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = if (filled) Fl.Card else HomeTokens.Navy,
        maxLines = 1,
        modifier = Modifier
            .background(if (filled) HomeTokens.Navy else Color.Transparent, shape)
            .border(1.dp, HomeTokens.Navy, shape)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

@Composable
private fun ExpressionSideBlock(role: String, filledTag: Boolean, side: ExpressionSide) {
    val phraseMarker = PairTokens.PhraseMark
    val phrase = remember(side, phraseMarker) {
        buildAnnotatedString {
            append("“")
            pushStyle(SpanStyle(background = phraseMarker))
            append(side.phrase)
            pop()
            append("”")
        }
    }
    val contextInk = Fl.Ink2
    val context = remember(side, contextInk) {
        buildAnnotatedString {
            append(side.context)
            side.phraseInContext?.let { range ->
                addStyle(
                    SpanStyle(color = contextInk, textDecoration = TextDecoration.Underline),
                    range.first, range.last + 1
                )
            }
        }
    }
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SideTag(role, filledTag)
            if (side.publisher.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    side.publisher,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Fl.Ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            phrase,
            fontFamily = Fl.Serif,
            fontSize = 22.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Fl.Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (side.context.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                context,
                fontFamily = Fl.Serif,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = Fl.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Centred connector text between two hairlines; the hairlines carry no semantics. */
@Composable
private fun PairConnector() {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(PairTokens.Rule))
        Text(
            PAIR_CONNECTOR,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = Fl.Muted,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
        Box(Modifier.weight(1f).height(1.dp).background(PairTokens.Rule))
    }
}
