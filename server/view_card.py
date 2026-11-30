"""View card for politics and society articles: what this article focuses on about its event, and the other outlets
on the same event grouped by side.

An article may carry `frame_context["view_card"]`: one sentence ('추경호 1심 무죄 판결에 대해 여야 반응 극명한 대립에
초점을 뒀어요.'), the other outlets counted by what they put in front (`others`: '비판을 앞세움' 2, '사실 전달' 3, ...),
and the same outlets in three groups (`groups`): this article's side / neutral or fact / the other side when the
article itself favors or blames, else favor / neutral or fact / blame. Each group holds labels, each label the ids of
the articles carrying it. It is produced offline and reviewed before it is stored; the API passes it on, naming each
article by its publisher and leaving out articles that are not visible.
"""

from __future__ import annotations

from .models import Article, ArticleVisibility

MAX_SENTENCE = 200
MAX_LABEL = 60
MAX_GROUPS = 6
SIDES = ("same", "neutral", "opposite", "favor", "against")


def _text(value, limit: int) -> str | None:
    return value.strip() if isinstance(value, str) and 0 < len(value.strip()) <= limit else None


def _groups(card: dict, article: Article, publisher_payload) -> list[dict]:
    raw = card.get("groups")
    if not isinstance(raw, list):
        return []
    ids = {aid for g in raw if isinstance(g, dict) for item in g.get("items") or [] if isinstance(item, dict)
           for aid in item.get("articles") or [] if isinstance(aid, str)}
    found = {str(a.id): a for a in Article.objects
             .filter(id__in=ids, visibility=ArticleVisibility.VISIBLE, publisher__is_active=True)
             .exclude(id=article.id).select_related("publisher")} if ids else {}
    out = []
    for g in raw:
        if not isinstance(g, dict) or g.get("side") not in SIDES or not _text(g.get("title"), MAX_LABEL):
            return []
        items = []
        for item in g.get("items") or []:
            label = _text(item.get("label"), MAX_LABEL) if isinstance(item, dict) else None
            if not label:
                return []
            articles = [{"article_id": aid, "publisher": publisher_payload(found[aid].publisher)}
                        for aid in item.get("articles") or [] if aid in found]
            if articles:
                items.append({"label": label, "articles": articles})
        out.append({"side": g["side"], "title": g["title"].strip(), "items": items})
    return out


def view_card_payload(article: Article, publisher_payload=None) -> dict | None:
    """The reader's view card for one article, or None when the article has none or it is malformed."""
    card = (article.frame_context or {}).get("view_card")
    if not isinstance(card, dict):
        return None
    sentence = _text(card.get("sentence"), MAX_SENTENCE)
    if not sentence:
        return None
    others = []
    for group in card.get("others") or []:
        if not isinstance(group, dict):
            return None
        label, count = _text(group.get("label"), MAX_LABEL), group.get("count")
        if not (label and isinstance(count, int) and not isinstance(count, bool) and count > 0):
            return None
        others.append({"label": label, "count": count})
    groups = _groups(card, article, publisher_payload) if publisher_payload else []
    return {"sentence": sentence, "others": others[:MAX_GROUPS], "groups": groups}
