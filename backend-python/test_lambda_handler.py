import json
from types import SimpleNamespace

import lambda_handler as lh


class FakeTickers:
    def __init__(self, infos):
        self.tickers = {sym: SimpleNamespace(info=info) for sym, info in infos.items()}


def make_tickers(monkeypatch, infos):
    monkeypatch.setattr(lh.yf, "Tickers", lambda _symbols: FakeTickers(infos))


def all_symbols(info):
    return {sym: info for sym in ["AAPL", "GOOGL", "MSFT", "AMZN", "NVDA", "BTC-USD", "ETH-USD"]}


def test_fetch_prices_computes_change(monkeypatch):
    infos = all_symbols({})
    infos["AAPL"] = {"currentPrice": 110.0, "previousClose": 100.0, "shortName": "Apple Inc.", "volume": 5}
    infos["BTC-USD"] = {"regularMarketPrice": 50.0, "previousClose": 40.0, "shortName": "Bitcoin USD"}
    make_tickers(monkeypatch, infos)

    result = lh.handle_fetch_prices({})

    assert result["status"] == "success"
    by_symbol = {p["symbol"]: p for p in result["prices"]}
    assert set(by_symbol) == {"AAPL", "BTC"}
    assert by_symbol["AAPL"] == {
        "symbol": "AAPL",
        "name": "Apple Inc.",
        "type": "STOCK",
        "price": 110.0,
        "change": 10.0,
        "changePercent": 10.0,
        "volume": 5,
    }
    assert by_symbol["BTC"]["type"] == "CRYPTO"
    assert by_symbol["BTC"]["changePercent"] == 25.0


def test_missing_previous_close_falls_back_to_current_price(monkeypatch):
    make_tickers(monkeypatch, all_symbols({"currentPrice": 20.0, "previousClose": None}))

    result = lh.handle_fetch_prices({})

    assert result["status"] == "success"
    assert len(result["prices"]) == 7
    assert all(p["change"] == 0.0 for p in result["prices"])


def test_fetch_prices_reports_error_when_yfinance_fails(monkeypatch):
    def boom(_symbols):
        raise RuntimeError("network down")

    monkeypatch.setattr(lh.yf, "Tickers", boom)

    assert lh.handle_fetch_prices({}) == {"status": "error", "message": "Failed to fetch real data"}


def test_handler_routes_news_action():
    response = lh.lambda_handler({"action": "fetch_news"}, None)

    assert response["statusCode"] == 200
    body = json.loads(response["body"])
    assert body["status"] == "success"
    assert len(body["news"]) == 5


def test_handler_defaults_to_prices(monkeypatch):
    make_tickers(monkeypatch, all_symbols({"currentPrice": 1.0, "previousClose": 1.0}))

    response = lh.lambda_handler({}, None)

    assert response["statusCode"] == 200
    assert json.loads(response["body"])["status"] == "success"
