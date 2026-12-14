# 1. Fetch market prices in a Python Lambda and store them in DynamoDB

Date: 2026-12-14

Status: accepted

## Context

Holdings belong to users, change through the API, and need transactions, foreign keys and exact decimal math. Market prices are different. They are public, shared by every user, written in bulk by one job, and read by symbol or by symbol and date.

The price source is Yahoo Finance through yfinance. yfinance is a Python library, and there is no maintained Java client with the same coverage of stocks, ETFs and crypto. Yahoo is also slow at times and rate limits, so a request to the API should never wait on it.

## Decision

- The Spring Boot API owns users and holdings, stored in Postgres with Flyway migrations.
- A Python Lambda owns market data. It fetches quotes and 30 days of daily closes with yfinance and writes them to two DynamoDB tables: latest quote by symbol, and close by symbol and date. It also writes a JSON snapshot of each run to S3.
- The API never calls Yahoo. It reads prices from DynamoDB and asks for new ones by sending the symbols it needs to an SQS queue. The queue triggers the Lambda.
- A failed run raises, so SQS retries the message up to three times and then moves it to a dead-letter queue.
- If DynamoDB is unreachable, the API still answers. Holdings fall back to their manual price or their cost, and the summary reports `marketDataAvailable: false`.

## Alternatives considered

- Fetch prices from the API directly. This removes the Lambda and the queue, but puts Yahoo's latency and rate limits inside user requests and needs a Python sidecar or an unofficial Java scraper.
- Store prices in Postgres. One database is simpler to run. On AWS, though, the Lambda would need database credentials and network access to the database (a VPC and, for Yahoo, a NAT gateway), which adds cost and setup that DynamoDB does not need.
- Poll on a schedule only. A schedule is still there (every 15 minutes), but the queue lets the UI ask for a refresh after a user adds a new symbol.

## Consequences

- The project uses two languages and two datastores. The boundary between them is small: one SQS message shape and two table layouts.
- Prices are eventually consistent. A new holding shows its cost until the Lambda has run, and the UI says where each price came from.
- Local development needs LocalStack. `docker compose up` deploys the CloudFormation stack into it with the same template used for AWS.
- The history chart is the value of today's holdings at each day's close. It does not replay past buys and sells, because the app stores holdings, not transactions.
