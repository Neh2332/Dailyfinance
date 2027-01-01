# Daily Finance

[![CI](https://github.com/Neh2332/Dailyfinance/actions/workflows/ci.yml/badge.svg)](https://github.com/Neh2332/Dailyfinance/actions/workflows/ci.yml)

Daily Finance is a personal portfolio tracker. You sign in, record what you hold (stocks, ETFs, crypto, bonds and cash) and see net worth, profit and loss, allocation and a 30-day value chart priced from real market data.

[Try the demo in your browser](https://personal-portfolio-5v8.pages.dev/demos/dailyfinance/). It uses made-up data, so there is nothing to install or sign up for.

It has three parts:

- A Spring Boot 3.5 REST API in Java 21. It stores users and holdings in Postgres, signs users in with JWTs and does the money math in `BigDecimal`.
- A React 19 and Redux Toolkit dashboard with Recharts charts.
- A Python AWS Lambda that fetches quotes and daily closes from Yahoo Finance with yfinance and writes them to DynamoDB. The API queues price requests on SQS and reads the results back from DynamoDB.

The AWS side is a CloudFormation template. Locally it deploys into LocalStack, so the whole system runs with one `docker compose up` and no AWS account.

## How it works

```mermaid
flowchart LR
    Browser["React app<br/>nginx :3000"] -->|"/api/v1, Bearer JWT"| API

    subgraph API["Spring Boot API :8080"]
        Portfolio["Portfolio and auth"]
        Market["Market prices"]
        Scheduler["Refresh every 15 min"]
    end

    Portfolio --> PG[("Postgres<br/>users, assets")]
    Market -->|"read quotes and closes"| Prices
    Market -->|"POST /market/refresh"| Queue
    Scheduler --> Queue

    subgraph AWS["CloudFormation stack (LocalStack locally)"]
        Queue["SQS price requests"] -->|"trigger"| Lambda["Python Lambda<br/>yfinance"]
        Queue -.->|"after 3 failures"| DLQ["SQS dead-letter queue"]
        Lambda --> Prices[("DynamoDB<br/>prices, price history")]
        Lambda --> S3[("S3<br/>run snapshots")]
    end

    Lambda --> Yahoo["Yahoo Finance"]
```

1. The API sends the symbols users hold to the SQS queue, every 15 minutes and whenever someone presses Refresh prices. Cash is skipped. Symbols go out 20 to a message, and each message carries the `X-Request-Id` of the call that queued it.
2. The queue triggers the Lambda. It fetches each symbol's last month of daily bars, eight at a time, writes the latest quote and each daily close to DynamoDB and saves a JSON snapshot of the run to S3. A symbol Yahoo can't price is logged and the rest still save. If no symbol can be priced, or the write fails, the run raises, so SQS retries it and then moves it to the dead-letter queue.
3. The API values each holding at its stored market price. Without one it falls back to a manual price you entered, then to the purchase price. Each holding reports which one it used (`MARKET`, `MANUAL` or `COST`).
4. If DynamoDB is down, the summary still loads from manual and cost prices and sets `marketDataAvailable` to `false`.

[ADR 0001](docs/adr/0001-price-pipeline-outside-the-api.md) explains why prices live in a Python Lambda and DynamoDB, apart from the Java API and Postgres.

## Run it

You need Docker with Docker Compose.

```bash
git clone https://github.com/Neh2332/Dailyfinance.git
cd Dailyfinance
docker compose up --build
```

When the `web` container is up, open http://localhost:3000 and sign in as `demo` with password `demo-password`, or create an account. The demo user starts with nine holdings, and the first price refresh runs five seconds after the API starts.

The first start takes a few minutes. It builds the API and web images and packages the Lambda with its dependencies (about 47 MB) before deploying the stack into LocalStack. Later starts reuse the package.

| Service | Address | What it does |
| --- | --- | --- |
| web | http://localhost:3000 | Built React app on nginx, proxies `/api` to the API |
| api | http://localhost:8080 | Spring Boot API |
| postgres | localhost:5432 | Users and holdings |
| localstack | http://localhost:4566 | S3, DynamoDB, SQS, Lambda, IAM and CloudFormation |
| infra-init | | Runs `infrastructure/deploy.py` once against LocalStack, then exits |

LocalStack is pinned to 4.14 because newer `latest` images need a LocalStack auth token. LocalStack starts the Lambda in its own container through the Docker socket.

Stop everything with `docker compose down`. Add `-v` to delete the Postgres data.

### Settings

Compose reads overrides from a `.env` file. Copy `.env.example` to start one.

| Variable | Default | Used for |
| --- | --- | --- |
| `JWT_SECRET` | none | HMAC key for signing tokens, at least 32 bytes. The API won't start without it unless `JWT_ALLOW_GENERATED_SECRET` is true |
| `JWT_ALLOW_GENERATED_SECRET` | `true` in compose, `false` otherwise | Generate a random key when `JWT_SECRET` is empty. Tokens then stop working when the API restarts, so use it only locally |
| `DEMO_ENABLED` | `true` in compose, `false` otherwise | Create the demo user and holdings |
| `DEMO_PASSWORD` | `demo-password` in compose | Demo user's password, at least 8 characters |
| `POSTGRES_PASSWORD` | `dailyfinance` | Postgres password |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/dailyfinance` | API database |
| `AWS_ENDPOINT_URL` | `http://localhost:4566` | AWS endpoint. Leave it empty to use real AWS and the default credential chain |
| `PRICE_REFRESH_ENABLED` | `true` | Scheduled price refresh |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Origins allowed to call the API directly (the Vite dev server) |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE` | plain text, `ecs` in compose | JSON logs |

### Develop without rebuilding images

Run the dependencies in Docker and the API and web app on your machine:

```bash
docker compose up -d postgres localstack infra-init
```

```bash
cd backend-java
JWT_ALLOW_GENERATED_SECRET=true DEMO_ENABLED=true DEMO_PASSWORD=demo-password ./mvnw spring-boot:run
```

```bash
cd frontend-react
npm install
npm run dev
```

The Vite dev server runs on http://localhost:5173 and calls `http://localhost:8080/api/v1`. Set `VITE_API_BASE_URL` in `frontend-react/.env` to point it somewhere else. You need JDK 21 and Node.js 20.19+ or 22.12+.

## API

Every route is under `/api/v1`. All of them except register and login need an `Authorization: Bearer <token>` header, and every holding belongs to the signed-in user. Asking for another user's holding returns 404.

The API serves its OpenAPI spec at `http://localhost:8080/v3/api-docs` and Swagger UI at `http://localhost:8080/swagger-ui.html`. Use Authorize in Swagger UI with a token from `/auth/login` to try the protected routes.

| Method | Path | Description |
| --- | --- | --- |
| POST | `/auth/register` | Create an account and return a token. 409 if the username is taken |
| POST | `/auth/login` | Return a token. 401 on a wrong username or password |
| GET | `/portfolio/summary` | Totals, allocation by type, holdings and the 30-day value series |
| GET | `/assets` | Your holdings |
| GET | `/assets/{id}` | One holding |
| POST | `/assets` | Add a holding. 201 |
| PUT | `/assets/{id}` | Replace a holding |
| DELETE | `/assets/{id}` | Remove a holding. 204 |
| GET | `/market/prices` | Latest quotes for the symbols you hold |
| POST | `/market/refresh` | Queue a price fetch for the symbols you hold. 202 with the symbols sent |

Sign-in allows 10 attempts a minute from one address, registration 5 an hour, and price refresh 2 a minute per user. Past the limit the API returns 429 with a `Retry-After` header. The counters live in memory, so each API instance counts on its own.

`GET /actuator/health`, `/actuator/health/liveness` and `/actuator/health/readiness` are public.

Example `POST /assets` body:

```json
{
  "symbol": "VTI",
  "name": "Vanguard Total Stock Market ETF",
  "type": "ETF",
  "quantity": "2",
  "purchasePrice": "200.00",
  "currentPrice": null
}
```

`type` is one of `STOCK`, `ETF`, `CRYPTO`, `BOND` or `CASH`. `quantity` must be above zero, and the prices can't be negative. `currentPrice` is optional and is only used when there is no market quote. Crypto symbols are looked up on Yahoo as `SYMBOL-USD`, and prices are stored under the Yahoo symbol, so `ETH` the stock and `ETH` the coin never share a price.

Amounts are rounded to cents with banker's rounding (`HALF_EVEN`), and percentages are `null` when the cost basis is zero.

Errors are RFC 7807 problem details:

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Request validation failed",
  "instance": "/api/v1/assets",
  "errors": { "quantity": "must be greater than 0" }
}
```

Each response has an `X-Request-Id` header. The API logs it with method, path, status and duration for every request, and uses a safe incoming `X-Request-Id` instead of making a new one.

## Deploy to AWS

`infrastructure/deploy.py` packages the Lambda for Linux, uploads it to an artifacts bucket and creates or updates the `daily-finance-<environment>` stack. With AWS credentials set and no `AWS_ENDPOINT_URL`:

```bash
pip install boto3
python infrastructure/deploy.py --environment prod --alert-email you@example.com
```

The stack has the SQS queue and dead-letter queue, the Lambda and its IAM role, two on-demand DynamoDB tables and the snapshot bucket (90-day expiry, public access blocked). A CloudWatch alarm goes off when any message reaches the dead-letter queue and notifies an SNS topic. `--alert-email` subscribes an address to that topic, and AWS sends it a confirmation link first. The role can only write to those two tables, put objects under `quotes/` in that bucket and read from that queue. There is no VPC, NAT gateway or always-on compute. The template does not include the API or Postgres; those run in Docker.

## Tests

```bash
cd backend-java && ./mvnw test
```

```bash
cd frontend-react && npm ci && npm test
```

```bash
cd backend-python && pip install -r requirements-dev.txt && pytest
```

- API, 49 tests: JUnit 5 and Mockito tests for the portfolio math (rounding, zero cost basis, price fallbacks, history built from stored closes, DynamoDB outages), MockMvc tests on the full application context for auth, validation, user isolation and problem details, and Testcontainers tests that run the DynamoDB repository against LocalStack and the Flyway migrations against Postgres 17. The Testcontainers tests are skipped when Docker isn't running.
- Web, 20 tests: Vitest and React Testing Library tests for the auth, portfolio and market slices, the axios interceptors, sign-in and registration, and adding and editing holdings.
- Lambda, 9 tests: pytest with yfinance and boto3 replaced by fakes, so they run offline.

GitHub Actions runs all three suites, ESLint, the web build and a build of both Docker images on every push to `main` and every pull request.

## Limitations

- The 30-day chart is today's holdings valued at each day's close. The app stores holdings with an average cost, not individual buys and sells, so it can't show what you actually held on a past day.
- Quotes come from Yahoo Finance through yfinance, which uses Yahoo's unofficial endpoints. The price is the latest daily bar, so it can be delayed and is not tick data.
- The token is kept in `localStorage`, lasts 8 hours and has no refresh token. A cookie-based session would be safer against XSS.

## Project structure

```text
Dailyfinance/
├── backend-java/                 Spring Boot API and Dockerfile
│   └── src/main/java/com/dailyfinance/api/
│       ├── config/               Security, JWT, AWS clients, request logging, demo seeder
│       ├── controller/           Auth and portfolio endpoints
│       ├── dto/                  Request and response records
│       ├── exception/            Problem detail handler
│       ├── market/               DynamoDB quotes, SQS publisher, scheduler, market endpoints
│       ├── model/                User and Asset entities
│       ├── repository/           Spring Data repositories
│       └── service/              Portfolio math and auth
├── backend-python/               Price Lambda and its tests
├── frontend-react/               React app, Dockerfile and nginx config
├── infrastructure/
│   ├── cloudformation.yaml       SQS, Lambda, DynamoDB, S3 and IAM
│   └── deploy.py                 Package and deploy to AWS or LocalStack
├── docs/adr/                     Architecture decisions
├── docs/screenshots/
├── docker-compose.yml
└── .github/workflows/ci.yml
```

## Screenshots

| Dashboard | Assets | Market |
| --- | --- | --- |
| ![Dashboard page](docs/screenshots/dashboard.png) | ![Assets page](docs/screenshots/assets.png) | ![Market page](docs/screenshots/market.png) |

## License

MIT. See [LICENSE](LICENSE).
