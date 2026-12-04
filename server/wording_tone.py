"""How each highlighted wording presents its fact: 기대·긍정 (POS), 사실 전달 (FACT) or 우려·비판 (NEG).

An article may carry `frame_context["wording_tone"]`: {finding id: "POS" | "FACT" | "NEG"}, one tone per highlighted
wording of that article. It is labelled offline (target-specific polarity of the reporter's wording toward the
reported development) and reviewed before it is stored.

Each wording's tone is stored once, on its own article. A comparison page takes the tone of the compared article's
highlight at the compared passage, read from that article, so a wording reads the same from either side of a
comparison. A wording without a stored tone gets "".
"""

from __future__ import annotations

from collections import defaultdict

from .models import Article, ExpressionFinding

TONES = ("POS", "FACT", "NEG")


def stored_tones(article: Article) -> dict[str, str]:
    """Finding id -> tone for one article; invalid entries are left out."""
    raw = (article.frame_context or {}).get("wording_tone")
    if not isinstance(raw, dict):
        return {}
    return {str(k): v for k, v in raw.items() if v in TONES}


def page_tones(pages: list[dict]) -> None:
    """Sets "tone" on every comparison page: the tone of the compared article's highlight at the page's first
    passage with words (exact span first, else the one highlight overlapping it), or ""."""
    ids = {page["article_id"] for page in pages}
    if not ids:
        return
    tones: dict[str, dict[str, str]] = {}
    spans: dict[str, list[tuple[str, int, int, str]]] = defaultdict(list)
    # One query: the compared articles' highlights with their article's stored tones.
    for f in (ExpressionFinding.objects.filter(article_id__in=ids).select_related("article")
              .only("id", "article_id", "source_scope", "marker_start", "marker_end", "article__frame_context")):
        if str(f.article_id) not in tones:
            tones[str(f.article_id)] = stored_tones(f.article)
        spans[str(f.article_id)].append((f.source_scope, f.marker_start, f.marker_end, str(f.id)))
    for page in pages:
        page["tone"] = ""
        evidence = next((e for e in page["evidence"] if e["scope"] == "BODY" and e["marker"]["text"].strip()), None) \
            or next((e for e in page["evidence"] if e["marker"]["text"].strip()), None)
        if evidence is None:
            continue
        start = evidence["sentence"]["start"] + evidence["marker"]["start_in_sentence"]
        end = evidence["sentence"]["start"] + evidence["marker"]["end_in_sentence"]
        here = [s for s in spans[page["article_id"]] if s[0] == evidence["scope"] and s[1] < end and start < s[2]]
        exact = [s for s in here if (s[1], s[2]) == (start, end)]
        match = exact[0] if exact else (here[0] if len(here) == 1 else None)
        if match is not None:
            page["tone"] = tones.get(page["article_id"], {}).get(match[3], "")
