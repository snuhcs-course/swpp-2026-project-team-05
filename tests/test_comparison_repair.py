from copy import deepcopy
from contextlib import redirect_stdout
import gzip
from io import StringIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from uuid import NAMESPACE_URL, uuid5

from django.test import TestCase
from django.utils import timezone

from server.comparison_repair import build_plan, verify_plan


SUMMARY = "같은 행위를 서술하면서 말의 세기가 다릅니다."
FOCUS_ONLY = "같은 내용을 전하면서 앞세우거나 뺀 부분이 다릅니다."


def uid(name):
    return str(uuid5(NAMESPACE_URL, "frameless-repair-test-" + name))


def article(data, name, *, marker="추진했다"):
    publisher_id = uid("publisher-" + name)
    data["publishers"].append({"id": publisher_id, "name_ko": name, "is_active": True})
    row = {"id": uid(name), "publisher_id": publisher_id, "story_cluster_id": uid("cluster"),
           "title": name + " 기사", "body_text": f"시청은 사업을 {marker}.", "visibility": "VISIBLE"}
    data["articles"].append(row)
    return row


def finding(data, name, a, marker, *, categories=None):
    prop_id = uid("prop-" + name)
    data["propositions"].append({"id": prop_id, "story_cluster_id": a["story_cluster_id"],
                                 "normalized_proposition": a["body_text"], "comparison_overview": "기존 개요"})
    start = a["body_text"].index(marker)
    row = {"id": uid("finding-" + name), "article_id": a["id"], "source_scope": "BODY",
           "source_sentence_start": 0, "source_sentence_end": len(a["body_text"]),
           "source_sentence_text": a["body_text"], "marker_start": start,
           "marker_end": start + len(marker), "marker_text": marker,
           "categories": categories or ["C"], "explanation": "다른 언론사까지 묶은 기존 설명",
           "shared_proposition_id": prop_id, "display_order": 0}
    data["findings"].append(row)
    return row


def comparison(data, name, f, target, marker, *, summary=SUMMARY, owner="REPORTER", speaker=None):
    start = target["body_text"].index(marker)
    row = {"id": uid("comparison-" + name), "expression_finding_id": f["id"],
           "target_article_id": target["id"], "target_scope": "BODY",
           "target_sentence_start": 0, "target_sentence_end": len(target["body_text"]),
           "target_sentence_text": target["body_text"], "target_marker_start": start,
           "target_marker_end": start + len(marker), "target_marker_text": marker,
           "target_owner": owner, "target_speaker_label": speaker,
           "comparison_summary": summary, "display_rank": 0}
    data["comparisons"].append(row)
    return row


def fixture():
    data = {key: [] for key in ("publishers", "clusters", "articles", "propositions", "findings", "comparisons")}
    data["clusters"].append({"id": uid("cluster")})
    a = article(data, "A", marker="강행했다")
    b = article(data, "B")
    c = article(data, "C", marker="발표했다")
    fa = finding(data, "A", a, "강행했다")
    fc = finding(data, "C", c, "발표했다")
    comparison(data, "AB", fa, b, "추진했다")
    # This stored, exact incoming location witnesses A's source ownership.
    comparison(data, "CA", fc, a, "강행했다")
    return data, a, b, c, fa, fc


class ComparisonRepairTests(unittest.TestCase):
    def test_prepare_is_offline_private_and_does_not_overwrite_an_existing_plan(self):
        from scripts.repair_reverse_comparisons import main
        data, *_ = fixture()
        with TemporaryDirectory() as directory:
            source = Path(directory) / "before.json.gz"
            target = Path(directory) / "proposal.json"
            with gzip.open(source, "wt") as handle:
                json.dump(data, handle)
            argv = ["repair", "--snapshot", str(source), "--plan", str(target)]
            with patch("sys.argv", argv), patch.dict("os.environ", {"DATABASE_URL": "invalid-must-not-connect"}), redirect_stdout(StringIO()):
                main()
                self.assertEqual(json.loads(target.read_text()), build_plan(data))
                self.assertEqual(target.stat().st_mode & 0o777, 0o600)
                with self.assertRaises(FileExistsError):
                    main()

    def test_pair_evidence_not_source_overview_establishes_new_finding(self):
        data, a, b, _, fa, _ = fixture()
        added = build_plan(data)["inserts"]["findings"]
        self.assertEqual(len(added), 1)
        self.assertEqual(added[0]["article_id"], b["id"])
        self.assertEqual(added[0]["categories"], ["C"])
        self.assertEqual(added[0]["explanation"], f"A «강행했다» / B «추진했다». {SUMMARY}")
        self.assertNotIn(fa["explanation"], added[0]["explanation"])
        # A third publisher's named explanation is not evidence for A/B.
        data["comparisons"][0]["comparison_summary"] = "A «강행했다» / C «발표했다». 같은 행위를 서술하면서 차이가 납니다."
        self.assertEqual(build_plan(data)["inserts"]["findings"], [])

    def test_unclassified_pair_cannot_create_analysis(self):
        data, *_ = fixture()
        for summary in (FOCUS_ONLY, "", "해당 언론사가 더 강하게 말합니다."):
            data["comparisons"][0]["comparison_summary"] = summary
            self.assertEqual(build_plan(data)["inserts"]["findings"], [])
        data["comparisons"][0]["comparison_summary"] = SUMMARY
        data["findings"][0]["categories"] = ["E"]
        self.assertEqual(build_plan(data)["inserts"]["findings"], [])

    def test_reverse_locations_and_ownership_are_grounded(self):
        data, a, b, _, fa, _ = fixture()
        data["comparisons"][1].update(target_owner="ATTRIBUTED_SOURCE", target_speaker_label="시청장")
        reverse = build_plan(data)["inserts"]["comparisons"][0]
        self.assertEqual(reverse["target_article_id"], a["id"])
        self.assertEqual(reverse["target_marker_text"], "강행했다")
        self.assertEqual(reverse["target_marker_start"], fa["marker_start"])
        self.assertEqual(reverse["target_sentence_text"], a["body_text"])
        self.assertEqual((reverse["target_owner"], reverse["target_speaker_label"]), ("ATTRIBUTED_SOURCE", "시청장"))
        self.assertEqual(reverse["comparison_summary"], SUMMARY)
        self.assertEqual(build_plan(data)["inserts"]["findings"][0]["source_sentence_text"], b["body_text"])

    def test_title_and_non_bmp_locations_keep_codepoint_offsets(self):
        data, a, b, _, fa, _ = fixture()
        a["title"] = "😀 시청, 사업 강행했다"
        fa.update(source_scope="TITLE", source_sentence_start=0,
                  source_sentence_end=len(a["title"]), source_sentence_text=a["title"],
                  marker_start=a["title"].index("강행했다"), marker_end=len(a["title"]))
        data["comparisons"][1].update(target_scope="TITLE", target_sentence_start=0,
                  target_sentence_end=len(a["title"]), target_sentence_text=a["title"],
                  target_marker_start=fa["marker_start"], target_marker_end=fa["marker_end"])
        b["body_text"] = "😀 " + b["body_text"]
        c = data["comparisons"][0]
        c.update(target_sentence_text=b["body_text"], target_sentence_end=len(b["body_text"]),
                 target_marker_start=c["target_marker_start"] + 2, target_marker_end=c["target_marker_end"] + 2)
        plan = build_plan(data)
        self.assertEqual(plan["inserts"]["findings"][0]["marker_start"], b["body_text"].index("추진했다"))
        reverse = plan["inserts"]["comparisons"][0]
        self.assertEqual(reverse["target_scope"], "TITLE")
        self.assertEqual(a["title"][reverse["target_marker_start"]:reverse["target_marker_end"]], "강행했다")

    def test_unknown_or_conflicting_ownership_is_skipped(self):
        data, a, _, _, _, fc = fixture()
        data["comparisons"].pop()
        self.assertEqual(build_plan(data)["inserts"]["findings"], [])
        comparison(data, "CA1", fc, a, "강행했다")
        comparison(data, "CA2", fc, a, "강행했다", owner="ATTRIBUTED_SOURCE", speaker="시청장")
        self.assertEqual(build_plan(data)["inserts"]["findings"], [])

    def test_existing_finding_is_reused_without_reclassification(self):
        data, _, b, _, _, _ = fixture()
        fb = finding(data, "B", b, "추진했다", categories=["A"])
        before = deepcopy(data)
        plan = build_plan(data)
        self.assertEqual(plan["inserts"]["findings"], [])
        self.assertEqual(plan["inserts"]["comparisons"][0]["expression_finding_id"], fb["id"])
        self.assertEqual(data, before)

    def test_classified_pair_enables_existing_focus_only_return_link(self):
        data, _, b, _, _, fc = fixture()
        d = article(data, "D", marker="허용했다")
        fd = finding(data, "D", d, "허용했다", categories=["B"])
        comparison(data, "DB", fd, b, "추진했다", summary=FOCUS_ONLY)
        comparison(data, "CD", fc, d, "허용했다")
        plan = build_plan(data)
        fb = next(f for f in plan["inserts"]["findings"] if f["article_id"] == b["id"])
        self.assertEqual(fb["categories"], ["C"])
        self.assertNotIn(FOCUS_ONLY, fb["explanation"])
        self.assertEqual({c["target_article_id"] for c in plan["inserts"]["comparisons"]
                          if c["expression_finding_id"] == fb["id"]}, {uid("A"), d["id"]})

    def test_conflicting_markers_and_sentence_keys_are_preserved(self):
        data, _, b, _, _, _ = fixture()
        finding(data, "B-wide", b, "사업을 추진했다")
        self.assertEqual(build_plan(data)["inserts"]["findings"], [])
        data, a, b, _, _, _ = fixture()
        fb = finding(data, "B", b, "추진했다")
        comparison(data, "BA", fb, a, "사업")
        self.assertFalse(any(c["expression_finding_id"] == fb["id"]
                             for c in build_plan(data)["inserts"]["comparisons"]))

    def test_existing_pages_are_preserved_and_every_publisher_gets_a_page(self):
        # A finding that already shows three publishers still gains the way back (the API shows every publisher).
        data, _, b, _, _, _ = fixture()
        fb = finding(data, "B", b, "추진했다")
        for name in ("D", "E", "F"):
            target = article(data, name)
            comparison(data, "B" + name, fb, target, "추진했다", summary="")
        plan = build_plan(data)
        self.assertTrue(any(c["expression_finding_id"] == fb["id"]
                            for c in plan["inserts"]["comparisons"]))
        # A new finding gets one page per publisher that compares it, beyond three: A (the fixture's A→B) and D–G.
        data, _, b, _, _, fc = fixture()
        for name in ("D", "E", "F", "G"):
            target = article(data, name, marker="허용했다")
            fd = finding(data, name, target, "허용했다")
            comparison(data, name + "B", fd, b, "추진했다")
            comparison(data, "C" + name, fc, target, "허용했다")
        plan = build_plan(data)
        fb = next(f for f in plan["inserts"]["findings"] if f["article_id"] == b["id"])
        self.assertEqual(len([c for c in plan["inserts"]["comparisons"]
                              if c["expression_finding_id"] == fb["id"]]), 5)

    def test_invalid_evidence_and_unavailable_articles_are_excluded(self):
        for mutation in ("hidden", "inactive", "unclustered", "stale_target", "stale_source", "wrong_scope", "self"):
            with self.subTest(mutation=mutation):
                data, a, b, _, fa, _ = fixture()
                if mutation == "hidden": b["visibility"] = "HIDDEN"
                if mutation == "inactive": data["publishers"][1]["is_active"] = False
                if mutation == "unclustered": b["story_cluster_id"] = None
                if mutation == "stale_target": b["body_text"] = "수정된 본문."
                if mutation == "stale_source": fa["marker_text"] = "없는 표현"
                if mutation == "wrong_scope": data["comparisons"][0]["target_scope"] = "OTHER"
                if mutation == "self": data["comparisons"][0]["target_article_id"] = a["id"]
                self.assertEqual(build_plan(data)["inserts"]["findings"], [])

    def test_cross_cluster_relation_uses_destination_cluster(self):
        data, _, b, _, _, _ = fixture()
        b["story_cluster_id"] = uid("moved-cluster")
        data["clusters"].append({"id": uid("moved-cluster")})
        self.assertEqual(build_plan(data)["inserts"]["propositions"][0]["story_cluster_id"], b["story_cluster_id"])

    def test_repeat_run_is_empty_and_existing_rows_are_unchanged(self):
        data, *_ = fixture()
        before = deepcopy(data)
        plan = build_plan(data)
        self.assertEqual(plan, build_plan(deepcopy(data)))
        self.assertEqual(data, before)
        after = {key: sorted(rows + plan["inserts"].get(key, []), key=lambda r: r["id"])
                 for key, rows in data.items()}
        self.assertFalse(any(build_plan(after)["inserts"].values()))
        for key, original in data.items():
            after_by_id = {r["id"]: r for r in after[key]}
            self.assertTrue(all(after_by_id[r["id"]] == r for r in original))

    def test_stale_snapshot_or_edited_plan_is_rejected(self):
        data, *_ = fixture()
        plan = build_plan(data)
        verify_plan(data, plan, data)
        stale = deepcopy(data)
        stale["articles"][0]["body_text"] += " 변경됨."
        with self.assertRaisesRegex(ValueError, "Database changed"):
            verify_plan(data, plan, stale)
        plan["inserts"]["findings"][0]["explanation"] = "임의 설명"
        with self.assertRaisesRegex(ValueError, "Proposal differs"):
            verify_plan(data, plan, data)


class ComparisonRepairApiTests(TestCase):
    def test_existing_reader_api_projects_repaired_bidirectional_evidence(self):
        from server.models import Article, ExpressionFinding, FindingComparison, Publisher, SharedProposition, StoryCluster
        from server.news_import import article_content_hash

        data, a, b, _, _, _ = fixture()
        for row in data["publishers"]:
            Publisher.objects.create(**row, code=row["name_ko"].lower(), domain=row["name_ko"].lower() + ".example.com")
        StoryCluster.objects.create(id=uid("cluster"), internal_label="시청 사업", category="POLITICS",
                                    analysis_status="READY", analysis_version="reviewed-test")
        for row in data["articles"]:
            Article.objects.create(**row, canonical_url=f'https://example.com/{row["id"]}',
                                   content_hash=article_content_hash(row["title"], row["body_text"]),
                                   category="POLITICS", published_at=timezone.now())
        for model, key in ((SharedProposition, "propositions"), (ExpressionFinding, "findings"),
                           (FindingComparison, "comparisons")):
            for row in data[key]:
                instance = model(**row)
                instance.full_clean()
                instance.save()
        source_url = f'/api/v1/articles/{a["id"]}/analysis'
        target_url = f'/api/v1/articles/{b["id"]}/analysis'
        before = self.client.get(source_url).json()
        self.assertEqual(self.client.get(target_url).json()["findings"], [])
        original_articles = list(Article.objects.order_by("id").values())
        plan = build_plan(data)
        for model, key in ((SharedProposition, "propositions"), (ExpressionFinding, "findings"),
                           (FindingComparison, "comparisons")):
            for row in plan["inserts"][key]:
                instance = model(**row)
                instance.full_clean()
                instance.save()
        response = self.client.get(target_url)
        self.assertEqual(response.status_code, 200)
        payload = response.json()
        self.assertEqual(payload["state"], "READY")
        self.assertEqual(len(payload["findings"]), 1)
        repaired = payload["findings"][0]
        self.assertEqual(repaired["source"]["marker"]["text"], "추진했다")
        self.assertEqual(repaired["comparison_articles"][0]["article_id"], a["id"])
        self.assertEqual(repaired["comparison_articles"][0]["evidence"][0]["marker"]["text"], "강행했다")
        self.assertEqual(self.client.get(source_url).json(), before)
        self.assertEqual(list(Article.objects.order_by("id").values()), original_articles)
