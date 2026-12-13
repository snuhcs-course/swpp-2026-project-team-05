import unicodedata

from django.test import SimpleTestCase

from server.article_search import MAX_EXCERPT_LENGTH, normalize_search_query, search_excerpt


class ArticleSearchTextTests(SimpleTestCase):
    def test_query_is_trimmed_whitespace_collapsed_and_unicode_normalized(self):
        decomposed = unicodedata.normalize("NFD", "메타")
        self.assertEqual(normalize_search_query(f"  {decomposed}   신용등급  "), "메타 신용등급")

    def test_excerpt_is_bounded_and_contains_the_grounded_match(self):
        body = "앞 문맥 " * 80 + "글로벌 신용평가사" + " 뒤 문맥" * 80
        excerpt = search_excerpt(body, "글로벌 신용평가사")

        self.assertIsNotNone(excerpt)
        self.assertLessEqual(len(excerpt), MAX_EXCERPT_LENGTH)
        self.assertIn("글로벌 신용평가사", excerpt)
        self.assertTrue(excerpt.startswith("…"))
        self.assertTrue(excerpt.endswith("…"))

    def test_excerpt_is_none_without_a_body_match(self):
        self.assertIsNone(search_excerpt("기사 본문", "없는 검색어"))

    def test_excerpt_omits_only_legacy_caption_wrappers(self):
        body = "본문 | 앞뒤 비교\r\n| ▲ 12일 현장을 방문했다. |\r\n| ⓒ 사진기자 |"
        self.assertEqual(search_excerpt(body, "현장"),
                         "본문 | 앞뒤 비교\r\n▲ 12일 현장을 방문했다.\r\nⓒ 사진기자")
        long_body = "기사 앞 문맥 " * 30 + "\n| ▲ 현장 사진 |\n" + "기사 뒤 문맥 " * 30
        excerpt = search_excerpt(long_body, "현장")
        self.assertIn("▲ 현장 사진", excerpt)
        self.assertNotIn("|", excerpt)
        self.assertLessEqual(len(excerpt), MAX_EXCERPT_LENGTH)
