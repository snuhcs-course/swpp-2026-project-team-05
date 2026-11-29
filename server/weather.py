"""One public, credential-free Seoul weather snapshot; no database access."""

import math
from datetime import datetime
from zoneinfo import ZoneInfo

import httpx


class WeatherUnavailable(Exception):
    pass


def weather_condition(code):
    if type(code) is not int:
        raise WeatherUnavailable
    if code == 0:
        return "CLEAR"
    if code in {1, 2, 3, 45, 48}:
        return "CLOUDY"
    if code in {51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99}:
        return "RAIN"
    if code in {71, 73, 75, 77, 85, 86}:
        return "SNOW"
    raise WeatherUnavailable


def _number(value):
    if isinstance(value, bool) or not isinstance(value, (int, float)) or not math.isfinite(value):
        raise WeatherUnavailable
    return value


def weather_snapshot():
    try:
        response = httpx.get("https://api.open-meteo.com/v1/forecast", params={
            "latitude": "37.5665", "longitude": "126.9780",
            "current": "temperature_2m,weather_code",
            "daily": "temperature_2m_max,temperature_2m_min",
            "timezone": "Asia/Seoul", "forecast_days": 1, "timeformat": "unixtime",
        }, timeout=httpx.Timeout(3.0, connect=2.0), follow_redirects=False)
        response.raise_for_status()
        data = response.json()
        current, daily = data["current"], data["daily"]
        temperature = _number(current["temperature_2m"])
        minimum = _number(daily["temperature_2m_min"][0])
        maximum = _number(daily["temperature_2m_max"][0])
        if minimum > maximum:
            raise WeatherUnavailable
        observed_at = datetime.fromtimestamp(_number(current["time"]), ZoneInfo("Asia/Seoul"))
        return {"city": "서울", "temperature": temperature, "minimum": minimum,
                "maximum": maximum, "condition": weather_condition(current["weather_code"]),
                "observed_at": observed_at.isoformat()}
    except (httpx.HTTPError, ValueError, TypeError, KeyError, IndexError, OverflowError, OSError) as error:
        raise WeatherUnavailable from error
