"""Optional, source-bound presentation ranges; never rewrites article text."""
import hashlib


def validate_body_formatting(value, *, title, body, content_hash):
    if value is None:
        return None
    if not isinstance(value, dict) or set(value) != {"content_hash", "ranges"}:
        raise ValueError("body_formatting must contain content_hash and ranges")
    actual = hashlib.sha256(f"{title}\0{body}".encode()).hexdigest()
    if value["content_hash"] != content_hash or content_hash != actual:
        raise ValueError("body_formatting content hash does not match stored text")
    if not isinstance(value["ranges"], list):
        raise ValueError("body_formatting ranges must be a list")
    ranges = []
    previous_end = 0
    for item in value["ranges"]:
        if not isinstance(item, dict) or set(item) != {"kind", "start", "end"}:
            raise ValueError("invalid body formatting range")
        start, end = item["start"], item["end"]
        if (item["kind"] not in ("SUMMARY", "CAPTION") or
                type(start) is not int or type(end) is not int or
                not previous_end <= start < end <= len(body)):
            raise ValueError("body formatting ranges must be known, ordered and non-overlapping")
        ranges.append(dict(item))
        previous_end = end
    return {"content_hash": content_hash, "ranges": ranges}


def body_formatting_payload(article):
    try:
        value = validate_body_formatting(article.body_formatting, title=article.title,
                                        body=article.body_text, content_hash=article.content_hash)
        return value["ranges"] if value else []
    except (ValueError, TypeError):
        return []
