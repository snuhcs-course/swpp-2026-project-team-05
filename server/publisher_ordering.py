"""Stable display ordering, independent of editorial/feed display_order."""

import unicodedata


def publisher_name_key(publisher):
    name = unicodedata.normalize("NFKC", publisher.name_ko).strip().casefold()
    korean = bool(name) and ("가" <= name[0] <= "힣" or "ㄱ" <= name[0] <= "ㅣ")
    return (0 if korean else 1, name, publisher.code)
