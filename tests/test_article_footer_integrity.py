"""Offline oracles from specs/testing/article-footer-integrity.spec.md."""
from copy import deepcopy
from email.message import Message
from io import BytesIO, StringIO
import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
from textwrap import dedent
from unittest import TestCase as UnitTestCase
from unittest.mock import patch

from django.apps import apps
from django.core.management import call_command, CommandError
from django.test import TestCase

from server.article_footers import clean_article_footer
from server.article_footer_repair import apply_manifest, prepare_manifest, _structured
from server.analysis.v2.article_fetch import fetch_article
from server.models import Article, ArticleImage, SavedArticle
from server.news_import import DatasetError, article_content_hash, import_dataset
from tests import test_news_import as import_fixtures
from tests import test_news_api as fixtures


URL = "https://n.news.naver.com/mnews/article/437/123456"
# Fixed source-page fixtures, intentionally independent of the cleaner's patterns.
SECTION_NOTICE = ("기사의 섹션 정보는 해당 언론사의 분류를 따르고 있습니다. "
                  "언론사는 개별 기사를 2개 이상 섹션으로 중복 분류할 수 있습니다.")
COMMENT_NOTICE = ("댓글 정책 언론사별 선택제섹션별로 기사의 댓글 제공여부와 정렬방식을 언론사가 직접 결정합니다. "
                  "기사 섹션 정보가 정치/선거를 포함하는 경우 정치/선거섹션 정책이 적용됩니다. "
                  "언론사의 결정에 따라 동일한 섹션이라도 기사 단위로 댓글 제공여부와 정렬 방식이 달라질 수 있습니다. "
                  "단, 일부 댓글 운영 방식 및 운영규정에 따른 삭제나 이용제한 조치는 네이버가 직접 수행합니다.")
COPYRIGHT = "Copyright ⓒ JTBC. All rights reserved. 무단 전재 및 재배포 금지."
FOOTER = "\n" + COPYRIGHT + "\n" + SECTION_NOTICE + "\n닫기"


class FooterRecognitionTests(UnitTestCase):
    def test_terminal_blocks_and_idempotence(self):
        story = "😀 첫 문단.\n\n  들여쓴 본문과 사진 설명은 그대로 남습니다."
        tails = [FOOTER, "\n" + COPYRIGHT, "\n" + SECTION_NOTICE + "\n닫기",
                 "\n" + COPYRIGHT + "\n" + COMMENT_NOTICE,
                 FOOTER + "\nJTBC 주요뉴스해당 언론사에서 선정하며 언론사(아웃링크)로 이동합니다."
                 "\nJTBC 많이 본 뉴스\n따뜻한 뉴스\nAI모델을 활용해 선정한, 세상의 따뜻한 소식을 전하는 뉴스입니다."
                 "\n이슈 NOW\n언론사에서 직접 선별한 이슈입니다.\n함께 볼만한 뉴스\n"
                 "이 기사를 본 이용자들이 함께 많이 본 기사, 해당 기사와 유사한 기사, 관심 기사 등을 자동 추천합니다",
                 "\n" + COPYRIGHT + "\n이 기사는 언론사에서 정치 섹션으로 분류했습니다.\n기사 섹션 분류 안내\n"
                 + SECTION_NOTICE + "\n닫기",
                 "\n" + COPYRIGHT + "\n이 기사를 추천합니다\n기사 추천은 24시간 내 50회까지 참여할 수 있습니다.",
                 "\nCopyright ⓒ KBS. All rights reserved. 무단 전재, 재배포 및 이용(AI 학습 포함) 금지\n" + SECTION_NOTICE]
        for tail in tails:
            with self.subTest(tail=tail[:60]):
                result = clean_article_footer(story + tail, URL)
                self.assertEqual(result, story)
                self.assertEqual(clean_article_footer(result, URL), story)
                self.assertTrue((story + tail).startswith(result))
        self.assertEqual(clean_article_footer(story + FOOTER.replace("\n", "\r\n"), URL), story)
        direct_sources = [
            ("sateconomy.co.kr", "[저작권자ⓒ 토요경제. 무단전재-재배포 금지]"),
            ("idsn.co.kr", "[저작권자ⓒ 매일안전신문. 무단전재-재배포 금지]"),
            ("www.newsfc.co.kr", "저작권자 © 금융소비자뉴스 무단전재 및 재배포 금지"),
            ("news.einfomax.co.kr", "<저작권자 (c) 연합인포맥스, 무단전재 및 재배포 금지, AI 학습 및 활용 금지>"),
            ("www.ajunews.com", "©'5개국어 글로벌 경제신문' 아주경제. 무단전재·재배포 금지"),
            ("www.newstomato.com", "ⓒ 맛있는 뉴스토마토, 무단 전재 - 재배포 금지\n관련기사"),
            ("www.tjb.co.kr", "Copyright\xa0Ⓒ\xa0TJB. All rights reserved.\xa0무단 전재,\xa0재배포 및\xa0AI학습 이용 금지\n출처\xa0: TJB\xa0뉴스\n*"),
            ("www.ibabynews.com", "이 기사 어떠셨나요?\nCopyright ⓒ 베이비뉴스 · [email protected]저작권자 © 베이비뉴스 무단 전재 및 재배포 금지베이비뉴스 기사후원 ARS 1533-5155후원 안내"),
        ]
        for host, tail in direct_sources:
            with self.subTest(host=host):
                self.assertEqual(clean_article_footer(story + "\n" + tail, "https://" + host + "/article"), story)
                self.assertEqual(clean_article_footer(story + "\n" + tail + "\n후속 기사 내용", "https://" + host),
                                 story + "\n" + tail + "\n후속 기사 내용")
        credit = story + "\n기사 사진 설명./경남신문 DB/ 홍길동 기자 reporter@example.com"
        tail = (" < 경남신문의 콘텐츠는 저작권법의 보호를 받는 바, 무단전재·크롤링·복사·재배포를 금합니다. >"
                "\n- 홍길동 기자의 다른기사 검색\n- 경남신문 > 사회\n관련 기사 제목\n관련 기사 부제\n- 기사입력 : 최종수정 :")
        self.assertEqual(clean_article_footer(credit + tail, "https://www.knnews.co.kr/article"), credit)
        self.assertEqual(clean_article_footer(credit + tail + "\n후속 보도", "https://www.knnews.co.kr/article"),
                         credit + tail + "\n후속 보도")

    def test_thefact_naver_tip_requires_correct_outlet_and_terminal_block(self):
        story = "첫 문단입니다.\n\n  사진 설명은 남아야 합니다."
        tip = ("\n발로 뛰는 더팩트는 24시간 여러분의 제보를 기다립니다."
               "\n▶카카오톡: '더팩트제보' 검색"
               "\n▶이메일: jebo@tf.co.kr"
               "\n▶뉴스 홈페이지: http://talk.tf.co.kr/bbs/report/write")
        url = "https://n.news.naver.com/mnews/article/629/123456"
        self.assertEqual(clean_article_footer(story + tip, url), story)
        self.assertEqual(clean_article_footer(story + tip, url.replace("/629/", "/630/")), story + tip)
        self.assertEqual(clean_article_footer(story + tip + "\n후속 보도", url), story + tip + "\n후속 보도")
        self.assertEqual(clean_article_footer(tip, url), tip)

    def test_ambiguous_or_nonterminal_text_is_preserved(self):
        for body, url in [
            ("본문에서 Copyright 관련 논의를 다룹니다.\n닫기", URL),
            ("정상 본문\n닫기", URL),
            ("정상 본문" + FOOTER + "\n실제 후속 취재 내용입니다.", URL),
            ("그는 “" + COPYRIGHT + "”라고 말했다.", URL),
            (COPYRIGHT + "\n" + SECTION_NOTICE + "\n닫기", URL),
            ("본문" + FOOTER, URL.replace("naver.com", "naver.com.example.org")),
            ("본문" + FOOTER, "https://unrelated.example/article"),
            ("본문" + FOOTER, "https://[bad"),
            ("본문\n사진 설명 ⓒ JTBC", URL),
        ]:
            with self.subTest(body=body[:50], url=url):
                self.assertEqual(clean_article_footer(body, url), body)

    def test_both_extraction_paths_clean_before_analysis(self):
        story = "기사의 실제 내용을 설명하는 문단입니다. " * 8
        for specialized in (True, False):
            html = ('<div id="newsct_article" class="_article_body">'
                    '<article id="dic_area" class="go_trans _article_content">'
                    f"{story}<br></article></div><footer>{FOOTER}</footer>") if specialized else "<html>unknown layout</html>"
            response = BytesIO(html.encode())
            response.headers = Message()
            response.headers.add_header("Content-Type", "text/html; charset=utf-8")
            with patch("server.analysis.v2.article_fetch.build_opener") as opener, \
                    patch("trafilatura.extract", return_value=story.rstrip() + FOOTER) as fallback:
                opener.return_value.open.return_value = response
                self.assertEqual(fetch_article(URL)["body"], story.rstrip())
                self.assertEqual(fallback.call_count, 0 if specialized else 1)
        # Direct-file CLI remains usable outside the checkout, with no live page.
        program = dedent('''
            import sys, runpy, socket
            from io import BytesIO
            from email.message import Message
            from unittest.mock import patch
            response = BytesIO(b'<html><body>unknown layout</body></html>')
            response.headers = Message()
            response.headers.add_header('Content-Type', 'text/html; charset=utf-8')
            path, body = sys.argv[1:]
            sys.argv = [path, 'https://n.news.naver.com/mnews/article/437/123456']
            with patch('urllib.request.build_opener') as opener, \\
                 patch('socket.getaddrinfo', return_value=[(socket.AF_INET, socket.SOCK_STREAM, 6, '', ('93.184.216.34', 443))]), \\
                 patch('trafilatura.extract', return_value=body):
                opener.return_value.open.return_value = response
                runpy.run_path(path, run_name='__main__')
        ''')
        path = Path(__file__).resolve().parents[1] / "server/analysis/v2/article_fetch.py"
        with TemporaryDirectory() as directory:
            result = subprocess.run([sys.executable, "-c", program, str(path), story.rstrip() + FOOTER],
                cwd=directory, env={**os.environ, "PYTHONPATH": ""}, check=True,
                capture_output=True, text=True, timeout=30)
        self.assertEqual(result.stdout.strip(), story.rstrip())


class FooterImportTests(TestCase):
    def test_manual_import_rejects_new_dirty_snapshot_without_rewriting_analysis(self):
        fixture = import_fixtures.NewsDatasetImportTests()
        fixture.setUp()
        dataset = fixture.dataset
        item = dataset["clusters"][0]["articles"][0]
        item.update(canonical_url=URL, body_text="검토된 실제 기사 본문입니다." + FOOTER)
        with self.assertRaisesMessage(DatasetError, "clean the source before analysis"):
            import_dataset(dataset, dataset_hash="a" * 64)
        self.assertFalse(Article.objects.exists())
        # Seed the exact legacy snapshot as the pre-fix importer used to do.
        with patch("server.news_import.clean_article_footer", side_effect=lambda body, url: body):
            import_dataset(dataset, dataset_hash="a" * 64)
        original = Article.objects.get().body_text
        import_dataset(dataset, dataset_hash="a" * 64)
        item["body_text"] = "검토된 실제 기사 본문입니다."
        with self.assertRaisesMessage(DatasetError, "stored article title or body changed"):
            import_dataset(dataset, dataset_hash="b" * 64)
        self.assertEqual(Article.objects.get().body_text, original)


class FooterRepairTests(TestCase):
    _article = fixtures.NewsApiTests._article
    _finding = fixtures.NewsApiTests._finding
    _comparison = fixtures.NewsApiTests._comparison

    def setUp(self):
        fixtures.NewsApiTests.setUp(self)
        for index, article in enumerate((self.source, self.target)):
            article.body_text = "😀 " + article.body_text + FOOTER
            article.canonical_url = URL + str(index)
            article.content_hash = article_content_hash(article.title, article.body_text)
            article.body_formatting = {"content_hash": article.content_hash,
                                      "ranges": [{"kind": "SUMMARY", "start": 0, "end": 5}]}
            article.save()
        self.comparison = self._comparison(self._finding(), self.target,
            sentence=self.target.body_text.removesuffix(FOOTER))
        self.image = ArticleImage.objects.create(article=self.source, display_order=0,
            body_offset=2, url="https://images.example/photo.webp", width=800, height=400)

    def graph(self):
        return {model.__name__: list(model.objects.order_by("pk").values())
                for model in apps.get_app_config("server").get_models()}

    def test_prepare_apply_api_integrity_idempotence_and_restore(self):
        _structured({"code": "C", "stance": "A"}, article=self.source,
                    body=clean_article_footer(self.source.body_text, self.source.canonical_url))
        original = self.graph()
        with TemporaryDirectory() as directory:
            manifest_path, backup, repeat, restored = (Path(directory) / name for name in
                ("manifest.json", "backup.json", "repeat.json", "restore-backup.json"))
            manifest = prepare_manifest(manifest_path)
            self.assertEqual(len(manifest["entries"]), 2)
            self.assertEqual(manifest["excluded"], [])
            self.assertEqual(manifest_path.stat().st_mode & 0o777, 0o600)
            self.assertEqual(self.graph(), original)
            out = StringIO()
            call_command("repair_article_footers", manifest=manifest_path, stdout=out)
            self.assertIn("Dry run: 2", out.getvalue())
            self.assertEqual(apply_manifest(manifest), 2)
            self.assertEqual(self.graph(), original)
            call_command("repair_article_footers", manifest=manifest_path, apply=True, backup=backup, stdout=StringIO())
            self.assertEqual(backup.stat().st_mode & 0o777, 0o600)
            for article in (self.source, self.target):
                article.refresh_from_db()
                self.assertNotIn("Copyright", article.body_text)
                self.assertEqual(article.content_hash, article_content_hash(article.title, article.body_text))
                self.assertEqual(article.body_formatting["content_hash"], article.content_hash)
                detail = self.client.get(f"/api/v1/articles/{article.id}").json()
                analysis = self.client.get(f"/api/v1/articles/{article.id}/analysis").json()
                self.assertEqual(detail["content_hash"], analysis["source_content_hash"])
            changed = self.graph()
            self.assertEqual({k: v for k, v in changed.items() if k != "Article"},
                             {k: v for k, v in original.items() if k != "Article"})
            for before, after in zip(original["Article"], changed["Article"]):
                for key in set(before) - {"body_text", "content_hash", "body_formatting", "updated_at"}:
                    self.assertEqual(before[key], after[key])
            call_command("repair_article_footers", prepare=repeat, stdout=StringIO())
            self.assertEqual(json.loads(repeat.read_text())["entries"], [])
            # Independent user activity must survive rollback.
            saved = SavedArticle.objects.create(user=self.user, article=self.source)
            call_command("repair_article_footers", restore=backup, apply=True, backup=restored, stdout=StringIO())
            self.assertTrue(SavedArticle.objects.filter(pk=saved.pk).exists())
            SavedArticle.objects.filter(pk=saved.pk).delete()
            self.assertEqual(self.graph(), original)

    def test_unsafe_batch_is_atomic(self):
        with TemporaryDirectory() as directory:
            manifest = prepare_manifest(Path(directory) / "manifest.json")
            backup = Path(directory) / "backup.json"
            baseline = self.graph()
            for kind in ("stale", "cut", "duplicate", "hash", "format", "source", "incoming", "image", "frame", "economic", "issue", "unknown"):
                bad = deepcopy(manifest)
                if kind == "stale": bad["entries"][-1]["content_hash"] = "stale"
                if kind == "cut": bad["entries"][-1]["cut_at"] -= 1
                if kind == "duplicate": bad["entries"].append(bad["entries"][0])
                self.source.refresh_from_db(); self.target.refresh_from_db()
                if kind == "hash": Article.objects.filter(pk=self.source.pk).update(content_hash="bad")
                if kind == "format":
                    value = deepcopy(self.source.body_formatting)
                    value["ranges"][0]["end"] = len(self.source.body_text)
                    Article.objects.filter(pk=self.source.pk).update(body_formatting=value)
                if kind in {"frame", "economic", "unknown"}:
                    value = {"scope": "BODY", "start": len(self.source.body_text) - 2,
                             "end": len(self.source.body_text), "text": "닫기"}
                    if kind == "unknown": value = {"scope": "UNSUPPORTED", "quote": "anything"}
                    field = "economic_context" if kind == "economic" else "frame_context"
                    value = {"views": [{"sentence": value}]} if kind == "economic" else {"sentence": value}
                    Article.objects.filter(pk=self.source.pk).update(**{field: value})
                if kind == "source":
                    finding = self.source.findings.get()
                    finding.source_sentence_end = len(self.source.body_text)
                    finding.save(update_fields=["source_sentence_end"])
                if kind == "incoming":
                    self.comparison.target_sentence_end = len(self.target.body_text)
                    self.comparison.save(update_fields=["target_sentence_end"])
                if kind == "image":
                    self.image.body_offset = len(self.source.body_text)
                    self.image.save(update_fields=["body_offset"])
                if kind == "issue":
                    self.cluster.issue_table = {"facts": [{"wordings": [{"left": {
                        "article": str(self.source.id), "phrase": "닫기"}}]}]}
                    self.cluster.save(update_fields=["issue_table"])
                before = self.graph()
                with self.subTest(kind=kind), self.assertRaises((ValueError, KeyError)):
                    apply_manifest(bad, apply=True, backup=backup)
                self.assertEqual(self.graph(), before)
                self.assertFalse(backup.exists())
                if kind in {"format", "source", "incoming", "image", "frame", "economic", "issue", "unknown", "hash"}:
                    proposal = prepare_manifest(Path(directory) / f"excluded-{kind}.json")
                    self.assertTrue(proposal["excluded"])
                    self.assertEqual(self.graph(), before)
                # Restore only deliberately changed fixture columns for next partition.
                for name in ("Article", "ExpressionFinding", "FindingComparison", "ArticleImage", "StoryCluster"):
                    model = apps.get_model("server", name)
                    for row in baseline[name]:
                        model.objects.filter(pk=row["id"]).update(**{k: v for k, v in row.items() if k != "id"})
            backup.write_text("do not overwrite")
            with self.assertRaises(FileExistsError):
                apply_manifest(manifest, apply=True, backup=backup)
            self.assertEqual(self.graph(), baseline)
            with self.assertRaises(ValueError):
                apply_manifest(manifest, apply=True)
            out = StringIO()
            with self.assertRaises(CommandError):
                call_command("repair_article_footers", manifest=Path(directory) / "absent.json", stdout=out)

    def test_restore_rejects_intervening_source_change(self):
        with TemporaryDirectory() as directory:
            backup = Path(directory) / "backup.json"
            manifest = prepare_manifest(Path(directory) / "manifest.json")
            apply_manifest(manifest, apply=True, backup=backup)
            Article.objects.filter(pk=self.source.pk).update(body_text="another reviewed revision")
            before = self.graph()
            with self.assertRaisesMessage(ValueError, "changed since backup"):
                apply_manifest(json.loads(backup.read_text()), restore=True, apply=True,
                               backup=Path(directory) / "rollback.json")
            self.assertEqual(self.graph(), before)
