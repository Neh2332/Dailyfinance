import json
import logging
import threading
from datetime import date
from decimal import Decimal

import pandas as pd
import pytest

import lambda_handler as lh


def frame(closes, volume=1000):
    days = pd.to_datetime([date(2026, 12, 1 + i) for i in range(len(closes))])
    return pd.DataFrame({"Close": closes, "Volume": [volume] * len(closes)}, index=days)


class FakeTicker:
    frames = {}
    requested = []

    def __init__(self, symbol):
        FakeTicker.requested.append(symbol)
        self.symbol = symbol

    def history(self, **kwargs):
        return FakeTicker.frames.get(self.symbol, pd.DataFrame())


class FakeTable:
    def __init__(self, fail=False):
        self.items = []
        self.fail = fail

    def batch_writer(self, **kwargs):
        return self

    def __enter__(self):
        return self

    def __exit__(self, *exc):
        return False

    def put_item(self, Item):
        if self.fail:
            raise RuntimeError("DynamoDB unavailable")
        self.items.append(Item)


class FakeAws:
    def __init__(self, fail=False):
        self.tables = {"prices": FakeTable(fail), "history": FakeTable(fail)}
        self.objects = []
        self.created = []

    def resource(self, name):
        self.created.append(name)
        return self

    def Table(self, name):
        return self.tables[name]

    def client(self, name):
        self.created.append(name)
        return self

    def put_object(self, **kwargs):
        self.objects.append(kwargs)


@pytest.fixture
def aws(monkeypatch):
    fake = FakeAws()
    monkeypatch.setattr(lh.boto3, "resource", fake.resource)
    monkeypatch.setattr(lh.boto3, "client", fake.client)
    monkeypatch.setenv("PRICES_TABLE", "prices")
    monkeypatch.setenv("HISTORY_TABLE", "history")
    monkeypatch.setenv("SNAPSHOT_BUCKET", "snapshots")
    return fake


@pytest.fixture(autouse=True)
def fresh_clients():
    lh.dynamodb.cache_clear()
    lh.s3.cache_clear()


@pytest.fixture(autouse=True)
def tickers(monkeypatch):
    FakeTicker.frames = {}
    FakeTicker.requested = []
    monkeypatch.setattr(lh.yf, "Ticker", FakeTicker)
    return FakeTicker


def sqs_event(*bodies):
    return {"Records": [{"body": json.dumps(body)} for body in bodies]}


def test_stores_latest_quote_history_and_snapshot(aws, tickers):
    tickers.frames = {"AAPL": frame([100.0, 110.0]), "BTC-USD": frame([50000.0, 40000.0, 45000.0])}

    result = lh.lambda_handler(sqs_event({"symbols": [
        {"symbol": "aapl", "type": "STOCK"},
        {"symbol": "btc-usd", "type": "CRYPTO"},
        {"symbol": "SAVINGS", "type": "CASH"},
    ]}), None)

    assert result == {"updated": ["AAPL", "BTC-USD"], "failed": []}
    assert sorted(tickers.requested) == ["AAPL", "BTC-USD"]

    apple, bitcoin = aws.tables["prices"].items
    assert apple["price"] == Decimal("110.0000")
    assert apple["previousClose"] == Decimal("100.0000")
    assert apple["change"] == Decimal("10.0000")
    assert apple["changePercent"] == Decimal("10.00")
    assert apple["volume"] == 1000
    assert "history" not in apple
    assert apple["updatedAt"].endswith("+00:00")
    assert bitcoin["changePercent"] == Decimal("12.50")

    history = aws.tables["history"].items
    assert len(history) == 5
    assert history[0] == {"symbol": "AAPL", "date": "2026-12-01", "close": Decimal("100.0000")}

    snapshot = aws.objects[0]
    assert snapshot["Bucket"] == "snapshots"
    assert snapshot["Key"].startswith("quotes/date=")
    assert [quote["symbol"] for quote in json.loads(snapshot["Body"])["quotes"]] == ["AAPL", "BTC-USD"]


def test_unknown_symbol_fails_alone(aws, tickers):
    tickers.frames = {"MSFT": frame([300.0, 303.0])}

    result = lh.lambda_handler({"symbols": [{"symbol": "MSFT"}, {"symbol": "NOPE"}]}, None)

    assert result == {"updated": ["MSFT"], "failed": ["NOPE"]}
    assert len(aws.tables["prices"].items) == 1


def test_single_close_has_zero_change(aws, tickers):
    tickers.frames = {"NVDA": frame([800.0])}

    lh.lambda_handler({"symbols": [{"symbol": "NVDA"}]}, None)

    quote = aws.tables["prices"].items[0]
    assert quote["previousClose"] == quote["price"]
    assert quote["changePercent"] == Decimal("0.00")


def test_zero_previous_close_has_no_percentage(aws, tickers):
    tickers.frames = {"PENNY": frame([0.0, 1.0])}

    lh.lambda_handler({"symbols": [{"symbol": "PENNY"}]}, None)

    assert "changePercent" not in aws.tables["prices"].items[0]


def test_missing_closes_are_ignored(aws, tickers):
    tickers.frames = {"ETF1": frame([10.0, float("nan"), 12.0])}

    lh.lambda_handler({"symbols": [{"symbol": "ETF1", "type": "ETF"}]}, None)

    assert aws.tables["prices"].items[0]["previousClose"] == Decimal("10.0000")
    assert len(aws.tables["history"].items) == 2


def test_duplicate_symbols_across_messages_are_fetched_once(aws, tickers):
    tickers.frames = {"AAPL": frame([1.0, 2.0])}

    lh.lambda_handler(sqs_event({"symbols": [{"symbol": "AAPL"}]}, {"symbols": [{"symbol": "aapl"}]}), None)

    assert tickers.requested == ["AAPL"]


def test_direct_invocation_without_symbols_uses_defaults(aws, tickers):
    with pytest.raises(RuntimeError):
        lh.lambda_handler({}, None)

    assert sorted(tickers.requested) == ["AAPL", "BTC-USD", "ETH-USD", "GOOGL", "MSFT", "NVDA"]


def test_run_fails_for_sqs_retry_when_every_symbol_fails(aws, tickers):
    with pytest.raises(RuntimeError, match="Could not price any of NOPE"):
        lh.lambda_handler(sqs_event({"symbols": [{"symbol": "NOPE"}]}), None)

    assert aws.objects == []


def test_storage_failure_is_raised_for_sqs_retry(monkeypatch, tickers):
    fake = FakeAws(fail=True)
    monkeypatch.setattr(lh.boto3, "resource", fake.resource)
    monkeypatch.setattr(lh.boto3, "client", fake.client)
    monkeypatch.setenv("PRICES_TABLE", "prices")
    monkeypatch.setenv("HISTORY_TABLE", "history")
    monkeypatch.setenv("SNAPSHOT_BUCKET", "snapshots")
    tickers.frames = {"AAPL": frame([1.0, 2.0])}

    with pytest.raises(RuntimeError, match="DynamoDB unavailable"):
        lh.lambda_handler(sqs_event({"symbols": [{"symbol": "AAPL"}]}), None)


class FakeContext:
    aws_request_id = "3f1c0a7e-run"


def test_clients_are_reused_and_snapshots_are_named_per_run(aws, tickers):
    tickers.frames = {"AAPL": frame([1.0, 2.0])}

    lh.lambda_handler(sqs_event({"symbols": [{"symbol": "AAPL"}]}), FakeContext())
    lh.lambda_handler(sqs_event({"symbols": [{"symbol": "AAPL"}]}), FakeContext())

    assert aws.created == ["dynamodb", "s3"]
    assert aws.objects[0]["Key"].endswith("-3f1c0a7e-run.json")


def test_symbols_are_fetched_at_the_same_time(aws, tickers, monkeypatch):
    both_started = threading.Barrier(2, timeout=5)

    class WaitingTicker(FakeTicker):
        def history(self, **kwargs):
            both_started.wait()
            return frame([1.0, 2.0])

    monkeypatch.setattr(lh.yf, "Ticker", WaitingTicker)

    result = lh.lambda_handler({"symbols": [{"symbol": "AAPL"}, {"symbol": "MSFT"}]}, None)

    assert result == {"updated": ["AAPL", "MSFT"], "failed": []}


def test_logs_carry_the_api_request_id(aws, tickers, caplog):
    tickers.frames = {"AAPL": frame([1.0, 2.0])}
    event = sqs_event({"symbols": [{"symbol": "AAPL"}, {"symbol": "NOPE"}]})
    event["Records"][0]["messageAttributes"] = {"requestId": {"stringValue": "req-42", "dataType": "String"}}

    with caplog.at_level(logging.INFO):
        lh.lambda_handler(event, None)

    assert [record.apiRequestIds for record in caplog.records] == [["req-42"], ["req-42"]]
