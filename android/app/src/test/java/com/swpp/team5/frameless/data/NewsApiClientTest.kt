package com.swpp.team5.frameless.data

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NewsApiClientTest {
    @Test
    fun ownershipProofsUsePostBodiesAndAccountBoundBearerHeaders() = runBlocking {
        val proof = EmailProof("email-proof", "012345")
        val challenge = SocialChallenge("provider-proof", "issued-nonce", "public-client-id")
        val methods = """{"email":null,"email_verified":false,"has_password":true,"providers":["GOOGLE"]}"""
        responses += Response(200, """{"email_enabled":true,"google_client_id":"public-client-id","kakao_native_key":null}""")
        assertEquals(AuthOptions(true, "public-client-id", null), client.authOptions())
        assertEquals("GET", requests.last().method)
        assertNull(requests.last().authorization)
        for ((purpose, bearer) in listOf("SIGNUP" to null, "RESET" to null, "VERIFY" to "current-session")) {
            responses += Response(202, """{"challenge_id":"email-proof","expires_at":"2026-11-30T12:10:00Z","retry_after":60}""")
            assertEquals(EmailChallenge("email-proof", "2026-11-30T12:10:00Z", 60),
                client.startEmail("reader@example.com", purpose, bearer))
            assertEquals("/api/v1/auth/email/start", requests.last().path)
            assertEquals(bearer?.let { "Bearer $it" }, requests.last().authorization)
            assertEquals(purpose, org.json.JSONObject(requests.last().body).getString("purpose"))
        }
        responses += Response(200, methods)
        assertEquals(setOf("GOOGLE"), client.verifyEmail("current-session", proof).providers)
        assertEquals("Bearer current-session", requests.last().authorization)
        assertEquals("012345", org.json.JSONObject(requests.last().body).getString("verification_code"))
        responses += Response(200, methods)
        val available = client.authMethods("current-session")
        assertEquals(AuthMethods(null, false, true, setOf("GOOGLE")), available)
        assertEquals("/api/v1/auth/methods", requests.last().path)
        assertEquals("GET", requests.last().method)
        responses += Response(204, "")
        client.resetPassword(proof, "new-private-password", "new-private-password")
        assertNull(requests.last().authorization)
        val reset = org.json.JSONObject(requests.last().body)
        assertEquals("email-proof", reset.getString("challenge_id"))
        assertEquals("new-private-password", reset.getString("password_confirmation"))
        for (bearer in listOf(null, "current-session")) {
            responses += Response(200, """{"challenge_id":"provider-proof","nonce":"issued-nonce","client_id":"public-client-id"}""")
            assertEquals(challenge, client.socialChallenge("GOOGLE", bearer))
            val request = requests.last()
            assertEquals(bearer?.let { "Bearer $it" }, request.authorization)
            assertEquals(if (bearer == null) "LOGIN" else "LINK", org.json.JSONObject(request.body).getString("action"))
        }
        responses += Response(200, sessionJson())
        assertEquals("reader", client.socialLogin(challenge, "provider-token").username)
        assertNull(requests.last().authorization)
        responses += Response(200, methods)
        assertEquals(available, client.linkSocial("current-session", challenge, "provider-token"))
        assertEquals("Bearer current-session", requests.last().authorization)
        val body = org.json.JSONObject(requests.last().body)
        assertEquals(setOf("challenge_id", "id_token"), body.keys().asSequence().toSet())
        assertEquals("provider-token", body.getString("id_token"))
        assertTrue(requests.filter { it.method != "GET" }.all { it.method == "POST" })
        assertTrue(requests.all { !it.path.contains('?') && !it.path.contains("012345") && !it.path.contains("provider-token") })
    }

    @Test fun deletionUsesAccountBearerDedicatedChallengeAndEmptySuccess() = runBlocking {
        responses += Response(200, """{"challenge_id":"close-proof","nonce":"nonce","client_id":"client"}""")
        val challenge = client.deletionChallenge("current-session", "GOOGLE")
        assertEquals("CLOSE", org.json.JSONObject(requests.last().body).getString("action"))
        assertEquals("Bearer current-session", requests.last().authorization)
        responses += Response(204, "")
        client.deleteAccount("current-session", "current-password", null, null)
        var request = requests.last()
        assertEquals("/api/v1/auth/account/delete", request.path)
        assertEquals("POST", request.method); assertEquals("Bearer current-session", request.authorization)
        var body = org.json.JSONObject(request.body)
        assertEquals(setOf("confirm", "password"), body.keys().asSequence().toSet())
        assertTrue(body.getBoolean("confirm")); assertEquals("current-password", body.getString("password"))
        responses += Response(204, "")
        client.deleteAccount("current-session", null, challenge, "provider-proof")
        request = requests.last(); body = org.json.JSONObject(request.body)
        assertEquals(setOf("confirm", "challenge_id", "id_token"), body.keys().asSequence().toSet())
        assertEquals("close-proof", body.getString("challenge_id"))
        assertEquals("provider-proof", body.getString("id_token"))
        assertTrue(requests.all { '?' !in it.path })
    }

    @Test
    fun utilityReadsArePublicAndKeepProviderTimestampsAndNumericDirection() = runBlocking {
        responses += Response(200, """{"city":"서울","temperature":-1.5,"minimum":-3.2,"maximum":5.6,"condition":"SNOW","observed_at":"2026-11-30T00:00:00+09:00"}""")
        assertEquals("SNOW", client.weather().condition)
        val quote = """{"id":"NASDAQ","value":1234.5,"change_percent":-0.75,"observed_at":"2026-11-27T13:00:00-05:00","is_closed":true}"""
        responses += Response(200, """{"items":[$quote]}""")
        val result = client.markets().single()
        assertEquals(-0.75, result.changePercent, 0.0)
        assertEquals("2026-11-27T13:00:00-05:00", result.observedAt)
        assertTrue(result.isClosed)
        assertEquals(listOf("/api/v1/weather", "/api/v1/markets"), requests.map { it.path })
        assertTrue(requests.all { it.authorization == null })
    }

    @Test
    fun malformedUtilityValuesCannotRenderAsSuccessfulQuotes() {
        val weather = """{"city":"서울","temperature":1,"minimum":0,"maximum":2,"condition":"CLEAR","observed_at":"2026-11-30T00:00:00+09:00"}"""
        for (invalid in listOf(weather.replace("\"temperature\":1", "\"temperature\":true"),
            weather.replace("CLEAR", "unknown"), weather.replace("+09:00", ""))) {
            responses += Response(200, invalid)
            assertThrows(NewsApiException::class.java) { runBlocking { client.weather() } }
        }
        val row = """{"id":"KOSPI","value":100,"change_percent":0,"observed_at":"2026-11-30T00:00:00+09:00","is_closed":true}"""
        for (invalid in listOf("[]", "[$row,$row]", "[null]", "[${row.replace("KOSPI", "KOSPI200")}]")) {
            responses += Response(200, """{"items":$invalid}""")
            assertThrows(NewsApiException::class.java) { runBlocking { client.markets() } }
        }
    }
    @Test
    fun authenticationRateLimitsCarryBoundedRetryMetadataWithoutReplaying() = runBlocking {
        responses += Response(429, """{"error":{"code":"RATE_LIMITED","message":"limited"}}""", mapOf("Retry-After" to "12"))
        val limited = assertThrows(NewsApiException::class.java) { runBlocking { client.login("reader", "password") } }
        assertEquals("RATE_LIMITED", limited.code)
        assertEquals(12L, limited.retryAfterSeconds)
        assertEquals(1, requests.size)
        responses += Response(429, "<html>limited</html>", mapOf("Retry-After" to "99999"))
        val gateway = assertThrows(NewsApiException::class.java) { runBlocking { client.login("reader", "password") } }
        assertEquals("RATE_LIMITED", gateway.code)
        assertEquals(3600L, gateway.retryAfterSeconds)
        assertEquals(2, requests.size)
    }
    private lateinit var server: HttpServer
    private lateinit var client: NewsApiClient
    private val responses = ConcurrentLinkedQueue<Response>()
    private val requests = mutableListOf<CapturedRequest>()

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            synchronized(requests) {
                requests += CapturedRequest(
                    exchange.requestMethod,
                    exchange.requestURI.toString(),
                    exchange.requestHeaders.getFirst("Authorization"),
                    exchange.requestBody.bufferedReader().use { it.readText() },
                    exchange.requestHeaders.getFirst("X-Guest-Viewer")
                )
            }
            val response = responses.remove()
            respond(exchange, response)
        }
        server.start()
        client = NewsApiClient("http://127.0.0.1:${server.address.port}/")
    }

    @After
    fun stopServer() {
        server.stop(0)
    }

    @Test
    fun reactionsAndHighlightsUseTheirOwnResourcesAndValidateResponses() = runBlocking {
        val empty = """{"article_id":"a1","counts":{"RECOMMEND":0,"LIKE":0,"MOVED":0,"ANGRY":0,"SAD":0},"my_reaction":null}"""
        responses += Response(200, empty)
        assertNull(client.reactions(null, "a1").selected)
        responses += Response(200, empty.replace("\"LIKE\":0", "\"LIKE\":1").replace("\"my_reaction\":null", "\"my_reaction\":\"LIKE\""))
        assertEquals(ReactionKind.LIKE, client.setReaction("token", "a1", ReactionKind.LIKE).selected)
        responses += Response(200, empty)
        assertEquals(0L, client.setReaction("token", "a1", null).counts.getValue(ReactionKind.LIKE))
        assertEquals(listOf("GET", "PUT", "DELETE"), requests.map { it.method })
        assertEquals("{\"reaction\":\"LIKE\"}", requests[1].body)
        assertEquals("Bearer token", requests[1].authorization)
        assertNull(requests[0].authorization)
        responses += Response(200, """{"generated_at":"2026-11-25T00:00:00Z","breaking":{"article":${articleJson()},"expires_at":"2026-11-25T01:00:00Z"},"issue":null}""")
        val highlights = client.homeHighlights(null)
        assertEquals("a1", highlights.breaking!!.article.id)
        assertNull(highlights.issue)
        assertEquals(emptyList<IssueHeadline>(), highlights.issues)
        val story = """{"story_key":"article:a1","representative_article":${articleJson()},
          "publisher_count":1,"publishers":[{"code":"yna","name":"연합뉴스"}],
          "latest_published_at":"2026-11-25T09:00:00Z"}"""
        val first = """{"story":$story,"reaction_user_count":3}"""
        val second = first.replace("a1", "a2").replace("count\":3", "count\":2")
        responses += Response(200, """{"generated_at":"2026-11-25T00:00:00Z","breaking":null,
            "issue":$first,"issues":[$first,$second]}""")
        val playlist = client.homeHighlights(null)
        assertEquals(listOf("a1", "a2"), playlist.issues.map { it.story.representativeArticle.id })
        assertEquals(playlist.issue, playlist.issues.first())
        for (bad in listOf(empty.replace("\"LIKE\":0", "\"LIKE\":-1"), empty.replace("\"ANGRY\":0,", ""), empty.replace("\"a1\"", "\"a2\""))) {
            responses += Response(200, bad)
            assertThrows(NewsApiException::class.java) { runBlocking { client.reactions(null, "a1") } }
        }
    }

    @Test
    fun trendsDecodeNullableRanksAndViewRecordingCarriesOnlyIdentity() = runBlocking {
        val story = """{"story_key":"article:a1","representative_article":${articleJson()},
          "publisher_count":1,"publishers":[{"code":"yna","name":"연합뉴스"}],
          "latest_published_at":"2026-11-25T09:00:00Z"}"""
        responses += Response(200, """{"calculated_at":"2026-11-25T09:00:00Z","is_stale":false,
          "items":[{"kind":"LATEST","rank":null,"previous_rank":null,"movement":null,"story":$story}]}""")
        val page = client.trends(null)
        assertNull(page.items.single().rank)
        assertNull(page.items.single().movement)
        assertEquals("LATEST", page.items.single().kind)
        assertEquals("/api/v1/trends", requests.last().path)
        responses += Response(204, "")
        client.recordView(null, "guest-uuid", "a1")
        assertEquals("guest-uuid", requests.last().guestViewer)
        assertEquals("{}", requests.last().body)
        assertNull(requests.last().authorization)
        responses += Response(204, "")
        client.recordView("token", null, "a1")
        assertEquals("Bearer token", requests.last().authorization)
        assertNull(requests.last().guestViewer)
    }

    @Test
    fun authenticationRequestsParseSessionsAndUserMetadata() = runBlocking {
        responses += Response(201, sessionJson())
        val registered = client.register("reader@example.com", "reader", "password", "password", com.swpp.team5.frameless.data.EmailProof("challenge", "246801"))
        assertEquals("reader", registered.username)
        assertEquals("reader@example.com", registered.user.email)
        assertFalse(registered.user.isDeveloper)
        assertEquals("POST", requests[0].method)
        assertEquals("/api/v1/auth/register", requests[0].path)
        assertTrue(requests[0].body.contains("password_confirmation"))
        assertEquals("challenge", org.json.JSONObject(requests[0].body).getString("challenge_id"))
        assertEquals("246801", org.json.JSONObject(requests[0].body).getString("verification_code"))

        responses += Response(200, sessionJson(developer = true))
        val loggedIn = client.login("reader", "password")
        assertTrue(loggedIn.user.isDeveloper)
        assertTrue(requests[1].body.contains("identifier"))

        responses += Response(200, """{"user":${userJson(email = null)}}""")
        val user = client.me("secret-token")
        assertNull(user.email)
        assertEquals("Bearer secret-token", requests[2].authorization)

        responses += Response(204, "")
        client.logout("secret-token")
        assertEquals("POST", requests[3].method)
    }

    @Test
    fun newsEndpointsParseFeedDetailAndGroundedComparison() = runBlocking {
        responses += Response(200, """{"items":[
          {"code":"yna","name":"연합뉴스","logo_url":"https://img.example/yna.png","is_followed":true,"follow_order":3,
           "recent_articles":[{"id":"a1","title":"정책 추진","published_at":"2026-10-31T12:00:00+09:00"}]},
          {"code":"mbc","name":"MBC","logo_url":null}
        ]}""")
        val publishers = client.publishers("token")
        assertEquals(listOf("yna", "mbc"), publishers.map { it.code })
        assertTrue(publishers[0].isFollowed)
        assertEquals(3, publishers[0].followOrder)
        assertNull(publishers[1].followOrder)
        assertEquals("a1", publishers[0].recentArticles.single().id)
        assertNull(publishers[1].logoUrl)

        responses += Response(200, """{"publisher_codes":["yna","mbc"]}""")
        assertEquals(listOf("yna", "mbc"), client.replaceFollowedPublishers("token", setOf("mbc", "yna")))
        assertEquals("PUT", requests.last().method)
        assertEquals("/api/v1/me/followed-publishers", requests.last().path)
        assertTrue(requests.last().body.contains("publisher_codes"))

        responses += Response(200, """{
          "items":[{"id":"a1","publisher":{"code":"yna","name":"연합뉴스","logo_url":null},
            "title":"정책 추진","category":"POLITICS","published_at":"2026-10-31T12:00:00+09:00",
            "analysis_state":"READY","is_saved":true,
            "search_excerpt":"…정책 추진을 검토했다…"}],"next_cursor":"cursor-2","total_count":7}
        """)
        val page = client.articles(
            "token", NewsCategory.POLITICS, FeedScope.FOLLOWING, "cursor 1", 10, "정책 추진"
        )
        assertEquals("a1", page.items.single().id)
        assertEquals("…정책 추진을 검토했다…", page.items.single().searchExcerpt)
        assertTrue(page.items.single().isSaved)
        assertEquals("cursor-2", page.nextCursor)
        assertEquals(7, page.totalCount)
        assertTrue(requests.last().path.contains("scope=FOLLOWING"))
        assertTrue(requests.last().path.contains("q=%EC%A0%95%EC%B1%85+%EC%B6%94%EC%A7%84"))
        assertTrue(requests.last().path.contains("include_total=0"))
        assertTrue(requests.last().path.contains("cursor=cursor+1"))

        responses += Response(200, """{
          "items":[{"story_key":"cluster:c1","representative_article":{
            "id":"a1","publisher":{"code":"yna","name":"연합뉴스"},"title":"정책 추진",
            "category":"POLITICS","published_at":"2026-10-31T12:00:00+09:00",
            "analysis_state":"READY"},"publisher_count":2,
            "publishers":[{"code":"yna","name":"연합뉴스"},{"code":"mbc","name":"MBC"}],
            "latest_published_at":"2026-10-31T12:00:00+09:00"}],"next_cursor":"story-next"}
        """)
        val stories = client.stories("token", null, FeedScope.ALL, "story cursor", 12)
        assertEquals("cluster:c1", stories.items.single().storyKey)
        assertEquals(2, stories.items.single().publisherCount)
        assertEquals("story-next", stories.nextCursor)
        assertFalse(requests.last().path.contains("category="))
        assertTrue(requests.last().path.contains("limit=12"))
        assertTrue(requests.last().path.contains("cursor=story+cursor"))

        responses += Response(200, """{"items":[],"next_cursor":null,"total_count":0}""")
        client.articles("token", null, query = "전체 검색")
        assertFalse(requests.last().path.contains("category="))
        assertTrue(requests.last().path.contains("q=%EC%A0%84%EC%B2%B4+%EA%B2%80%EC%83%89"))

        responses += Response(200, articleJson())
        val article = client.article("token", "article/id")
        assertEquals("정책 본문", article.body)
        assertTrue(requests.last().path.contains("article%2Fid"))

        responses += Response(200, analysisJson())
        val analysis = client.analysis("token", "a1")
        val finding = analysis.findings.single()
        assertEquals(listOf("C", "D"), finding.categories)
        assertEquals("전격", finding.marker.text)
        assertEquals("빠르게", finding.comparisons.single().evidence.single().marker.text)
        assertEquals("기자", finding.comparisons.single().evidence.single().targetSpeakerLabel)
        assertEquals("", finding.comparisons.single().evidence.single().comparisonSummary)

        responses += Response(200, """{"items":[{
          "id":"a3","publisher":{"code":"yna","name":"연합뉴스"},"title":"제목",
          "category":"UNKNOWN","published_at":"2026-10-31T12:00:00+09:00",
          "analysis_state":"UNKNOWN"}],"next_cursor":null}""")
        val conservative = client.articles("token", NewsCategory.SOCIETY)
        assertNull(conservative.nextCursor)
        assertEquals(NewsCategory.POLITICS, conservative.items.single().category)
        assertEquals(StoredAnalysisState.NOT_STARTED, conservative.items.single().analysisState)

        responses += Response(200, """{
          "state":"READY","version":"v1","source_content_hash":"article-hash"
        }""")
        assertTrue(client.analysis("token", "a3").findings.isEmpty())

        responses += Response(200, """{"items":[{
          "id":"a1","publisher":{"code":"yna","name":"연합뉴스"},"title":"정책 추진",
          "category":"POLITICS","published_at":"2026-10-31T12:00:00+09:00",
          "analysis_state":"READY","is_saved":true,"saved_at":"2026-11-02T17:00:00+09:00"
        }],"next_cursor":"saved-next"}""")
        val saved = client.savedArticles("token", "saved cursor", 5)
        assertEquals("saved-next", saved.nextCursor)
        assertTrue(saved.items.single().isSaved)
        assertEquals("2026-11-02T17:00:00+09:00", saved.items.single().savedAt)
        assertTrue(requests.last().path.contains("cursor=saved+cursor"))

        responses += Response(200, """{"article_id":"a1","is_saved":true,
          "saved_at":"2026-11-02T17:00:00+09:00"}""")
        client.saveArticle("token", "a1")
        assertEquals("PUT", requests.last().method)

        responses += Response(204, "")
        client.removeSavedArticle("token", "a1")
        assertEquals("DELETE", requests.last().method)
    }

    @Test
    fun structuredErrorsInvalidResponsesAndNetworkFailuresAreSafe() {
        responses += Response(409, """{"error":{"code":"VALIDATION_ERROR",
          "message":"입력 내용을 확인해 주세요.","fields":{"email":"이미 사용 중입니다."}}}""")
        val structured = assertThrows(NewsApiException::class.java) {
            runBlocking { client.register("reader@example.com", "reader", "password", "password", com.swpp.team5.frameless.data.EmailProof("challenge", "246801")) }
        }
        assertEquals("VALIDATION_ERROR", structured.code)
        assertEquals("이미 사용 중입니다.", structured.fields["email"])

        responses += Response(502, "not-json")
        val invalid = assertThrows(NewsApiException::class.java) {
            runBlocking { client.publishers("token") }
        }
        assertEquals("INVALID_RESPONSE", invalid.code)

        server.stop(0)
        val network = assertThrows(NewsApiException::class.java) {
            runBlocking { client.publishers("token") }
        }
        assertEquals("NETWORK_ERROR", network.code)
    }

    @Test
    fun linkAnalysisPostsTheLinkAndExplainsAServerWithoutTheApi() = runBlocking {
        responses += Response(200, """{"article_id":"a1","status":"created","highlight_count":3}""")
        assertEquals("a1", client.analyzeLink("token", "https://example.com/news/1"))
        assertEquals("POST", requests[0].method)
        assertEquals("/api/v1/link-analyses", requests[0].path)
        assertEquals("Bearer token", requests[0].authorization)
        assertTrue(requests[0].body.contains("https://example.com/news/1"))

        responses += Response(404, "<html>Not Found</html>")
        val missing = assertThrows(NewsApiException::class.java) {
            runBlocking { client.analyzeLink("token", "https://example.com/news/1") }
        }
        assertEquals("LINK_ANALYSIS_NOT_DEPLOYED", missing.code)
        assertEquals(LINK_ANALYSIS_NOT_DEPLOYED_MESSAGE, missing.message)

        responses += Response(422, """{"error":{"code":"NO_SAME_EVENT","message":"같은 사건 기사가 없어요."}}""")
        val apiError = assertThrows(NewsApiException::class.java) {
            runBlocking { client.analyzeLink("token", "https://example.com/news/1") }
        }
        assertEquals("NO_SAME_EVENT", apiError.code)
        assertEquals("같은 사건 기사가 없어요.", apiError.message)
    }

    @Test
    fun storyFeedFallsBackToArticlesDuringServerRollout() = runBlocking {
        responses += Response(400, "<html>DisallowedHost</html>")
        responses += Response(200, """{"items":[{
          "id":"a1","publisher":{"code":"yna","name":"연합뉴스"},"title":"정책 추진",
          "category":"POLITICS","published_at":"2026-10-31T12:00:00+09:00",
          "analysis_state":"READY"}],"next_cursor":null}""")

        val page = client.stories("token", NewsCategory.POLITICS, FeedScope.ALL)

        assertEquals("article:a1", page.items.single().storyKey)
        assertEquals(1, page.items.single().publisherCount)
        assertTrue(requests[0].path.startsWith("/api/v1/stories?"))
        assertTrue(requests[1].path.startsWith("/api/v1/articles?"))

        responses += Response(200, """{"items":[],"next_cursor":null}""")
        client.stories("token", NewsCategory.SOCIETY, FeedScope.ALL)

        assertEquals(3, requests.size)
        assertTrue(requests[2].path.startsWith("/api/v1/articles?"))
    }

    private fun respond(exchange: HttpExchange, response: Response) {
        response.headers.forEach { (key, value) -> exchange.responseHeaders.add(key, value) }
        val bytes = response.body.toByteArray(Charsets.UTF_8)
        if (response.status == 204) {
            exchange.sendResponseHeaders(204, -1)
        } else {
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(response.status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        exchange.close()
    }

    private fun userJson(email: String? = "reader@example.com", developer: Boolean = false) =
        """{"id":"user-1","email":${email?.let { "\"$it\"" } ?: "null"},
          "username":"reader","is_developer":$developer}"""

    private fun sessionJson(developer: Boolean = false) =
        """{"user":${userJson(developer = developer)},"token":"secret-token",
          "expires_at":"2026-11-30T00:00:00+09:00"}"""

    @Test
    fun summaryThumbnailsAreOptionalAndValidated(): Unit = runBlocking {
        val url = "https://images.example/first.webp"
        for (value in listOf(null, "null", "false", "7", "\"http://images.example/a\"", "\"$url?token=secret\"", "\"$url\"")) {
            val row = articleJson().dropLast(1) + (value?.let { ",\"thumbnail_url\":$it" } ?: "") + "}"
            responses += Response(200, """{"items":[$row],"next_cursor":null}""")
            val result = client.articles(null, null, FeedScope.ALL, null, 20).items.single()
            assertEquals(if (value == "\"$url\"") url else null, result.thumbnailUrl)
            assertEquals("정책 추진", result.title)
        }
        responses += Response(200, """{"items":[{"code":"yna","name":"연합뉴스","recent_articles":[{
            "id":"a1","title":"정책 추진","published_at":"2026-10-31T12:00:00Z","thumbnail_url":"$url"}]}]}""")
        assertEquals(url, client.publishers(null).single().recentArticles.single().thumbnailUrl)
        responses += Response(200, """{"items":[${articleJson().replace("\"title\":\"정책 추진\"", "\"title\":null")}],"next_cursor":null}""")
        assertThrows(NewsApiException::class.java) { runBlocking { client.articles(null, null, FeedScope.ALL, null, 20) } }
    }

    @Test
    fun optionalImagesDecodeWithoutWeakeningRequiredArticleFields(): Unit = runBlocking {
        val valid = """{"url":"https://example.supabase.co/storage/v1/object/public/article-images/a.webp","width":1280,"height":853,"body_offset":0,"caption":"사진 제공"}"""
        val bad = listOf("null", "false", "{}", valid.replace("1280", "true"),
            valid.replace("1280", "0"), valid.replace("1280", "1.5"),
            valid.replace("853", "-1"), valid.replace("\"사진 제공\"", "7"),
            valid.replace("https://", "http://"), valid.replace("a.webp", "a.webp?token=secret"),
            valid.replace("\"body_offset\":0", "\"body_offset\":100"),
            valid.replace("\"body_offset\":0,", ""))
        for (image in bad + valid) {
            val raw = articleJson().dropLast(1) + ",\"images\":[$image]}"
            responses += Response(200, raw)
            val detail = client.article(null, "a1")
            assertEquals("정책 본문", detail.body)
            assertEquals("article-hash", detail.contentHash)
            assertEquals(if (image == valid) 1 else 0, detail.images.size)
        }
        for (payload in listOf("null", "false", "{}", "[${valid.replace("\"body_offset\":0", "\"body_offset\":2")},$valid]")) {
            responses += Response(200, articleJson().dropLast(1) + ",\"images\":$payload}")
            assertTrue(client.article(null, "a1").images.isEmpty())
        }
        responses += Response(200, articleJson().dropLast(1) + ",\"images\":[{},$valid,${valid.replace("\"body_offset\":0", "\"body_offset\":null")}]}")
        val mixed = client.article(null, "a1").images
        assertEquals(2, mixed.size)
        assertNull(mixed.last().bodyOffset)
        responses += Response(200, articleJson())
        assertTrue(client.article(null, "a1").images.isEmpty())
        responses += Response(200, articleJson().replace("\"content_hash\":\"article-hash\"", "\"content_hash\":null"))
        assertThrows(NewsApiException::class.java) { runBlocking { client.article(null, "a1") } }
    }

    private fun articleJson() = """{
      "id":"a1","publisher":{"code":"yna","name":"연합뉴스","logo_url":null},
      "title":"정책 추진","body":"정책 본문","category":"POLITICS",
      "published_at":"2026-10-31T12:00:00+09:00","original_url":"https://example.com/a1",
      "analysis_state":"READY","is_saved":true,"content_hash":"article-hash"}"""

    private fun analysisJson() = """{
      "state":"READY","version":"reviewed-v1","source_content_hash":"article-hash","findings":[{
        "id":"f1","categories":["C","D"],"explanation":"속도를 강조한다.",
        "source":{"scope":"BODY","sentence":{"start":0,"end":16,"text":"정책을 전격 추진한다고 밝혔다."},
          "marker":{"start_in_sentence":4,"end_in_sentence":6,"text":"전격"}},
        "comparison_articles":[{"article_id":"a2",
          "publisher":{"code":"mbc","name":"MBC","logo_url":null},
          "title":"정책 추진 계획","published_at":"2026-10-31T11:50:00+09:00",
          "original_url":"https://example.com/a2","body":"정책을 빠르게 추진할 계획이다.",
          "evidence":[{"scope":"BODY","sentence":{"start":0,"end":18,"text":"정책을 빠르게 추진할 계획이다."},
            "marker":{"start_in_sentence":4,"end_in_sentence":7,"text":"빠르게"},
            "target_owner":"REPORTER","target_speaker_label":"기자",
            "comparison_summary":""}]}]}]}"""

    private data class Response(val status: Int, val body: String, val headers: Map<String, String> = emptyMap())
    private data class CapturedRequest(
        val method: String, val path: String, val authorization: String?, val body: String,
        val guestViewer: String? = null
    )
}
