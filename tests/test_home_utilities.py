from unittest.mock import patch

import httpx
from django.test import SimpleTestCase

from server.weather import WeatherUnavailable, weather_condition, weather_snapshot
from server.markets import INSTRUMENTS, MarketsUnavailable, market_snapshot, parse_quote


def weather_data():
    return {"current": {"temperature_2m": -1.5, "weather_code": 0, "time": 1796004000},
            "daily": {"temperature_2m_min": [-3.2], "temperature_2m_max": [5.6]}}


def quote_data(instrument="KOSPI"):
    data = {"reutersCode": INSTRUMENTS[instrument][0], "closePrice": "1,234.50",
            "compareToPreviousClosePrice": "12.30", "fluctuations": "12.30",
            "fluctuationsRatio": "0.99", "compareToPreviousPrice": {"name": "RISING"},
            "fluctuationsType": {"name": "RISING"}, "marketStatus": "CLOSE",
            "localTradedAt": "2026-11-27T15:30:00+09:00"}
    return {"exchangeInfo": data} if instrument == "USD_KRW" else data


class HomeWeatherTests(SimpleTestCase):
    def test_weather_code_partitions_and_unknown_values(self):
        for code, expected in [(0, "CLEAR"), (3, "CLOUDY"), (45, "CLOUDY"),
                               (51, "RAIN"), (67, "RAIN"), (99, "RAIN"),
                               (71, "SNOW"), (77, "SNOW"), (86, "SNOW")]:
            self.assertEqual(weather_condition(code), expected)
        for code in [True, "0", -1, 100, None]:
            with self.assertRaises(WeatherUnavailable):
                weather_condition(code)

    @patch("server.weather.httpx.get")
    def test_public_weather_preserves_provider_values_and_has_shared_freshness(self, get):
        get.return_value = httpx.Response(200, json=weather_data(), request=httpx.Request("GET", "https://fixture.example"))
        response = self.client.get("/api/v1/weather", HTTP_AUTHORIZATION="Bearer invalid")
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["temperature"], -1.5)
        self.assertEqual(response.json()["condition"], "CLEAR")
        self.assertTrue(response.json()["observed_at"].endswith("+09:00"))
        self.assertIn("s-maxage=900", response["Cache-Control"])
        self.assertNotIn("Authorization", response.get("Vary", ""))
        self.assertEqual(get.call_args.args, ("https://api.open-meteo.com/v1/forecast",))
        self.assertNotIn("headers", get.call_args.kwargs)
        self.assertFalse(get.call_args.kwargs["follow_redirects"])

    @patch("server.weather.httpx.get")
    def test_weather_rejects_bad_numbers_missing_data_and_provider_failures(self, get):
        for field, value in [("temperature_2m", None), ("temperature_2m", True),
                             ("temperature_2m", float("inf")), ("weather_code", 100), ("time", "bad")]:
            data = weather_data()
            data["current"][field] = value
            get.return_value.json.return_value = data
            with self.assertRaises(WeatherUnavailable):
                weather_snapshot()
        for daily in [{}, {"temperature_2m_min": [], "temperature_2m_max": [5]},
                      {"temperature_2m_min": [6], "temperature_2m_max": [5]}]:
            data = weather_data()
            data["daily"] = daily
            get.return_value.json.return_value = data
            with self.assertRaises(WeatherUnavailable):
                weather_snapshot()
        get.side_effect = httpx.ReadTimeout("fixture")
        response = self.client.get("/api/v1/weather")
        self.assertEqual(response.status_code, 503)
        self.assertEqual(response["Cache-Control"], "no-store")
        self.assertEqual(response["Retry-After"], "60")

    @patch("server.api_v1.weather_snapshot")
    def test_weather_unknown_query_and_unsupported_method_do_not_fetch(self, fetch):
        self.assertEqual(self.client.get("/api/v1/weather?url=https://other.example").status_code, 400)
        self.assertEqual(self.client.post("/api/v1/weather").status_code, 405)
        fetch.assert_not_called()


class HomeMarketsTests(SimpleTestCase):
    def test_exact_instrument_sign_reference_fx_and_trade_time_are_preserved(self):
        for instrument in INSTRUMENTS:
            result = parse_quote(instrument, quote_data(instrument))
            self.assertEqual(result["id"], instrument)
            self.assertEqual(result["value"], 1234.5)
            self.assertEqual(result["observed_at"], "2026-11-27T15:30:00+09:00")
            self.assertTrue(result["is_closed"])
        data = quote_data()
        data["compareToPreviousPrice"]["name"] = "FALLING"
        self.assertEqual(parse_quote("KOSPI", data)["change_percent"], -0.99)
        data["compareToPreviousPrice"]["name"] = "UNCHANGED"
        self.assertEqual(parse_quote("KOSPI", data)["change_percent"], 0)

    def test_wrong_symbol_bad_price_or_undated_quote_never_becomes_zero(self):
        for field, value in [("reutersCode", ".NDX"), ("closePrice", "NaN"),
                             ("closePrice", "12,,34"), ("closePrice", True), ("closePrice", "0"),
                             ("localTradedAt", "2026-11-27T15:30:00"), ("marketStatus", "unknown")]:
            data = quote_data()
            data[field] = value
            with self.assertRaises(MarketsUnavailable):
                parse_quote("KOSPI", data)

    @patch("server.markets.httpx.Client")
    def test_fixed_bounded_requests_allow_partial_results_without_retrying(self, client):
        get = client.return_value.__enter__.return_value.get
        def response(url):
            instrument = next(key for key, (_, endpoint) in INSTRUMENTS.items() if endpoint == url)
            return httpx.Response(429 if instrument == "NASDAQ" else 200, json=quote_data(instrument),
                                  request=httpx.Request("GET", url))
        get.side_effect = response
        result = market_snapshot()
        self.assertEqual([row["id"] for row in result["items"]], ["KOSPI", "USD_KRW", "SP500"])
        self.assertEqual(get.call_count, 4)
        get.side_effect = httpx.ReadTimeout("fixture")
        with self.assertRaises(MarketsUnavailable):
            market_snapshot()

    @patch("server.api_v1.market_snapshot")
    def test_public_markets_cache_errors_and_filter_rejection(self, fetch):
        fetch.return_value = {"items": [parse_quote("KOSPI", quote_data())]}
        response = self.client.get("/api/v1/markets", HTTP_AUTHORIZATION="Bearer invalid")
        self.assertEqual(response.status_code, 200)
        self.assertIn("s-maxage=300", response["Cache-Control"])
        fetch.side_effect = MarketsUnavailable
        response = self.client.get("/api/v1/markets")
        self.assertEqual(response.status_code, 503)
        self.assertEqual(response["Cache-Control"], "no-store")
        fetch.reset_mock()
        self.assertEqual(self.client.get("/api/v1/markets?symbol=unbounded").status_code, 400)
        self.assertEqual(self.client.post("/api/v1/markets").status_code, 405)
        fetch.assert_not_called()
