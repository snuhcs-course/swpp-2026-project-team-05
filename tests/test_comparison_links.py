"""Same-fact sibling links and wording tone, with a fake model.

Specification: specs/testing/comparison-links.spec.md. No network and no model.
"""

import re

from django.test import TestCase
from django.utils import timezone

from server import comparison_links as CL
from server.analysis.staged import wording
from server.models import (AnalysisStatus, Article, ArticleVisibility, ExpressionFinding, ExpressionOwner,
                           FindingComparison, NewsCategory, Publisher, StoryCluster, TextScope)

HUB = "정부는 정책을 전격 추진한다고 밝혔다."
B = "정부는 정책을 빠르게 추진할 계획이라고 설명했다."
C = "정부가 정책을 속도전으로 밀어붙인다고 전했다."


def fake_model(step, prompt, schema, effort):
    """same_fact: «속도전으로» pairs are the same fact, the last block is skipped. tone: «전격» NEG, others FACT."""
    blocks = re.findall(r"### (\d+)\n(.*?)(?=\n### |\Z)", prompt, re.S)
    if step == "same_fact":
        return {"items": [{"n": int(n), "same": "same" if "속도전으로" in b else "other"} for n, b in blocks[:-1]]}
    return {"items": [{"n": int(n), "tone": "NEG" if "[[전격]]" in b else "FACT"} for n, b in blocks]}


class WordingTests(TestCase):
    def test_particles_follow_the_last_syllable(self):
        self.assertEqual(wording.topic("MBC"), "MBC는")
        self.assertEqual(wording.topic("연합뉴스"), "연합뉴스는")
        self.assertEqual(wording.topic("경향신문"), "경향신문은")
        self.assertEqual(wording.by_means("쾅"), "'쾅'으로")
        self.assertEqual(wording.by_means("밀어붙일"), "'밀어붙일'로")
        self.assertEqual(wording.sibling_summary({"publisher": "MBC", "phrase": "빠르게", "tone": "FACT"},
                                                 {"publisher": "경향신문", "phrase": "속도전으로", "tone": ""}),
                         "같은 사실을 MBC는 '빠르게'로(사실 전달), 경향신문은 '속도전으로'로 전합니다.")

    def test_skipped_answers_link_nothing_and_label_nothing(self):
        side = {"publisher": "MBC", "sentence": B, "phrase": "빠르게"}
        pairs = [{"id": "p1", "hub": {"publisher": "연합뉴스", "phrase": "전격"}, "a": side,
                  "b": {"publisher": "경향신문", "sentence": C, "phrase": "속도전으로"}},
                 {"id": "p2", "hub": {"publisher": "연합뉴스", "phrase": "전격"}, "a": side, "b": side},
                 {"id": "p3", "hub": {"publisher": "연합뉴스", "phrase": "전격"}, "a": side,
                  "b": {"publisher": "경향신문", "sentence": C, "phrase": "속도전으로"}}]
        self.assertEqual(wording.same_fact(pairs, fake_model), {"p1": True, "p2": False, "p3": False})
        tones = wording.label_tones([{"id": "w1", "publisher": "연합뉴스", "sentence": HUB, "phrase": "전격"},
                                     {"id": "w2", "publisher": "MBC", "sentence": B, "phrase": "빠르게"}], fake_model)
        self.assertEqual(tones, {"w1": "NEG", "w2": "FACT"})


class LinkTests(TestCase):
    def setUp(self):
        self.cluster = StoryCluster.objects.create(internal_label="정책", category=NewsCategory.POLITICS,
                                                   analysis_status=AnalysisStatus.READY, analysis_version="v")
        self.hub = self._article("yna", "연합뉴스", HUB)
        self.b = self._article("mbc", "MBC", B)
        self.c = self._article("khan", "경향신문", C)
        self.b_finding = self._finding(self.b, B, "빠르게")
        self.c_finding = self._finding(self.c, C, "속도전으로")

    def _article(self, code, name, body):
        publisher = Publisher.objects.create(code=code, name_ko=name, domain=f"{code}.example", display_order=1)
        return Article.objects.create(publisher=publisher, story_cluster=self.cluster, title=f"{name} 제목",
                                      canonical_url=f"https://{code}.example/1", body_text=body, content_hash="0" * 64,
                                      category=NewsCategory.POLITICS, published_at=timezone.now(),
                                      visibility=ArticleVisibility.VISIBLE, frame_context={"keep": 1})

    def _finding(self, article, sentence, marker):
        s = sentence.index(marker)
        return ExpressionFinding.objects.create(
            article=article, source_scope=TextScope.BODY, source_sentence_start=0, source_sentence_end=len(sentence),
            source_sentence_text=sentence, marker_start=s, marker_end=s + len(marker), marker_text=marker,
            categories=["C"], explanation="설명")

    @staticmethod
    def _side(article, sentence, marker):
        s = sentence.index(marker)
        return {"article": str(article.id), "scope": TextScope.BODY, "sentence": [0, len(sentence)],
                "sentence_text": sentence, "marker": [s, s + len(marker)], "marker_text": marker,
                "owner": ExpressionOwner.REPORTER, "speaker": None}

    def test_a_same_fact_link_adds_one_row_each_way_once_and_deletes_exactly_them(self):
        link = {"a": self._side(self.b, B, "빠르게"), "b": self._side(self.c, C, "속도전으로"), "summary": "같은 사실"}
        plan = CL.sibling_rows([link])
        self.assertEqual(len(plan["rows"]), 2)
        CL.apply_rows(plan["rows"])
        self.assertEqual(FindingComparison.objects.get(expression_finding=self.b_finding).target_article, self.c)
        self.assertEqual(FindingComparison.objects.get(expression_finding=self.c_finding).target_article, self.b)
        again = CL.sibling_rows([link])
        self.assertEqual(again["rows"], [])
        self.assertEqual(again["skipped"], {"already compared to that publisher": 2})
        self.assertEqual(CL.delete_rows([r["id"] for r in plan["rows"]]), 2)
        self.assertFalse(FindingComparison.objects.exists())

    def test_words_without_a_finding_or_moved_text_add_nothing(self):
        ExpressionFinding.objects.filter(id=self.c_finding.id).delete()
        moved = self._side(self.c, C, "속도전으로")
        moved["marker_text"] = "다른말"
        plan = CL.sibling_rows([{"a": self._side(self.b, B, "빠르게"), "b": moved, "summary": "같은 사실"}])
        self.assertEqual(plan["rows"], [])
        self.assertEqual(plan["skipped"], {"target not grounded": 1, "no finding at the source words (none)": 1})

    def test_tones_are_stored_on_each_articles_own_highlights_and_restore_exactly(self):
        previous, written = CL.apply_tones({str(self.b_finding.id): "FACT", str(self.c_finding.id): "NEG",
                                            "00000000-0000-0000-0000-000000000000": "POS"})
        self.assertEqual(written, 2)
        self.b.refresh_from_db()
        self.assertEqual(self.b.frame_context, {"keep": 1, "wording_tone": {str(self.b_finding.id): "FACT"}})
        CL.restore_tones(previous)
        self.b.refresh_from_db()
        self.assertEqual(self.b.frame_context, {"keep": 1})
