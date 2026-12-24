# FundPulse

FundPulse is an information and analytics product for researching, comparing and monitoring Indian mutual funds. Its planned key feature is an Indicative Intraday NAV (iNAV) estimate.

> Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or a guarantee of the NAV applicable to any purchase or redemption.

FundPulse is not a transaction platform, portfolio manager, personal investment tracker or personalized financial adviser. The full product scope and engineering rules are in [INSTRUCTIONS.md](INSTRUCTIONS.md).

## Status

The backend fetches, stores and serves stock prices, the first input of the iNAV estimate. **It uses simulated prices.** An adapter for NSE's licensed 15-minute delayed feed is built but needs a subscription, and has never been connected to NSE. See [data sources](docs/DATA_SOURCES.md). There is no frontend and no iNAV calculation yet.

## Run the backend

Needs Java 21 and Docker. In PowerShell, use `.\mvnw.cmd` instead of `./mvnw`.

```
docker compose up -d
cd backend
./mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
```

Then open http://localhost:8080/api/v1/market-data/prices or http://localhost:8080/swagger-ui.html.

Run the tests with `./mvnw test`. They start their own PostgreSQL in Docker. Without Docker, set `FUNDPULSE_TEST_DB_URL`, `FUNDPULSE_TEST_DB_USERNAME` and `FUNDPULSE_TEST_DB_PASSWORD` for an empty database that the tests may overwrite.

## Layout

| Path | Purpose |
|---|---|
| `backend/` | Spring Boot backend, and its [change log](backend/backend_details.md) |
| `frontend/` | Future React and TypeScript frontend, and its [change log](frontend/frontend_details.md) |
| `docs/` | [Product requirements](docs/PRODUCT_REQUIREMENTS.md), [system architecture](docs/SYSTEM_ARCHITECTURE.md), [interface design](docs/UI_UX_SPECIFICATION.md), and the [progress log](docs/DEVELOPMENT_PROGRESS.md). Also [data sources](docs/DATA_SOURCES.md), [API](docs/API_DOCUMENTATION.md) and [database schema](docs/DATABASE_SCHEMA.md) |
| `INSTRUCTIONS.md` | Permanent product scope and development rules |

## Proposed development baseline

These are proposals from Module 0. Exact versions will be pinned when each application is created.

| Area | Proposal |
|---|---|
| Backend | Java 21, Maven, Spring Boot 4.2.x, Flyway |
| Frontend | Node 24, npm, React 19, Vite 8, TypeScript |
| Database | PostgreSQL 17 in Docker on host port 5433 |

Port 5433 avoids a clash with a PostgreSQL server already using the default port 5432. Docker must be running for Testcontainers tests.

## Secrets

Never commit secrets. `.env` files and `credentials.md` are ignored by Git; only `.env.example` files with placeholders are committed. Local development needs none. `backend/.env.example` lists what a real price feed needs.
