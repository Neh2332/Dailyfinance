# Daily Finance

[![CI](https://github.com/Neh2332/Dailyfinance/actions/workflows/ci.yml/badge.svg)](https://github.com/Neh2332/Dailyfinance/actions/workflows/ci.yml)

Daily Finance is a personal portfolio tracker. A Spring Boot 3 REST API in Java 21 stores holdings (stocks, crypto, cash, ETFs and bonds) and computes net worth, profit and loss, and allocation by asset type. A React and Redux Toolkit dashboard shows those numbers with Recharts charts. A separate Python AWS Lambda fetches live stock and crypto quotes with yfinance. The AWS resources (S3, DynamoDB, SQS, Lambda and IAM) are defined in a CloudFormation template that deploys to LocalStack in Docker, so the whole project runs on one machine without an AWS account.

## Features

- Portfolio CRUD over REST: list, read, create, update and delete holdings, with Bean Validation on input and JSON error bodies for 400 and 404 responses.
- A portfolio summary endpoint that returns total net worth, total profit and loss (amount and percent), value per asset type and a 30-day value series for the chart.
- A React dashboard with three pages:
  - Dashboard: summary cards, a 30-day portfolio value area chart and an allocation bar.
  - Assets: an asset-allocation donut chart, a cost basis vs. current value bar chart, a holdings table, a form to add holdings and a button to remove them.
  - Market: price cards with sparklines, a crypto table, a headlines list and a "top active" list.
- A Python Lambda handler with two actions: `fetch_prices` (live quotes for AAPL, GOOGL, MSFT, AMZN, NVDA, BTC and ETH from Yahoo Finance via yfinance) and `fetch_news` (sample headlines).
- A CloudFormation template for an S3 reports bucket, DynamoDB price-cache and activity tables, two SQS queues, a Lambda function with its IAM role, and an SQS trigger for the Lambda.
- A Docker Compose file that runs LocalStack with S3, DynamoDB, SQS, Lambda, IAM and CloudFormation enabled.
- A small standalone Knockout.js page (`frontend-legacy/`) that lists sample transaction records with search and filters.
- GitHub Actions CI that runs the API tests, lints and builds the web app, and runs the Lambda tests.

## Current limitations

Some parts are not connected yet:

- The API's market endpoints (`/market/prices`, `/market/trending` and `/market/news`) return fixed sample data. The Lambda fetches live prices, but the API does not read from it or from DynamoDB.
- The 30-day portfolio history is generated from the current total with a fixed random seed. It is not stored data, and the Market page sparklines are generated in the browser.
- Holdings live in an in-memory H2 database and reset when the API restarts. Nine sample holdings are seeded on startup.
- There is no login. Spring Security handles CORS and stateless sessions, and every API route is open.
- The search box in the React header does nothing yet.
- The Lambda in the CloudFormation template uses inline placeholder code. Packaging and deploying `lambda_handler.py` with yfinance is a separate step that is not scripted.

## Tech stack

| Area | Tools |
| --- | --- |
| API | Java 21, Spring Boot 3.2 (Web, Data JPA, Security, Validation), H2, Maven |
| Web | React 19, Vite 8, Redux Toolkit 2, React Router 7, Recharts 3, Axios |
| Data fetch | Python 3.11, yfinance |
| Infrastructure | AWS CloudFormation, LocalStack 4.14, Docker Compose |
| Tests and CI | JUnit 5, Mockito, MockMvc, pytest, ESLint, GitHub Actions |
| Legacy page | Knockout.js 3.5 |

## Architecture

```mermaid
flowchart LR
    Web["React + Redux Toolkit<br/>Vite dev server :5173"]

    subgraph API["Spring Boot API :8080"]
        Ctrl["REST controllers<br/>/api/v1"] --> Svc["PortfolioService"]
        Svc --> Repo["Spring Data JPA"]
        Repo --> H2[("H2 in-memory DB")]
    end

    subgraph LocalStack["LocalStack :4566, CloudFormation stack"]
        SQS["SQS reports queue"] -->|"event source mapping"| Lambda["Lambda<br/>lambda_handler.py"]
        Lambda -.->|"IAM allows, not used yet"| DDB[("DynamoDB<br/>price cache, activity log")]
        Lambda -.->|"IAM allows, not used yet"| S3[("S3 reports bucket")]
    end

    Yahoo["Yahoo Finance"]

    Web -->|"HTTP JSON"| Ctrl
    Lambda -->|"yfinance"| Yahoo
    Ctrl -.->|"planned: read cached prices"| DDB
```

Solid arrows are implemented. Dashed arrows are access the template grants or connections planned for later. The Lambda reaches Yahoo Finance when `lambda_handler.py` runs locally; the copy deployed by the template is a placeholder (see the limitations above).

### API endpoints

All routes are under `http://localhost:8080/api/v1`.

| Method | Path | Description |
| --- | --- | --- |
| GET | `/portfolio/summary` | Net worth, profit and loss, allocation by type, holdings and the 30-day series |
| GET | `/assets` | All holdings |
| GET | `/assets/{id}` | One holding, or 404 |
| POST | `/assets` | Create a holding. 201 on success, 400 on invalid input |
| PUT | `/assets/{id}` | Update a holding. 404 if missing, 400 on invalid input |
| DELETE | `/assets/{id}` | Delete a holding. 204 on success, 404 if missing |
| GET | `/market/prices` | Sample quotes |
| GET | `/market/trending` | Sample "top active" list |
| GET | `/market/news` | Sample headlines |

Example body for `POST /assets`:

```json
{
  "symbol": "VTI",
  "name": "Vanguard Total Stock Market ETF",
  "type": "ETF",
  "quantity": 2,
  "purchasePrice": 200,
  "currentPrice": 250
}
```

`type` must be one of `STOCK`, `CRYPTO`, `CASH`, `ETF` or `BOND`.

## Getting started

### Prerequisites

- JDK 21 or newer
- Node.js 20.19+ or 22.12+ (required by Vite 8)
- Python 3.11
- Docker with Docker Compose, only for LocalStack
- AWS CLI, only for deploying the CloudFormation template

### 1. Clone

```bash
git clone https://github.com/Neh2332/Dailyfinance.git
cd Dailyfinance
```

### 2. Run the API

```bash
cd backend-java
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

The API starts on `http://localhost:8080` and seeds nine sample holdings. The H2 console is at `http://localhost:8080/h2-console` (JDBC URL `jdbc:h2:mem:dailyfinance`, user `sa`, empty password).

### 3. Run the web app

In a second terminal:

```bash
cd frontend-react
npm install
npm run dev
```

Open `http://localhost:5173`. The app calls `http://localhost:8080/api/v1` by default. To use a different API address, copy `.env.example` to `.env` and change `VITE_API_BASE_URL`.

### 4. Run the Lambda handler locally (optional)

```bash
cd backend-python
python -m venv .venv
source .venv/bin/activate     # Windows: .venv\Scripts\activate
pip install -r requirements.txt
python lambda_handler.py
```

This prints the `fetch_prices` response with live quotes. It needs internet access to reach Yahoo Finance.

### 5. Start LocalStack and deploy the stack (optional)

From the repository root:

```bash
docker compose up -d
```

LocalStack listens on `http://localhost:4566`. The image is pinned to 4.14 because newer `latest` images exit unless a LocalStack auth token is set. The container name and data folder can be changed with the variables in `.env.example`.

Deploy the CloudFormation template to LocalStack with the AWS CLI and LocalStack's dummy credentials:

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION=us-east-1

aws --endpoint-url=http://localhost:4566 cloudformation deploy \
  --template-file infrastructure/cloudformation.yaml \
  --stack-name daily-finance-dev \
  --capabilities CAPABILITY_NAMED_IAM

aws --endpoint-url=http://localhost:4566 dynamodb list-tables
```

This creates the `daily-finance-reports-dev` bucket, the `daily-finance-prices-dev` and `daily-finance-activity-dev` tables, the `daily-finance-reports-queue-dev` and `daily-finance-price-updates-dev` queues, and the `daily-finance-data-fetch-dev` Lambda. Stop LocalStack with `docker compose down`.

The same template deploys to a real AWS account if you drop `--endpoint-url` and pass `--parameter-overrides Environment=prod`. It uses on-demand DynamoDB billing, a 256 MB Lambda and a 90-day expiry on the S3 bucket to keep costs low.

### 6. Open the legacy page (optional)

Open `frontend-legacy/index.html` in a browser. It loads Knockout.js from a CDN and uses built-in sample data.

## Running tests

Run each from the repository root:

```bash
(cd backend-java && ./mvnw test)
```

```bash
(cd frontend-react && npm ci && npm run lint && npm run build)
```

```bash
(cd backend-python && pip install -r requirements-dev.txt && pytest)
```

The Java suite has service unit tests and MockMvc tests against the seeded database. The Python tests stub out yfinance, so they run without network access. GitHub Actions runs the same three checks on every push to `main` and on every pull request (`.github/workflows/ci.yml`).

## Project structure

```text
Dailyfinance/
├── backend-java/                 Spring Boot API
│   ├── src/main/java/com/dailyfinance/api/
│   │   ├── config/               Security and CORS config, sample data seeder
│   │   ├── controller/           Portfolio and market REST controllers
│   │   ├── dto/                  Request and response objects
│   │   ├── model/                Asset JPA entity
│   │   ├── repository/           Spring Data repository
│   │   └── service/              Portfolio calculations
│   ├── src/test/java/            Service unit tests and MockMvc tests
│   └── pom.xml
├── frontend-react/               React dashboard
│   ├── src/api.js                Shared Axios client
│   ├── src/features/             Redux slices (portfolio, market)
│   ├── src/pages/                Dashboard, Assets and Market pages
│   └── .env.example
├── backend-python/               Lambda handler and pytest tests
├── frontend-legacy/              Knockout.js records page
├── infrastructure/
│   └── cloudformation.yaml       S3, DynamoDB, SQS, Lambda and IAM
├── docs/screenshots/
├── docker-compose.yml            LocalStack
└── .github/workflows/ci.yml
```

## Screenshots

The screenshots show the seeded sample data.

| Dashboard | Assets | Market |
| --- | --- | --- |
| ![Dashboard page](docs/screenshots/dashboard.png) | ![Assets page](docs/screenshots/assets.png) | ![Market page](docs/screenshots/market.png) |

<!-- Add new screenshots or a short GIF to docs/screenshots/ and link them here. -->

## License

MIT. See [LICENSE](LICENSE).
