"""S7 sibling comparisons and S8 wording tone on stored analysis, with a fake model.

Specification: specs/testing/comparison-enrichment.spec.md. No network and no model.
"""

import json
import re
import tempfile
from pathlib import Path
from unittest import mock

from django.core.management import call_command
from django.core.management.base import CommandError
from django.test import TestCase
from django.utils import timezone

from server import comparison_enrichment as E
from server.analysis.staged import enrich
from server.models import (AnalysisStatus, Article, ArticleVisibility, ExpressionFinding, ExpressionOwner,
                           FindingComparison, NewsCategory, Publisher, StoryCluster, TextScope)

HUB = "정부는 정책을 전격 추진한다고 밝혔다."
B = "정부는 정책을 빠르게 추진할 계획이라고 설명했다."
C = "정부가 정책을 속도전으로 밀어붙인다고 전했다."


def fake_model(step, prompt, schema, effort):
    """S7: show every pair as C, the side holding «속도전으로» stronger. S8: «전격» NEG, everything else FACT."""
    items = []
    for n, block in re.findall(r"### (\d+)\n(.*?)(?=\n### |\Z)", prompt, re.S):
        if step == "s7":
            side = re.search(r"기사 (\d) \([^)]*\): [^\n]*\[\[속도전으로", block).group(1)
            items.append({"n": int(n), "verdict": "show", "code": "C", "stronger": side})
        else:
            items.append({"n": int(n), "tone": "NEG" if "[[전격]]" in block else "FACT"})
    return {"items": items}


class EnrichmentTests(TestCase):
    def setUp(self):
        self.cluster = StoryCluster.objects.create(internal_label="정책", category=NewsCategory.POLITICS,
                                                   analysis_status=AnalysisStatus.READY, analysis_version="v")
        self.hub = self._article("yna", "연합뉴스", HUB)
        self.b = self._article("mbc", "MBC", B)
        self.c = self._article("khan", "경향신문", C)
        self.hub_finding = self._finding(self.hub, HUB, "전격")
        self.b_finding = self._finding(self.b, B, "빠르게")
        self.c_finding = self._finding(self.c, C, "속도전으로")
        self._compare(self.hub_finding, self.b, B, "빠르게")
        self._compare(self.hub_finding, self.c, C, "속도전으로")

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

    def _compare(self, finding, target, sentence, marker):
        s = sentence.index(marker)
        return FindingComparison.objects.create(
            expression_finding=finding, target_article=target, target_scope=TextScope.BODY, target_sentence_start=0,
            target_sentence_end=len(sentence), target_sentence_text=sentence, target_marker_start=s,
            target_marker_end=s + len(marker), target_marker_text=marker, target_owner=ExpressionOwner.REPORTER,
            comparison_summary="행위를 규정하는 표현: 비교")

    def _run(self, *args):
        with mock.patch("server.analysis.staged.llm.configured", return_value=True), \
                mock.patch("server.analysis.staged.llm.ask", side_effect=fake_model):
            call_command("enrich_comparisons", *args, stdout=mock.MagicMock())

    def test_outlets_compared_only_through_a_hub_become_one_stable_pair(self):
        pairs = E.sibling_pairs()
        self.assertEqual(1, len(pairs))
        self.assertEqual({"MBC", "경향신문"}, {pairs[0]["a"]["publisher"], pairs[0]["b"]["publisher"]})
        self.assertEqual("연합뉴스", pairs[0]["hub"]["publisher"])
        self.assertEqual(pairs[0]["id"], E.sibling_pairs()[0]["id"])
        self._compare(self.b_finding, self.c, C, "속도전으로")
        self.assertEqual(1, len(E.sibling_pairs()))  # one direction linked: still a candidate
        self._compare(self.c_finding, self.b, B, "빠르게")
        self.assertEqual([], E.sibling_pairs())

    def test_shown_pair_adds_one_row_each_way_and_rollback_removes_exactly_them(self):
        with tempfile.TemporaryDirectory() as tmp:
            plan, journal = Path(tmp) / "plan.json", Path(tmp) / "journal.json"
            self._run("siblings", str(plan))
            rows = json.loads(plan.read_text(encoding="utf-8"))["rows"]
            self.assertEqual(2, FindingComparison.objects.count())  # planning writes nothing
            self.assertEqual({str(self.b_finding.id), str(self.c_finding.id)}, {r["finding"] for r in rows})
            summary = rows[0]["comparison_summary"]
            self.assertEqual(summary, rows[1]["comparison_summary"])
            self.assertTrue(summary.startswith("행위를 규정하는 표현: "))
            self.assertIn("경향신문 쪽이 행위를 더 세게 규정해 들립니다.", summary)
            self.assertIn("'빠르게'로", summary)
            self.assertIn("'속도전으로'로", summary)

            with self.assertRaises(CommandError):
                self._run("apply-siblings", str(plan), "--journal", str(journal))
            self._run("apply-siblings", str(plan), "--journal", str(journal), "--yes")
            to_c = FindingComparison.objects.get(expression_finding=self.b_finding)
            self.assertEqual((self.c.id, "속도전으로", ExpressionOwner.REPORTER),
                             (to_c.target_article_id, to_c.target_marker_text, to_c.target_owner))
            self.assertEqual("빠르게", FindingComparison.objects.get(expression_finding=self.c_finding).target_marker_text)
            self.assertEqual([], E.sibling_pairs())

            self._run("rollback-siblings", str(journal), "--yes")
            self.assertEqual(2, FindingComparison.objects.count())
            self.assertFalse(FindingComparison.objects.filter(expression_finding=self.b_finding).exists())

    def test_withheld_skipped_or_unanchored_pairs_add_nothing(self):
        pairs = E.sibling_pairs()
        withhold = {pairs[0]["id"]: {"verdict": "withhold", "code": None, "summary": ""}}
        self.assertEqual([], E.sibling_plan(pairs, withhold)["rows"])
        skipped = enrich.judge_siblings(pairs, lambda *a: {"items": []})
        self.assertEqual("withhold", skipped[pairs[0]["id"]]["verdict"])
        loose = {pairs[0]["id"]: {"verdict": "show", "code": "C", "summary": "행위를 규정하는 표현: 다른 말"}}
        self.assertEqual([], E.sibling_plan(pairs, loose)["rows"])
        self.c_finding.delete()
        shown = enrich.judge_siblings(pairs, fake_model)
        plan = E.sibling_plan(pairs, shown)
        self.assertEqual([str(self.b_finding.id)], [r["finding"] for r in plan["rows"]])
        self.assertEqual(1, sum(plan["skipped"].values()))

    def test_particles_follow_the_last_syllable(self):
        self.assertEqual(["경향신문은", "서울경제는", "MBC는"], [enrich.topic(n) for n in ("경향신문", "서울경제", "MBC")])
        self.assertEqual(["'잠식'으로", "'늘었다'로", "'몰'로", "'쾅''으로"],
                         [enrich.by_means(p) for p in ("잠식", "늘었다", "몰", "쾅'")])

    def test_tones_are_stored_on_each_articles_own_highlights_and_restore_exactly(self):
        self.hub.frame_context = {"keep": 1, "wording_tone": {"gone": "POS"}}
        self.hub.save(update_fields=["frame_context"])
        with tempfile.TemporaryDirectory() as tmp:
            labels, backup = Path(tmp) / "labels.json", Path(tmp) / "backup.json"
            self._run("tone", str(labels))
            self.assertEqual({str(self.hub_finding.id): "NEG"}, json.loads(labels.read_text(encoding="utf-8"))["labels"])
            self._run("apply-tone", str(labels), "--backup", str(backup), "--yes")
            self.hub.refresh_from_db()
            self.assertEqual({"keep": 1, "wording_tone": {str(self.hub_finding.id): "NEG"}}, self.hub.frame_context)
            self.assertEqual([], E.tone_items())  # labelled highlights are not asked again
            self.assertEqual(1, len(E.tone_items(only_missing=False)))
            with self.assertRaises(CommandError):  # the backup is never overwritten
                self._run("apply-tone", str(labels), "--backup", str(backup), "--yes")

            self._run("restore-tone", str(backup), "--yes")
            self.hub.refresh_from_db()
            self.assertEqual({"keep": 1, "wording_tone": {"gone": "POS"}}, self.hub.frame_context)

    def test_reviewed_labels_replace_the_model(self):
        with tempfile.TemporaryDirectory() as tmp:
            reviewed, out = Path(tmp) / "reviewed.jsonl", Path(tmp) / "labels.json"
            reviewed.write_text(json.dumps({"id": str(self.hub_finding.id), "tone": "POS"}) + "\n"
                                + json.dumps({"id": "other", "tone": "NEG"}) + "\n", encoding="utf-8")
            with mock.patch("server.analysis.staged.llm.configured", return_value=False):
                call_command("enrich_comparisons", "tone", str(out), "--labels", str(reviewed), stdout=mock.MagicMock())
                with self.assertRaises(CommandError):
                    call_command("enrich_comparisons", "tone", str(Path(tmp) / "x.json"), stdout=mock.MagicMock())
            self.assertEqual({str(self.hub_finding.id): "POS"}, json.loads(out.read_text(encoding="utf-8"))["labels"])
