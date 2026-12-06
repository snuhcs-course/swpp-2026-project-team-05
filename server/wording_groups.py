"""How the outlets that word one highlighted point differ: the plainest wording (기준) and the other wordings grouped by
what they want the reader to take away.

An article may carry `frame_context["wording_groups"]`: {finding id: {"target": str, "base": [article id, ...],
"groups": [{"headline": str, "stance": "AGAINST" | "FAVOR" | "NONE", "versions": [[article id, ...], ...]}]}}.
`base` and each inner list are one version: articles that use the same wording. Article ids include the highlight's
own article.
The grouping is made offline (versions collapsed by wording, then grouped by message with a stance toward `target`,
SemEval-2016 Task 6 favor / against / none) and reviewed before it is stored.

The payload keeps only articles that are the highlight's own article or one of its comparison pages, drops versions
and groups left empty, and returns None when no group remains.
"""

from __future__ import annotations

from .models import Article

STANCES = ("AGAINST", "FAVOR", "NONE")


def _versions(raw, allowed: set[str]) -> list[list[str]]:
    if not isinstance(raw, list):
        return []
    out = []
    for version in raw:
        if isinstance(version, list):
            ids = [str(a) for a in version if str(a) in allowed]
            if ids:
                out.append(ids)
    return out


def finding_groups(article: Article, finding_id: str, page_ids: list[str]) -> dict | None:
    raw = ((article.frame_context or {}).get("wording_groups") or {})
    entry = raw.get(finding_id) if isinstance(raw, dict) else None
    if not isinstance(entry, dict):
        return None
    allowed = set(page_ids) | {str(article.id)}
    groups = []
    for group in entry.get("groups") or []:
        if not isinstance(group, dict) or group.get("stance") not in STANCES:
            continue
        versions = _versions(group.get("versions"), allowed)
        headline = str(group.get("headline") or "").strip()
        if versions and headline:
            groups.append({"headline": headline, "stance": group["stance"], "versions": versions})
    if not groups:
        return None
    base = next(iter(_versions([entry.get("base")], allowed)), [])
    return {"target": str(entry.get("target") or ""), "base": base, "groups": groups}
