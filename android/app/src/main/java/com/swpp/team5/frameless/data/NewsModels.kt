package com.swpp.team5.frameless.data

internal data class NewsUser(
    val id: String,
    val email: String?,
    val username: String,
    val isDeveloper: Boolean
)

internal data class AppSession(
    val user: NewsUser,
    val token: String,
    val expiresAt: String
) {
    val username: String get() = user.username
}

internal data class PublisherItem(
    val code: String,
    val name: String,
    val logoUrl: String?,
    val isFollowed: Boolean = false,
    val recentArticles: List<PublisherArticlePreview> = emptyList(),
    val followOrder: Int? = null
)

internal data class PublisherArticlePreview(
    val id: String,
    val title: String,
    val publishedAt: String,
    val thumbnailUrl: String? = null
)

internal enum class FeedScope(val wire: String, val label: String) {
    ALL("ALL", "최신"),
    FOLLOWING("FOLLOWING", "구독")
}

internal enum class NewsCategory(val wire: String, val label: String) {
    POLITICS("POLITICS", "정치"),
    SOCIETY("SOCIETY", "사회"),
    ECONOMY("ECONOMY", "경제");

    companion object {
        fun fromWire(value: String): NewsCategory = entries.firstOrNull { it.wire == value } ?: POLITICS
    }
}

internal enum class StoredAnalysisState {
    NOT_STARTED, UPDATING, READY, PARTIAL, FAILED;

    companion object {
        fun fromWire(value: String): StoredAnalysisState =
            entries.firstOrNull { it.name == value } ?: NOT_STARTED
    }
}

internal data class ArticleSummary(
    val id: String,
    val publisher: PublisherItem,
    val title: String,
    val category: NewsCategory,
    val publishedAt: String,
    val analysisState: StoredAnalysisState,
    val searchExcerpt: String? = null,
    val isSaved: Boolean = false,
    val savedAt: String? = null,
    val thumbnailUrl: String? = null
)

internal data class ArticlePage(
    val items: List<ArticleSummary>,
    val nextCursor: String?,
    val totalCount: Int? = null
)

internal data class StorySummary(
    val storyKey: String,
    val representativeArticle: ArticleSummary,
    val publisherCount: Int,
    val publishers: List<PublisherItem>,
    val latestPublishedAt: String
)

internal data class StoryPage(
    val items: List<StorySummary>,
    val nextCursor: String?
)

internal data class ArticleDetail(
    val id: String,
    val publisher: PublisherItem,
    val title: String,
    val body: String,
    val category: NewsCategory,
    val publishedAt: String,
    val originalUrl: String,
    val analysisState: StoredAnalysisState,
    val isSaved: Boolean = false,
    val contentHash: String = "",
    val images: List<ArticleImage> = emptyList(),
    val bodyFormatting: List<ArticleBodyRange> = emptyList()
)

internal enum class ArticleBodyKind { SUMMARY, CAPTION }
/** Code-point coordinates on the wire and in cache; never offsets into a rewritten body. */
internal data class ArticleBodyRange(val kind: ArticleBodyKind, val start: Int, val end: Int)

internal data class ArticleImage(
    val url: String, val width: Int, val height: Int,
    val bodyOffset: Int?, val caption: String? = null, val altText: String? = null
) {
    val aspectRatio: Float get() = width.toFloat() / height
}

/** Logical Reader position in verified source UTF-16 coordinates, independent of image pixels. */
internal data class ReaderTextAnchor(val contentHash: String, val offset: Int, val viewportY: Float)

/** Optional metadata may never hide valid text or bypass analysis validation. */
internal fun articleImageOrNull(url: String?, width: Int?, height: Int?, bodyOffset: Int?,
                                bodyLength: Int, caption: String?, altText: String?): ArticleImage? {
    val validUrl = articleImageUrlOrNull(url) ?: return null
    if (width == null || height == null || width <= 0 || height <= 0 ||
        (bodyOffset != null && bodyOffset !in 0..bodyLength)) return null
    if (listOf(caption, altText).any { it?.contains('\u0000') == true }) return null
    return ArticleImage(validUrl, width, height, bodyOffset, caption, altText)
}

internal fun articleImageUrlOrNull(url: String?): String? {
    if (url.isNullOrBlank() || url.length > 2048) return null
    val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null ||
        uri.rawQuery != null || uri.rawFragment != null || uri.port !in listOf(-1, 443)) return null
    return url
}

internal data class TrendItem(
    val kind: String,
    val rank: Int?,
    val previousRank: Int?,
    val movement: String?,
    val story: StorySummary
)

internal data class TrendPage(
    val calculatedAt: String,
    val isStale: Boolean,
    val items: List<TrendItem>
)

/** API offsets are Unicode code points. They are converted before reaching Compose. */
internal data class ApiSentence(val start: Int, val end: Int, val text: String)
internal data class ApiMarker(val startInSentence: Int, val endInSentence: Int, val text: String)
internal data class ApiEvidence(
    val scope: String,
    val sentence: ApiSentence,
    val marker: ApiMarker,
    val targetOwner: String,
    val targetSpeakerLabel: String?,
    val comparisonSummary: String
)
internal data class ApiComparisonArticle(
    val articleId: String,
    val publisher: PublisherItem,
    val title: String,
    val publishedAt: String,
    val originalUrl: String,
    val body: String,
    val evidence: List<ApiEvidence>,
    /** How this outlet's wording presents the fact (server/wording_tone.py): POS, FACT, NEG, or "". */
    val tone: String = ""
)
internal data class ApiFinding(
    val id: String,
    val categories: List<String>,
    val scope: String,
    val sentence: ApiSentence,
    val marker: ApiMarker,
    val explanation: String,
    val comparisonOverview: String,
    val comparisons: List<ApiComparisonArticle>,
    val tone: String = "",
    val groups: WordingGroupsUi? = null
)
/**
 * One highlight's wordings (server/wording_groups.py): the plainest version (기준) and the other versions grouped by
 * what they want the reader to take away. A version lists the article ids that share one wording; ids are the
 * current article's or its comparison pages'. Stance toward [WordingGroupsUi.target]: AGAINST, FAVOR or NONE.
 */
internal data class WordingGroupUi(val headline: String, val stance: String, val versions: List<List<String>>)
internal data class WordingGroupsUi(val target: String, val base: List<String>, val groups: List<WordingGroupUi>)
/** Economic lens (specs/features/economic-lens.md): the event and each outlet's view of it in its own words. */
internal data class ApiEconomicView(
    val channels: List<String>,
    val stance: String,
    val direction: String?,
    val phrase: String,
    val scope: String,
    val sentence: ApiSentence
)
/** The article's stance toward the event (FAVOR, AGAINST, CONCERN, OPTIMISM, NEUTRAL) and one summary line. */
internal data class EconomicPositionUi(val stance: String, val summary: String)
internal data class ApiEconomicOutlet(
    val articleId: String,
    val publisher: PublisherItem,
    val title: String,
    val views: List<ApiEconomicView>,
    val position: EconomicPositionUi? = null
)
internal data class ApiEconomicLens(
    val event: String,
    val views: List<ApiEconomicView>,
    val others: List<ApiEconomicOutlet>,
    val position: EconomicPositionUi? = null
)
/** View card (server/view_card.py): what a politics or society article focuses on, and how the other outlets lean. */
internal data class ViewCardGroupUi(val label: String, val count: Int)
/** Another outlet's article on the event, opened from the card. */
internal data class ViewCardArticleUi(val articleId: String, val publisher: PublisherItem)
internal data class ViewCardItemUi(val label: String, val articles: List<ViewCardArticleUi>)
/** One side: this article's side, neutral or fact, the other side (or favor / neutral / against). */
internal data class ViewCardSideUi(val side: String, val title: String, val items: List<ViewCardItemUi>)
internal data class ViewCardUi(
    val sentence: String,
    val others: List<ViewCardGroupUi>,
    val sides: List<ViewCardSideUi> = emptyList()
)
internal data class ApiArticleAnalysis(
    val state: StoredAnalysisState,
    val version: String,
    val findings: List<ApiFinding>,
    val sourceContentHash: String = "",
    val rawJson: String = "",
    val economic: ApiEconomicLens? = null,
    val viewCard: ViewCardUi? = null
)

internal data class TextRange(val start: Int, val end: Int) {
    fun isWithin(text: String): Boolean = start >= 0 && end > start && end <= text.length
}

internal data class FindingUi(
    val id: String,
    val categories: List<String>,
    val scope: String,
    val sentenceRange: TextRange,
    val sentenceText: String,
    val markerRange: TextRange,
    val markerText: String,
    val explanation: String,
    val comparisonOverview: String,
    val comparisons: List<ComparisonArticleUi>,
    val tone: String = "",
    /** Present only when stored for this highlight; ids are [currentArticleId] or a page in [comparisons]. */
    val groups: WordingGroupsUi? = null,
    val currentArticleId: String = ""
)

internal data class ComparisonEvidenceUi(
    val scope: String,
    val sentenceRange: TextRange,
    val sentenceText: String,
    val markerRange: TextRange,
    val markerText: String,
    val owner: String,
    val speakerLabel: String?,
    val summary: String
)

internal data class ComparisonArticleUi(
    val articleId: String,
    val publisher: PublisherItem,
    val title: String,
    val publishedAt: String,
    val originalUrl: String,
    val body: String,
    val evidence: List<ComparisonEvidenceUi>,
    val tone: String = ""
)

/** A view of the current article carries its sentence and phrase ranges (UTF-16); other outlets' views do not. */
internal data class EconomicViewUi(
    val channels: List<String>,
    val stance: String,
    val direction: String?,
    val phrase: String,
    val scope: String,
    val sentenceRange: TextRange? = null,
    val phraseRange: TextRange? = null
)
internal data class EconomicOutletUi(
    val articleId: String,
    val publisher: PublisherItem,
    val title: String,
    val views: List<EconomicViewUi>,
    val position: EconomicPositionUi? = null
)
internal data class EconomicLensUi(
    val event: String,
    val views: List<EconomicViewUi>,
    val others: List<EconomicOutletUi>,
    val position: EconomicPositionUi? = null
)

internal data class ArticleAnalysisUi(
    val state: StoredAnalysisState,
    val version: String,
    val findings: List<FindingUi>,
    val discardedMarkerCount: Int = 0,
    val economic: EconomicLensUi? = null,
    val viewCard: ViewCardUi? = null
)

internal class NewsApiException(
    val code: String,
    override val message: String,
    val fields: Map<String, String> = emptyMap(),
    val retryAfterSeconds: Long? = null
) : IllegalStateException(message)
