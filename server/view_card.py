"""View card for politics and society articles: what this article focuses on about its event, and how the other
outlets on the same event lean.

An article may carry `frame_context["view_card"]`: one sentence ('추경호 1심 무죄 판결에 대해 여야 반응 극명한 대립에
초점을 뒀어요.') and the other outlets grouped by what they put in front ('비판을 앞세움' 2, '사실 전달' 3, ...). It is
produced offline and reviewed before it is stored; the API only passes it on, leaving out a malformed card.
"""

from __future__ import annotations

from .models import Article

MAX_SENTENCE = 200
MAX_LABEL = 60
MAX_GROUPS = 6


def view_card_payload(article: Article) -> dict | None:
    """The reader's view card for one article, or None when the article has none or it is malformed."""
    card = (article.frame_context or {}).get("view_card")
    if not isinstance(card, dict):
        return None
    sentence = card.get("sentence")
    if not isinstance(sentence, str) or not 0 < len(sentence.strip()) <= MAX_SENTENCE:
        return None
    others = []
    for group in card.get("others") or []:
        if not isinstance(group, dict):
            return None
        label, count = group.get("label"), group.get("count")
        if not (isinstance(label, str) and 0 < len(label.strip()) <= MAX_LABEL
                and isinstance(count, int) and not isinstance(count, bool) and count > 0):
            return None
        others.append({"label": label.strip(), "count": count})
    return {"sentence": sentence.strip(), "others": others[:MAX_GROUPS]}
