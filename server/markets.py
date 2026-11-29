"""Bounded public quote adapter. No trading, account data or database writes."""

from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from decimal import Decimal, InvalidOperation
import math
import re

import httpx


class MarketsUnavailable(Exception):
    pass


# Neither clients nor upstream JSON may choose request URLs.
INSTRUMENTS = {
    "KOSPI": ("KOSPI", "https://m.stock.naver.com/api/index/KOSPI/basic"),
    "USD_KRW": ("FX_USDKRW", "https://api.stock.naver.com/marketindex/exchange/FX_USDKRW"),
    "NASDAQ": (".IXIC", "https://api.stock.naver.com/index/.IXIC/basic"),
    "SP500": (".INX", "https://api.stock.naver.com/index/.INX/basic"),
}


def _decimal(value):
    if not isinstance(value, str) or not re.fullmatch(r"[+-]?(?:\d+|\d{1,3}(?:,\d{3})+)(?:\.\d+)?", value):
        raise MarketsUnavailable
    try:
        result = Decimal(value.replace(",", ""))
        if not result.is_finite() or not math.isfinite(float(result)):
            raise MarketsUnavailable
        return result
    except (InvalidOperation, OverflowError) as error:
        raise MarketsUnavailable from error


def parse_quote(instrument, payload):
    try:
        data = payload["exchangeInfo"] if instrument == "USD_KRW" else payload
        if data["reutersCode"] != INSTRUMENTS[instrument][0]:
            raise MarketsUnavailable
        value = _decimal(data["closePrice"])
        change = _decimal(data["fluctuations"] if instrument == "USD_KRW" else data["compareToPreviousClosePrice"])
        percent = _decimal(data["fluctuationsRatio"])
        direction = data["fluctuationsType"] if instrument == "USD_KRW" else data["compareToPreviousPrice"]
        sign = {"RISING": 1, "FALLING": -1, "UNCHANGED": 0}.get(direction["name"])
        if sign is None or value <= 0:
            raise MarketsUnavailable
        change, percent = abs(change) * sign, abs(percent) * sign
        observed = datetime.fromisoformat(data["localTradedAt"])
        if observed.utcoffset() is None or data["marketStatus"] not in {"OPEN", "CLOSE", "CLOSED"}:
            raise MarketsUnavailable
        return {"id": instrument, "value": float(value), "change": float(change),
                "change_percent": float(percent), "observed_at": observed.isoformat(),
                "is_closed": data["marketStatus"] != "OPEN"}
    except (KeyError, TypeError, ValueError, AttributeError) as error:
        raise MarketsUnavailable from error


def market_snapshot():
    def fetch(item):
        instrument, (_, url) = item
        try:
            response = client.get(url)
            response.raise_for_status()
            return parse_quote(instrument, response.json())
        except (httpx.HTTPError, MarketsUnavailable, ValueError):
            return None

    with httpx.Client(timeout=httpx.Timeout(3.0, connect=2.0), follow_redirects=False) as client:
        with ThreadPoolExecutor(max_workers=4) as pool:
            quotes = list(pool.map(fetch, INSTRUMENTS.items()))
    items = [quote for quote in quotes if quote is not None]
    if not items:
        raise MarketsUnavailable
    return {"items": items}
