package com.swpp.team5.frameless.data

import com.swpp.team5.frameless.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

/** Link analysis searches other outlets and runs the model on the server: one to two minutes, a few at most. */
internal const val LINK_ANALYSIS_TIMEOUT_MS = 300_000

internal const val LINK_ANALYSIS_NOT_DEPLOYED_MESSAGE =
    "링크 분석은 서버 업데이트 후 사용할 수 있어요. 지금은 링크 입력 화면만 미리 볼 수 있어요."

/**
 * A server without the link analysis API answers with a page that is not the API's JSON (404, 405 or a rejected
 * request): the reader is told the feature arrives with a server update. Errors from the API itself pass through.
 */
internal fun linkAnalysisError(error: NewsApiException): NewsApiException {
    val missingApi = error.code in setOf("HTTP_404", "HTTP_405") ||
        (error.code == "INVALID_RESPONSE" && listOf("HTTP 400", "HTTP 404", "HTTP 405").any { it in error.message })
    return if (missingApi) NewsApiException("LINK_ANALYSIS_NOT_DEPLOYED", LINK_ANALYSIS_NOT_DEPLOYED_MESSAGE) else error
}

/** Keep discovery usable while an older server deployment does not expose the grouped story endpoint yet. */
internal fun storyFeedApiUnavailable(error: NewsApiException): Boolean =
    error.code in setOf("HTTP_404", "HTTP_405") ||
        (error.code == "INVALID_RESPONSE" &&
            listOf("HTTP 400", "HTTP 404", "HTTP 405").any { it in error.message })

private fun ArticlePage.asSingletonStories(): StoryPage = StoryPage(
    items = items.map { article ->
        StorySummary(
            storyKey = "article:${article.id}",
            representativeArticle = article,
            publisherCount = 1,
            publishers = listOf(article.publisher),
            latestPublishedAt = article.publishedAt
        )
    },
    nextCursor = nextCursor
)

internal interface NewsService {
    suspend fun markets(): List<MarketQuote> = throw NewsApiException("UNSUPPORTED", "시세를 불러오지 못했어요.")
    suspend fun weather(): WeatherSnapshot = throw NewsApiException("UNSUPPORTED", "날씨를 불러오지 못했어요.")
    suspend fun reactions(token: String?, articleId: String): ArticleReactions = throw NewsApiException("UNSUPPORTED", "반응을 불러오지 못했어요.")
    suspend fun setReaction(token: String, articleId: String, kind: ReactionKind?): ArticleReactions = throw NewsApiException("UNSUPPORTED", "반응을 저장하지 못했어요.")
    suspend fun homeHighlights(token: String?): HomeHighlights = throw NewsApiException("UNSUPPORTED", "홈 소식을 불러오지 못했어요.")
    suspend fun trends(token: String?): TrendPage = throw NewsApiException("UNSUPPORTED", "트렌드를 불러오지 못했어요.")
    suspend fun recordView(token: String?, guestId: String?, articleId: String) = Unit
    suspend fun register(email: String, username: String, password: String,
                         confirmation: String, proof: EmailProof): AppSession
    suspend fun authOptions(): AuthOptions = AuthOptions()
    suspend fun startEmail(email: String, purpose: String, token: String?): EmailChallenge = authUnsupported()
    suspend fun verifyEmail(token: String, proof: EmailProof): AuthMethods = authUnsupported()
    suspend fun authMethods(token: String): AuthMethods = authUnsupported()
    suspend fun deletionChallenge(token: String, provider: String): SocialChallenge = authUnsupported()
    suspend fun deleteAccount(token: String, password: String?, challenge: SocialChallenge?, idToken: String?): Unit = authUnsupported()
    suspend fun resetPassword(proof: EmailProof, password: String, confirmation: String): Unit = authUnsupported()
    suspend fun socialChallenge(provider: String, token: String?): SocialChallenge = authUnsupported()
    suspend fun socialLogin(challenge: SocialChallenge, idToken: String): AppSession = authUnsupported()
    suspend fun linkSocial(token: String, challenge: SocialChallenge, idToken: String): AuthMethods = authUnsupported()
    suspend fun login(identifier: String, password: String): AppSession
    suspend fun me(token: String): NewsUser
    suspend fun logout(token: String)
    suspend fun publishers(token: String?): List<PublisherItem>
    suspend fun replaceFollowedPublishers(token: String, publisherCodes: Set<String>): List<String>
    suspend fun articles(token: String?, category: NewsCategory?, scope: FeedScope,
                         cursor: String? = null, limit: Int = 20,
                         query: String? = null): ArticlePage
    suspend fun stories(token: String?, category: NewsCategory?, scope: FeedScope,
                        cursor: String? = null, limit: Int = 20): StoryPage {
        val page = articles(token, category, scope, cursor, limit)
        return page.asSingletonStories()
    }
    suspend fun publisherArticles(token: String?, publisherCode: String,
                                  cursor: String? = null, limit: Int = 20): ArticlePage =
        articles(token, null, FeedScope.ALL, cursor, limit).let { page ->
            page.copy(items = page.items.filter { it.publisher.code == publisherCode })
        }
    suspend fun article(token: String?, articleId: String): ArticleDetail
    suspend fun analysis(token: String?, articleId: String): ApiArticleAnalysis
    suspend fun savedArticles(token: String, cursor: String? = null,
                              limit: Int = 20): ArticlePage
    suspend fun saveArticle(token: String, articleId: String)
    suspend fun removeSavedArticle(token: String, articleId: String)
    /** Analyses a pasted article link on the server and returns the stored source article's id. */
    suspend fun analyzeLink(token: String?, url: String): String =
        throw NewsApiException("UNSUPPORTED", "링크 분석을 사용할 수 없어요.")
}

internal object NewsApi : NewsService {
    private val client by lazy { NewsApiClient(BuildConfig.BACKEND_BASE_URL) }
    override suspend fun weather() = client.weather()
    override suspend fun markets() = client.markets()
    override suspend fun reactions(token: String?, articleId: String) = client.reactions(token, articleId)
    override suspend fun setReaction(token: String, articleId: String, kind: ReactionKind?) = client.setReaction(token, articleId, kind)
    override suspend fun homeHighlights(token: String?) = client.homeHighlights(token)
    override suspend fun trends(token: String?) = client.trends(token)
    override suspend fun recordView(token: String?, guestId: String?, articleId: String) =
        client.recordView(token, guestId, articleId)

    override suspend fun register(email: String, username: String, password: String,
                                  confirmation: String, proof: EmailProof): AppSession =
        client.register(email, username, password, confirmation, proof)
    override suspend fun authOptions() = client.authOptions()
    override suspend fun startEmail(email: String, purpose: String, token: String?) = client.startEmail(email, purpose, token)
    override suspend fun verifyEmail(token: String, proof: EmailProof) = client.verifyEmail(token, proof)
    override suspend fun authMethods(token: String) = client.authMethods(token)
    override suspend fun deletionChallenge(token: String, provider: String) = client.deletionChallenge(token, provider)
    override suspend fun deleteAccount(token: String, password: String?, challenge: SocialChallenge?, idToken: String?) =
        client.deleteAccount(token, password, challenge, idToken)
    override suspend fun resetPassword(proof: EmailProof, password: String, confirmation: String) = client.resetPassword(proof, password, confirmation)
    override suspend fun socialChallenge(provider: String, token: String?) = client.socialChallenge(provider, token)
    override suspend fun socialLogin(challenge: SocialChallenge, idToken: String) = client.socialLogin(challenge, idToken)
    override suspend fun linkSocial(token: String, challenge: SocialChallenge, idToken: String) = client.linkSocial(token, challenge, idToken)
    override suspend fun login(identifier: String, password: String): AppSession =
        client.login(identifier, password)
    override suspend fun me(token: String): NewsUser = client.me(token)
    override suspend fun logout(token: String) = client.logout(token)
    override suspend fun publishers(token: String?): List<PublisherItem> = client.publishers(token)
    override suspend fun replaceFollowedPublishers(token: String, publisherCodes: Set<String>) =
        client.replaceFollowedPublishers(token, publisherCodes)
    override suspend fun articles(token: String?, category: NewsCategory?,
                                  scope: FeedScope, cursor: String?, limit: Int,
                                  query: String?): ArticlePage =
        client.articles(token, category, scope, cursor, limit, query)
    override suspend fun stories(token: String?, category: NewsCategory?, scope: FeedScope,
                                 cursor: String?, limit: Int): StoryPage =
        client.stories(token, category, scope, cursor, limit)
    override suspend fun publisherArticles(token: String?, publisherCode: String,
                                           cursor: String?, limit: Int): ArticlePage =
        client.publisherArticles(token, publisherCode, cursor, limit)
    override suspend fun article(token: String?, articleId: String): ArticleDetail =
        client.article(token, articleId)
    override suspend fun analysis(token: String?, articleId: String): ApiArticleAnalysis =
        client.analysis(token, articleId)
    override suspend fun savedArticles(token: String, cursor: String?, limit: Int): ArticlePage =
        client.savedArticles(token, cursor, limit)
    override suspend fun saveArticle(token: String, articleId: String) =
        client.saveArticle(token, articleId)
    override suspend fun removeSavedArticle(token: String, articleId: String) =
        client.removeSavedArticle(token, articleId)
    override suspend fun analyzeLink(token: String?, url: String): String = client.analyzeLink(token, url)
}

internal class NewsApiClient(baseUrl: String) {
    private val baseUrl = baseUrl.trimEnd('/')
    @Volatile private var groupedStoryRouteAvailable: Boolean? = null

    suspend fun markets(): List<MarketQuote> {
        val root = request("GET", "/api/v1/markets", connectTimeoutMs = 5_000, readTimeoutMs = 8_000)
        val array = root.optJSONArray("items") ?: throw NewsApiException("INVALID_RESPONSE", "시세를 읽지 못했어요.")
        if (array.length() !in 1..4) throw NewsApiException("INVALID_RESPONSE", "시세를 읽지 못했어요.")
        val rows = List(array.length()) { index ->
            val row = array.optJSONObject(index) ?: throw NewsApiException("INVALID_RESPONSE", "시세를 읽지 못했어요.")
            val id = row.requireString("id")
            val value = (row.opt("value") as? Number)?.toDouble()
            val percent = (row.opt("change_percent") as? Number)?.toDouble()
            val timestamp = row.requireString("observed_at")
            if (id !in setOf("KOSPI", "USD_KRW", "NASDAQ", "SP500") ||
                value == null || !value.isFinite() || value <= 0 || percent == null || !percent.isFinite() ||
                row.opt("is_closed") !is Boolean ||
                runCatching { java.time.OffsetDateTime.parse(timestamp) }.isFailure) {
                throw NewsApiException("INVALID_RESPONSE", "시세를 읽지 못했어요.")
            }
            MarketQuote(id, value, percent, timestamp, row.getBoolean("is_closed"))
        }
        if (rows.isEmpty() || rows.map { it.id }.distinct().size != rows.size)
            throw NewsApiException("INVALID_RESPONSE", "시세를 읽지 못했어요.")
        return rows
    }

    suspend fun weather(): WeatherSnapshot {
        val root = request("GET", "/api/v1/weather", connectTimeoutMs = 5_000, readTimeoutMs = 8_000)
        fun number(key: String): Double {
            val raw = root.opt(key)
            return (raw as? Number)?.toDouble()?.takeIf { it.isFinite() }
                ?: throw NewsApiException("INVALID_RESPONSE", "날씨를 읽지 못했어요.")
        }
        val condition = root.requireString("condition")
        val timestamp = root.requireString("observed_at")
        val minimum = number("minimum")
        val maximum = number("maximum")
        if (condition !in setOf("CLEAR", "CLOUDY", "RAIN", "SNOW") || minimum > maximum ||
            runCatching { java.time.OffsetDateTime.parse(timestamp) }.isFailure) {
            throw NewsApiException("INVALID_RESPONSE", "날씨를 읽지 못했어요.")
        }
        return WeatherSnapshot(root.requireString("city"), number("temperature"), minimum, maximum, condition, timestamp)
    }

    suspend fun reactions(token: String?, articleId: String): ArticleReactions =
        reactionPayload(request("GET", "/api/v1/articles/${encode(articleId)}/reactions", token = token), articleId)

    suspend fun setReaction(token: String, articleId: String, kind: ReactionKind?): ArticleReactions =
        reactionPayload(request(if (kind == null) "DELETE" else "PUT",
            "/api/v1/articles/${encode(articleId)}/reactions", token = token,
            body = kind?.let { JSONObject().put("reaction", it.name) }), articleId)

    private fun reactionPayload(root: JSONObject, articleId: String): ArticleReactions {
        val counts = root.requireObject("counts")
        val selected = if (root.has("my_reaction") && root.isNull("my_reaction")) null
            else ReactionKind.entries.firstOrNull { it.name == root.requireString("my_reaction") }
                ?: throw NewsApiException("INVALID_RESPONSE", "반응을 읽지 못했어요.")
        if (root.requireString("article_id") != articleId) throw NewsApiException("INVALID_RESPONSE", "반응을 읽지 못했어요.")
        val values = ReactionKind.entries.associateWith { kind ->
            val raw = counts.opt(kind.name)
            if (raw !is Number || raw.toLong() < 0 || raw.toDouble() != raw.toLong().toDouble())
                throw NewsApiException("INVALID_RESPONSE", "반응을 읽지 못했어요.")
            raw.toLong()
        }
        return ArticleReactions(articleId, values, selected)
    }

    suspend fun homeHighlights(token: String?): HomeHighlights {
        val root = request("GET", "/api/v1/home-highlights", token = token)
        fun timestamp(value: String): String {
            if (runCatching { java.time.OffsetDateTime.parse(value) }.isFailure)
                throw NewsApiException("INVALID_RESPONSE", "홈 소식을 읽지 못했어요.")
            return value
        }
        if (!root.has("breaking") || !root.has("issue")) throw NewsApiException("INVALID_RESPONSE", "홈 소식을 읽지 못했어요.")
        val breaking = if (root.isNull("breaking")) null else root.requireObject("breaking").let {
            BreakingHeadline(articleSummary(it.requireObject("article")), timestamp(it.requireString("expires_at")))
        }
        val issue = if (root.isNull("issue")) null else root.requireObject("issue").let {
            val count = it.optLong("reaction_user_count", 0)
            if (count < 1) throw NewsApiException("INVALID_RESPONSE", "홈 소식을 읽지 못했어요.")
            IssueHeadline(storySummary(it.requireObject("story")), count)
        }
        val issues = decodeHomeIssuePlaylist(root.opt("issues"), issue) { storySummary(it) }
        return HomeHighlights(timestamp(root.requireString("generated_at")), breaking, issue, issues)
    }

    suspend fun trends(token: String?): TrendPage {
        val root = request("GET", "/api/v1/trends", token = token)
        val calculatedAt = root.requireString("calculated_at")
        if (runCatching { java.time.OffsetDateTime.parse(calculatedAt) }.isFailure || !root.has("items")) {
            throw NewsApiException("INVALID_RESPONSE", "트렌드를 읽지 못했어요.")
        }
        return TrendPage(calculatedAt, root.optBoolean("is_stale"),
            root.optJSONArray("items").orEmptyObjects().map { row ->
                val kind = row.requireString("kind")
                if (kind !in setOf("POPULAR", "LATEST")) throw NewsApiException("INVALID_RESPONSE", "트렌드를 읽지 못했어요.")
                TrendItem(kind, row.optInt("rank").takeUnless { row.isNull("rank") },
                    row.optInt("previous_rank").takeUnless { row.isNull("previous_rank") },
                    row.optString("movement").takeUnless { row.isNull("movement") || it.isBlank() },
                    storySummary(row.requireObject("story")))
            })
    }

    suspend fun recordView(token: String?, guestId: String?, articleId: String) {
        request("POST", "/api/v1/articles/${encode(articleId)}/view", token = token,
            body = JSONObject(), allowEmpty = true, readTimeoutMs = 3_000, connectTimeoutMs = 3_000,
            extraHeaders = guestId?.let { mapOf("X-Guest-Viewer" to it) }.orEmpty())
    }

    suspend fun register(email: String, username: String, password: String,
                         confirmation: String, proof: EmailProof): AppSession = request(
        method = "POST",
        path = "/api/v1/auth/register",
        body = JSONObject()
            .put("email", email)
            .put("username", username)
            .put("password", password)
            .put("password_confirmation", confirmation)
            .put("challenge_id", proof.challengeId).put("verification_code", proof.code)
    ).let(::session)

    suspend fun authOptions(): AuthOptions = request("GET", "/api/v1/auth/options").let {
        AuthOptions(it.getBoolean("email_enabled"), it.nullableString("google_client_id"), it.nullableString("kakao_native_key"))
    }
    suspend fun startEmail(email: String, purpose: String, token: String?): EmailChallenge =
        request("POST", "/api/v1/auth/email/start", token = token,
            body = JSONObject().put("email", email).put("purpose", purpose)).let {
            EmailChallenge(it.requireString("challenge_id"), it.requireString("expires_at"), it.getLong("retry_after").coerceIn(1, 3600))
        }
    suspend fun verifyEmail(token: String, proof: EmailProof) =
        request("POST", "/api/v1/auth/email/verify", token = token, body = proofBody(proof)).let(::authMethods)
    suspend fun authMethods(token: String) = request("GET", "/api/v1/auth/methods", token = token).let(::authMethods)
    private fun authMethods(root: JSONObject) = AuthMethods(root.nullableString("email"), root.getBoolean("email_verified"),
        root.getBoolean("has_password"), root.getJSONArray("providers").let { values ->
            (0 until values.length()).map { values.getString(it) }.toSet()
        })
    suspend fun resetPassword(proof: EmailProof, password: String, confirmation: String) {
        request("POST", "/api/v1/auth/password/reset", body = proofBody(proof).put("password", password)
            .put("password_confirmation", confirmation), allowEmpty = true)
    }
    suspend fun socialChallenge(provider: String, token: String?): SocialChallenge =
        request("POST", "/api/v1/auth/social/challenge", token = token,
            body = JSONObject().put("provider", provider).put("action", if (token == null) "LOGIN" else "LINK")).let {
                SocialChallenge(it.requireString("challenge_id"), it.requireString("nonce"), it.requireString("client_id"))
            }
    suspend fun socialLogin(challenge: SocialChallenge, idToken: String) =
        request("POST", "/api/v1/auth/social", body = socialBody(challenge, idToken)).let(::session)
    suspend fun linkSocial(token: String, challenge: SocialChallenge, idToken: String) =
        request("POST", "/api/v1/auth/social", token = token, body = socialBody(challenge, idToken)).let(::authMethods)
    suspend fun deletionChallenge(token: String, provider: String): SocialChallenge =
        request("POST", "/api/v1/auth/social/challenge", token = token,
            body = JSONObject().put("provider", provider).put("action", "CLOSE")).let {
            SocialChallenge(it.requireString("challenge_id"), it.requireString("nonce"), it.requireString("client_id"))
        }
    suspend fun deleteAccount(token: String, password: String?, challenge: SocialChallenge?, idToken: String?) {
        val body = JSONObject().put("confirm", true)
        if (password != null) body.put("password", password)
        else { body.put("challenge_id", challenge?.id); body.put("id_token", idToken) }
        request("POST", "/api/v1/auth/account/delete", token = token, body = body, allowEmpty = true)
    }
    private fun proofBody(proof: EmailProof) = JSONObject().put("challenge_id", proof.challengeId).put("verification_code", proof.code)
    private fun socialBody(challenge: SocialChallenge, idToken: String) = JSONObject().put("challenge_id", challenge.id).put("id_token", idToken)
    private fun JSONObject.nullableString(key: String) = optString(key).takeIf { !isNull(key) && it.isNotBlank() }

    suspend fun login(identifier: String, password: String): AppSession = request(
        method = "POST",
        path = "/api/v1/auth/login",
        body = JSONObject().put("identifier", identifier).put("password", password)
    ).let(::session)

    suspend fun me(token: String): NewsUser = request("GET", "/api/v1/auth/me", token = token)
        .requireObject("user").let(::user)

    suspend fun logout(token: String) {
        request("POST", "/api/v1/auth/logout", token = token, allowEmpty = true)
    }

    suspend fun publishers(token: String?): List<PublisherItem> =
        request("GET", "/api/v1/publishers", token = token)
            .optJSONArray("items").orEmptyObjects().map(::publisher)

    suspend fun replaceFollowedPublishers(token: String, publisherCodes: Set<String>): List<String> {
        val codes = JSONArray().apply { publisherCodes.sorted().forEach(::put) }
        val root = request(
            "PUT",
            "/api/v1/me/followed-publishers",
            token = token,
            body = JSONObject().put("publisher_codes", codes)
        )
        return root.optJSONArray("publisher_codes").orEmptyStrings()
    }

    suspend fun articles(token: String?, category: NewsCategory?,
                         scope: FeedScope = FeedScope.ALL, cursor: String? = null,
                         limit: Int = 20, query: String? = null): ArticlePage {
        val queryString = buildList {
            category?.let { add("category=${encode(it.wire)}") }
            add("scope=${encode(scope.wire)}")
            add("limit=$limit")
            query?.takeIf { it.isNotBlank() }?.let {
                add("q=${encode(it)}")
                add("include_total=0")
            }
            cursor?.let { add("cursor=${encode(it)}") }
        }.joinToString("&")
        val root = request("GET", "/api/v1/articles?$queryString", token = token)
        return ArticlePage(
            items = root.optJSONArray("items").orEmptyObjects().map(::articleSummary),
            nextCursor = root.optString("next_cursor").takeIf { root.has("next_cursor") && !root.isNull("next_cursor") && it.isNotBlank() },
            totalCount = root.optInt("total_count").takeIf { root.has("total_count") && !root.isNull("total_count") }
        )
    }

    suspend fun stories(token: String?, category: NewsCategory?,
                        scope: FeedScope = FeedScope.ALL, cursor: String? = null,
                        limit: Int = 20): StoryPage {
        if (groupedStoryRouteAvailable == false) {
            return articles(token, category, scope, cursor, limit).asSingletonStories()
        }
        return try {
            val queryString = buildList {
                category?.let { add("category=${encode(it.wire)}") }
                add("scope=${encode(scope.wire)}")
                add("limit=$limit")
                cursor?.let { add("cursor=${encode(it)}") }
            }.joinToString("&")
            val root = request("GET", "/api/v1/stories?$queryString", token = token)
            groupedStoryRouteAvailable = true
            StoryPage(
                items = root.optJSONArray("items").orEmptyObjects().map(::storySummary),
                nextCursor = root.optString("next_cursor").takeIf {
                    root.has("next_cursor") && !root.isNull("next_cursor") && it.isNotBlank()
                }
            )
        } catch (error: NewsApiException) {
            if (!storyFeedApiUnavailable(error)) throw error
            groupedStoryRouteAvailable = false
            articles(token, category, scope, cursor, limit).asSingletonStories()
        }
    }

    suspend fun publisherArticles(token: String?, publisherCode: String,
                                  cursor: String? = null, limit: Int = 20): ArticlePage {
        val queryString = buildList {
            add("publisher=${encode(publisherCode)}")
            add("scope=ALL")
            add("limit=$limit")
            cursor?.let { add("cursor=${encode(it)}") }
        }.joinToString("&")
        val root = request("GET", "/api/v1/articles?$queryString", token = token)
        return ArticlePage(
            items = root.optJSONArray("items").orEmptyObjects().map(::articleSummary),
            nextCursor = root.optString("next_cursor").takeIf {
                root.has("next_cursor") && !root.isNull("next_cursor") && it.isNotBlank()
            }
        )
    }

    suspend fun article(token: String?, articleId: String): ArticleDetail =
        request("GET", "/api/v1/articles/${encode(articleId)}", token = token).let(::articleDetail)

    suspend fun analysis(token: String?, articleId: String): ApiArticleAnalysis =
        request("GET", "/api/v1/articles/${encode(articleId)}/analysis", token = token)
            .let(::articleAnalysis)

    suspend fun savedArticles(token: String, cursor: String? = null,
                              limit: Int = 20): ArticlePage {
        val query = buildList {
            add("limit=$limit")
            cursor?.let { add("cursor=${encode(it)}") }
        }.joinToString("&")
        val root = request("GET", "/api/v1/saved-articles?$query", token = token)
        return ArticlePage(
            items = root.optJSONArray("items").orEmptyObjects().map(::articleSummary),
            nextCursor = root.optString("next_cursor").takeIf {
                root.has("next_cursor") && !root.isNull("next_cursor") && it.isNotBlank()
            }
        )
    }

    suspend fun saveArticle(token: String, articleId: String) {
        request("PUT", "/api/v1/saved-articles/${encode(articleId)}", token = token)
    }

    suspend fun removeSavedArticle(token: String, articleId: String) {
        request(
            "DELETE", "/api/v1/saved-articles/${encode(articleId)}",
            token = token, allowEmpty = true
        )
    }

    /** The server searches other outlets and runs the analysis, so the answer can take a few minutes. */
    suspend fun analyzeLink(token: String?, url: String): String = try {
        request(
            method = "POST",
            path = "/api/v1/link-analyses",
            token = token,
            body = JSONObject().put("url", url),
            readTimeoutMs = LINK_ANALYSIS_TIMEOUT_MS
        ).getString("article_id")
    } catch (error: NewsApiException) {
        throw linkAnalysisError(error)
    }

    private suspend fun request(method: String, path: String, token: String? = null,
                                body: JSONObject? = null, allowEmpty: Boolean = false,
                                readTimeoutMs: Int = 25_000, connectTimeoutMs: Int = 10_000,
                                extraHeaders: Map<String, String> = emptyMap()): JSONObject =
        withContext(Dispatchers.IO) {
            val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.setRequestProperty("Accept", "application/json")
                token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                extraHeaders.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.outputStream.use {
                        it.write(body.toString().toByteArray(Charsets.UTF_8))
                    }
                }
                val status = connection.responseCode
                if (allowEmpty && status in 200..299 && status == 204) return@withContext JSONObject()
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrElse {
                    if (status == 429) throw NewsApiException("RATE_LIMITED", "요청이 많아요. 잠시 후 다시 시도해 주세요.",
                        retryAfterSeconds = boundedRetryAfter(connection.getHeaderField("Retry-After")))
                    throw NewsApiException("INVALID_RESPONSE", "서버 응답을 읽지 못했어요. (HTTP $status)")
                }
                if (status !in 200..299) throw apiError(json, status, connection.getHeaderField("Retry-After"))
                json
            } catch (error: IOException) {
                throw NewsApiException("NETWORK_ERROR", AnalysisApi.networkErrorMessage(error))
            } finally {
                connection.disconnect()
            }
        }

    private fun apiError(root: JSONObject, status: Int, retryAfter: String?): NewsApiException {
        val error = root.optJSONObject("error")
        val fields = error?.optJSONObject("fields")?.let { objectValue ->
            objectValue.keys().asSequence().associateWith { key -> objectValue.optString(key) }
        }.orEmpty()
        return NewsApiException(
            code = if (status == 429) "RATE_LIMITED" else error?.optString("code")?.ifBlank { "HTTP_$status" } ?: "HTTP_$status",
            message = error?.optString("message")?.ifBlank { "요청을 처리하지 못했어요." }
                ?: "요청을 처리하지 못했어요.",
            fields = fields,
            retryAfterSeconds = if (status == 429) boundedRetryAfter(retryAfter) else null
        )
    }

    private fun session(root: JSONObject): AppSession = AppSession(
        user = user(root.requireObject("user")),
        token = root.requireString("token"),
        expiresAt = root.requireString("expires_at")
    )

    private fun user(root: JSONObject) = NewsUser(
        id = root.requireString("id"),
        email = root.optString("email").takeIf { root.has("email") && !root.isNull("email") && it.isNotBlank() },
        username = root.requireString("username"),
        isDeveloper = root.optBoolean("is_developer", false)
    )

    private fun publisher(root: JSONObject) = PublisherItem(
        code = root.requireString("code"),
        name = root.requireString("name"),
        logoUrl = root.optString("logo_url").takeIf { root.has("logo_url") && !root.isNull("logo_url") && it.isNotBlank() },
        isFollowed = root.optBoolean("is_followed", false),
        followOrder = (root.opt("follow_order") as? Number)?.toInt()?.takeIf { it >= 0 },
        recentArticles = root.optJSONArray("recent_articles").orEmptyObjects().map { article ->
            PublisherArticlePreview(
                id = article.requireString("id"),
                title = article.requireString("title"),
                publishedAt = article.requireString("published_at"),
                thumbnailUrl = articleImageUrlOrNull(article.opt("thumbnail_url") as? String)
            )
        }
    )

    private fun articleSummary(root: JSONObject) = ArticleSummary(
        id = root.requireString("id"),
        publisher = publisher(root.requireObject("publisher")),
        title = root.requireString("title"),
        category = NewsCategory.fromWire(root.requireString("category")),
        publishedAt = root.requireString("published_at"),
        analysisState = StoredAnalysisState.fromWire(root.requireString("analysis_state")),
        searchExcerpt = root.optString("search_excerpt").takeIf {
            root.has("search_excerpt") && !root.isNull("search_excerpt") && it.isNotBlank()
        },
        isSaved = root.optBoolean("is_saved", false),
        savedAt = root.optString("saved_at").takeIf {
            root.has("saved_at") && !root.isNull("saved_at") && it.isNotBlank()
        },
        thumbnailUrl = articleImageUrlOrNull(root.opt("thumbnail_url") as? String)
    )

    private fun storySummary(root: JSONObject) = StorySummary(
        storyKey = root.requireString("story_key"),
        representativeArticle = articleSummary(root.requireObject("representative_article")),
        publisherCount = root.requireInt("publisher_count"),
        publishers = root.optJSONArray("publishers").orEmptyObjects().map(::publisher),
        latestPublishedAt = root.requireString("latest_published_at")
    )

    private fun articleDetail(root: JSONObject) = ArticleDetail(
        id = root.requireString("id"),
        publisher = publisher(root.requireObject("publisher")),
        title = root.requireString("title"),
        body = root.requireString("body"),
        category = NewsCategory.fromWire(root.requireString("category")),
        publishedAt = root.requireString("published_at"),
        originalUrl = root.requireString("original_url"),
        analysisState = StoredAnalysisState.fromWire(root.requireString("analysis_state")),
        isSaved = root.optBoolean("is_saved", false),
        contentHash = root.requireString("content_hash"),
        images = decodeArticleImages(root.opt("images"), root.requireString("body")),
        bodyFormatting = decodeBodyFormatting(root.opt("body_formatting"), root.requireString("body"))
    )

    private fun articleAnalysis(root: JSONObject) = decodeArticleAnalysis(root)

    private fun sentence(root: JSONObject) = ApiSentence(
        start = root.requireInt("start"), end = root.requireInt("end"), text = root.requireString("text")
    )
    private fun marker(root: JSONObject) = ApiMarker(
        startInSentence = root.requireInt("start_in_sentence"),
        endInSentence = root.requireInt("end_in_sentence"),
        text = root.requireString("text")
    )

    private fun encode(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name())
}

internal fun decodeArticleAnalysis(rawJson: String): ApiArticleAnalysis =
    decodeArticleAnalysis(JSONObject(rawJson))

internal fun decodeArticleImages(value: Any?, body: String): List<ArticleImage> {
    val array = value as? JSONArray ?: return emptyList()
    val bodyLength = body.codePointCount(0, body.length)
    val images = (0 until array.length()).mapNotNull { index ->
        val image = array.optJSONObject(index) ?: return@mapNotNull null
        val width = image.opt("width")
        val height = image.opt("height")
        val offset = image.opt("body_offset")
        val caption = image.opt("caption")
        val alt = image.opt("alt_text")
        if (!image.has("body_offset") || width !is Int || height !is Int ||
            (offset != JSONObject.NULL && offset !is Int) ||
            (caption != null && caption != JSONObject.NULL && caption !is String) ||
            (alt != null && alt != JSONObject.NULL && alt !is String)) return@mapNotNull null
        articleImageOrNull(image.opt("url") as? String, width, height, offset as? Int,
            bodyLength, caption as? String, alt as? String)
    }
    val positioned = images.mapNotNull { it.bodyOffset }
    return images.takeIf { positioned == positioned.sorted() } ?: emptyList()
}

internal fun encodeArticleImages(images: List<ArticleImage>): String = JSONArray().apply {
    images.forEach { image -> put(JSONObject().apply {
        put("url", image.url); put("width", image.width); put("height", image.height)
        put("body_offset", image.bodyOffset ?: JSONObject.NULL)
        put("caption", image.caption ?: JSONObject.NULL); put("alt_text", image.altText ?: JSONObject.NULL)
    }) }
}.toString()


private fun decodeArticleAnalysis(root: JSONObject) = ApiArticleAnalysis(
    state = StoredAnalysisState.fromWire(root.requireString("state")),
    version = root.optString("version"),
    findings = root.optJSONArray("findings").orEmptyObjects().map { finding ->
        val source = finding.requireObject("source")
        ApiFinding(
            id = finding.requireString("id"),
            categories = finding.optJSONArray("categories").orEmptyStrings(),
            scope = source.requireString("scope"),
            sentence = parseSentence(source.requireObject("sentence")),
            marker = parseMarker(source.requireObject("marker")),
            explanation = finding.requireString("explanation"),
            comparisonOverview = finding.optString("comparison_overview"),
            comparisons = finding.optJSONArray("comparison_articles").orEmptyObjects().map { target ->
                ApiComparisonArticle(
                    articleId = target.requireString("article_id"),
                    publisher = parsePublisher(target.requireObject("publisher")),
                    title = target.requireString("title"),
                    publishedAt = target.requireString("published_at"),
                    originalUrl = target.requireString("original_url"),
                    body = target.requireString("body"),
                    evidence = target.optJSONArray("evidence").orEmptyObjects().map { evidence ->
                        ApiEvidence(
                            scope = evidence.requireString("scope"),
                            sentence = parseSentence(evidence.requireObject("sentence")),
                            marker = parseMarker(evidence.requireObject("marker")),
                            targetOwner = evidence.requireString("target_owner"),
                            targetSpeakerLabel = evidence.optString("target_speaker_label").takeIf {
                                evidence.has("target_speaker_label") &&
                                    !evidence.isNull("target_speaker_label") && it.isNotBlank()
                            },
                            comparisonSummary = evidence.optString("comparison_summary")
                        )
                    },
                    tone = target.optString("tone")
                )
            },
            tone = finding.optString("tone"),
            groups = finding.optJSONObject("wording_groups")?.let(::parseWordingGroups)
        )
    },
    sourceContentHash = root.requireString("source_content_hash"),
    rawJson = root.toString(),
    economic = root.optJSONObject("economic")?.let(::parseEconomic),
    viewCard = root.optJSONObject("view_card")?.let(::parseViewCard)
)

private fun parseWordingGroups(root: JSONObject): WordingGroupsUi? {
    fun ids(array: JSONArray?) = array.orEmptyStrings().filter { it.isNotBlank() }
    val groups = root.optJSONArray("groups").orEmptyObjects().mapNotNull { group ->
        val headline = group.optString("headline").trim()
        val versions = group.optJSONArray("versions")?.let { array ->
            (0 until array.length()).mapNotNull { ids(array.optJSONArray(it)).takeIf(List<String>::isNotEmpty) }
        }.orEmpty()
        if (headline.isEmpty() || versions.isEmpty()) null
        else WordingGroupUi(headline, group.optString("stance"), versions)
    }
    if (groups.isEmpty()) return null
    return WordingGroupsUi(root.optString("target"), ids(root.optJSONArray("base")), groups)
}

private fun parseViewCard(root: JSONObject): ViewCardUi? {
    val sentence = root.optString("sentence").trim()
    if (sentence.isEmpty()) return null
    val others = root.optJSONArray("others").orEmptyObjects().mapNotNull { group ->
        val label = group.optString("label").trim()
        val count = group.optInt("count")
        if (label.isEmpty() || count <= 0) null else ViewCardGroupUi(label, count)
    }
    val sides = root.optJSONArray("groups").orEmptyObjects().mapNotNull { side ->
        val title = side.optString("title").trim()
        if (title.isEmpty()) return@mapNotNull null
        val items = side.optJSONArray("items").orEmptyObjects().mapNotNull { item ->
            val label = item.optString("label").trim()
            val articles = item.optJSONArray("articles").orEmptyObjects().mapNotNull { article ->
                val id = article.optString("article_id")
                val publisher = article.optJSONObject("publisher") ?: return@mapNotNull null
                if (id.isBlank()) null else ViewCardArticleUi(id, parsePublisher(publisher))
            }
            if (label.isEmpty() || articles.isEmpty()) null else ViewCardItemUi(label, articles)
        }
        ViewCardSideUi(side.optString("side"), title, items)
    }
    return ViewCardUi(sentence, others, sides)
}

private fun parseEconomicView(view: JSONObject): ApiEconomicView {
    val sentence = view.requireObject("sentence")
    return ApiEconomicView(
        channels = view.optJSONArray("channels").orEmptyStrings(),
        stance = view.requireString("stance"),
        direction = view.optString("direction").takeIf { view.has("direction") && !view.isNull("direction") && it.isNotBlank() },
        phrase = view.requireString("phrase"),
        scope = sentence.requireString("scope"),
        sentence = parseSentence(sentence)
    )
}

private fun parseEconomicPosition(root: JSONObject): EconomicPositionUi? {
    val position = root.optJSONObject("position") ?: return null
    val stance = position.optString("stance")
    val summary = position.optString("summary").trim()
    return if (stance.isBlank() || summary.isBlank()) null else EconomicPositionUi(stance, summary)
}

private fun parseEconomic(root: JSONObject) = ApiEconomicLens(
    event = root.optString("event"),
    views = root.optJSONArray("views").orEmptyObjects().map(::parseEconomicView),
    others = root.optJSONArray("others").orEmptyObjects().map { outlet ->
        ApiEconomicOutlet(
            articleId = outlet.requireString("article_id"),
            publisher = parsePublisher(outlet.requireObject("publisher")),
            title = outlet.optString("title"),
            views = outlet.optJSONArray("views").orEmptyObjects().map(::parseEconomicView),
            position = parseEconomicPosition(outlet)
        )
    },
    position = parseEconomicPosition(root)
)

private fun parsePublisher(root: JSONObject) = PublisherItem(
    code = root.requireString("code"),
    name = root.requireString("name"),
    logoUrl = root.optString("logo_url").takeIf {
        root.has("logo_url") && !root.isNull("logo_url") && it.isNotBlank()
    },
    isFollowed = root.optBoolean("is_followed", false)
)

private fun parseSentence(root: JSONObject) = ApiSentence(
    start = root.requireInt("start"), end = root.requireInt("end"), text = root.requireString("text")
)

private fun parseMarker(root: JSONObject) = ApiMarker(
    startInSentence = root.requireInt("start_in_sentence"),
    endInSentence = root.requireInt("end_in_sentence"),
    text = root.requireString("text")
)

private fun JSONObject.requireObject(key: String): JSONObject = optJSONObject(key)
    ?: throw NewsApiException("INVALID_RESPONSE", "서버 응답에 $key 정보가 없어요.")
private fun JSONObject.requireString(key: String): String = optString(key).takeIf { it.isNotBlank() }
    ?: throw NewsApiException("INVALID_RESPONSE", "서버 응답에 $key 정보가 없어요.")
private fun JSONObject.requireInt(key: String): Int = if (has(key) && !isNull(key)) optInt(key, -1) else -1
private fun JSONArray?.orEmptyObjects(): List<JSONObject> = if (this == null) emptyList() else
    (0 until length()).mapNotNull(::optJSONObject)
private fun JSONArray?.orEmptyStrings(): List<String> = if (this == null) emptyList() else
    (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }

internal fun decodeBodyFormatting(value: Any?, body: String): List<ArticleBodyRange> {
    val array = value as? JSONArray ?: return emptyList()
    val length = body.codePointCount(0, body.length)
    var previousEnd = 0
    return (0 until array.length()).map { index ->
        val item = array.optJSONObject(index) ?: return emptyList()
        val kind = runCatching { ArticleBodyKind.valueOf(item.optString("kind")) }.getOrNull() ?: return emptyList()
        val start = item.opt("start") as? Int ?: return emptyList()
        val end = item.opt("end") as? Int ?: return emptyList()
        if (start < previousEnd || start >= end || end > length) return emptyList()
        previousEnd = end
        ArticleBodyRange(kind, start, end)
    }
}

internal fun encodeBodyFormatting(ranges: List<ArticleBodyRange>): String = JSONArray().apply {
    ranges.forEach { range -> put(JSONObject().apply {
        put("kind", range.kind.name); put("start", range.start); put("end", range.end)
    }) }
}.toString()

/** A malformed optional extension must not break an otherwise valid legacy Home response. */
internal fun decodeHomeIssuePlaylist(value: Any?, first: IssueHeadline?,
                                    story: (JSONObject) -> StorySummary): List<IssueHeadline> {
    val fallback = listOfNotNull(first)
    return runCatching {
        val array = value as? JSONArray ?: return fallback
        if (array.length() > 3) return fallback
        val issues = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val count = item.opt("reaction_user_count")
            if (count !is Number || count.toLong() < 1 || count.toDouble() != count.toLong().toDouble()) return fallback
            IssueHeadline(story(item.getJSONObject("story")), count.toLong())
        }
        if (issues.map { it.story.storyKey }.distinct().size != issues.size ||
            issues.firstOrNull() != first) fallback else issues
    }.getOrDefault(fallback)
}
