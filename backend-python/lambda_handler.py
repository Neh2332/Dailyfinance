"""Daily Finance price fetcher.

Reads symbol lists from SQS messages (or a direct invocation), pulls a month of
daily closes per symbol from Yahoo Finance with yfinance, and stores:

* the latest quote per symbol in the prices table,
* one close per symbol per day in the price history table,
* the raw batch as a JSON snapshot in S3.

A symbol that Yahoo cannot price is reported in ``failed`` and skipped. When
no symbol can be priced, or storage fails, the run raises so SQS retries the
message and, after three tries, moves it to the dead-letter queue.
"""

import functools
import json
import logging
import math
import os
import uuid
from datetime import datetime, timezone
from decimal import ROUND_HALF_EVEN, Decimal

import boto3
import yfinance as yf

log = logging.getLogger()
log.setLevel(logging.INFO)

DEFAULT_SYMBOLS = [
    {"symbol": "AAPL", "type": "STOCK"},
    {"symbol": "GOOGL", "type": "STOCK"},
    {"symbol": "MSFT", "type": "STOCK"},
    {"symbol": "NVDA", "type": "STOCK"},
    {"symbol": "BTC-USD", "type": "CRYPTO"},
    {"symbol": "ETH-USD", "type": "CRYPTO"},
]
SKIPPED_TYPES = {"CASH"}
PRICE_PLACES = Decimal("0.0001")
PERCENT_PLACES = Decimal("0.01")


def lambda_handler(event, context):
    requested = parse_symbols(event)
    quotes, failed = [], []
    for symbol, asset_type in requested.items():
        try:
            quotes.append(fetch_quote(symbol, asset_type))
        except Exception as error:
            log.warning("Could not price %s: %s", symbol, error)
            failed.append(symbol)

    if not quotes and failed:
        raise RuntimeError(f"Could not price any of {', '.join(failed)}")
    if quotes:
        run_id = getattr(context, "aws_request_id", None) or str(uuid.uuid4())
        store(quotes, datetime.now(timezone.utc), run_id)

    log.info("Updated %d symbols, %d failed", len(quotes), len(failed))
    return {"updated": [quote["symbol"] for quote in quotes], "failed": failed}


def parse_symbols(event):
    if "Records" in event:
        items = []
        for record in event["Records"]:
            items.extend(json.loads(record["body"]).get("symbols", []))
    else:
        items = event.get("symbols") or DEFAULT_SYMBOLS

    requested = {}
    for item in items:
        symbol = str(item.get("symbol", "")).strip().upper()
        asset_type = str(item.get("type", "STOCK")).strip().upper()
        if symbol and asset_type not in SKIPPED_TYPES:
            requested[symbol] = asset_type
    return requested


def to_decimal(value, places=PRICE_PLACES):
    return Decimal(str(value)).quantize(places, rounding=ROUND_HALF_EVEN)


def fetch_quote(symbol, asset_type):
    history = yf.Ticker(symbol).history(period="1mo", interval="1d", auto_adjust=False)
    if history.empty or "Close" not in history:
        raise ValueError("no price data returned")
    closes = history["Close"].dropna()
    if closes.empty:
        raise ValueError("no closing prices returned")

    price = to_decimal(closes.iloc[-1])
    previous_close = to_decimal(closes.iloc[-2]) if len(closes) > 1 else price
    change = price - previous_close
    change_percent = (
        to_decimal(change * 100 / previous_close, PERCENT_PLACES) if previous_close else None
    )
    volume = history["Volume"].iloc[-1] if "Volume" in history else 0

    return {
        "symbol": symbol,
        "type": asset_type,
        "price": price,
        "previousClose": previous_close,
        "change": change,
        "changePercent": change_percent,
        "volume": 0 if math.isnan(volume) else int(volume),
        "history": [(day.strftime("%Y-%m-%d"), to_decimal(close)) for day, close in closes.items()],
    }


@functools.cache
def dynamodb():
    return boto3.resource("dynamodb")


@functools.cache
def s3():
    return boto3.client("s3")


def store(quotes, now, run_id):
    prices = dynamodb().Table(os.environ["PRICES_TABLE"])
    history = dynamodb().Table(os.environ["HISTORY_TABLE"])
    updated_at = now.isoformat(timespec="seconds")

    with prices.batch_writer() as batch:
        for quote in quotes:
            item = {key: value for key, value in quote.items() if key != "history" and value is not None}
            batch.put_item(Item={**item, "updatedAt": updated_at})

    with history.batch_writer(overwrite_by_pkeys=["symbol", "date"]) as batch:
        for quote in quotes:
            for day, close in quote["history"]:
                batch.put_item(Item={"symbol": quote["symbol"], "date": day, "close": close})

    snapshot = {
        "fetchedAt": updated_at,
        "quotes": [{key: value for key, value in quote.items() if key != "history"} for quote in quotes],
    }
    s3().put_object(
        Bucket=os.environ["SNAPSHOT_BUCKET"],
        Key=f"quotes/date={now:%Y-%m-%d}/{now:%H%M%S}-{run_id}.json",
        Body=json.dumps(snapshot, default=str).encode("utf-8"),
        ContentType="application/json",
    )
