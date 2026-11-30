package com.swpp.team5.frameless.data

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class HomeIssuePlaylistTest {
    private fun story(id: String): StorySummary {
        val publisher = PublisherItem("yna", "연합뉴스", null)
        val article = ArticleSummary(id, publisher, id, NewsCategory.SOCIETY,
            "2026-11-30T00:00:00Z", StoredAnalysisState.READY)
        return StorySummary("story-$id", article, 1, listOf(publisher), article.publishedAt)
    }
    private val first = IssueHeadline(story("a"), 3)
    private fun decode(value: Any?, fallback: IssueHeadline? = first) =
        decodeHomeIssuePlaylist(value, fallback) { story(it.getString("id")) }

    @Test fun optionalPlaylistKeepsTheSingleIssueFallback() {
        val valid = """[{"story":{"id":"a"},"reaction_user_count":3},
            {"story":{"id":"b"},"reaction_user_count":2},
            {"story":{"id":"c"},"reaction_user_count":1}]"""
        assertEquals(listOf(first, IssueHeadline(story("b"), 2), IssueHeadline(story("c"), 1)), decode(JSONArray(valid)))
        for (value in listOf(null, "bad", JSONArray(), JSONArray(valid.replace("\"b\"", "\"a\"")),
            JSONArray(valid.replace("count\":2", "count\":0")), JSONArray(valid.replace("count\":2", "count\":1.5")),
            JSONArray(valid.replace("count\":2", "count\":true")), JSONArray(valid.replace("\"a\"", "\"z\"")),
            JSONArray(valid).put(JSONArray(valid).getJSONObject(2)), JSONArray("[$valid]"))) {
            assertEquals(listOf(first), decode(value))
        }
        assertEquals(emptyList<IssueHeadline>(), decode(JSONArray(), null))
        assertEquals(listOf(first), HomeHighlights("now", null, first).issues)
    }
}
