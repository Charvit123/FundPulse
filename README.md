# FundPulse

FundPulse is an information and analytics product for researching, comparing and monitoring Indian mutual funds. Its key feature is an Indicative Intraday NAV (iNAV) estimate.

> Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or a guarantee of the NAV applicable to any purchase or redemption.

FundPulse is not a transaction platform, portfolio manager, personal investment tracker or personalized financial adviser. The full product scope and engineering rules are in [INSTRUCTIONS.md](INSTRUCTIONS.md).

## Status

The backend fetches, stores and serves stock prices, the first input of the iNAV estimate. **It uses simulated prices by default.** On your own computer it can use real ones from Upstox, see [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md#upstox-on-your-own-computer). An adapter for NSE's licensed 15-minute delayed feed is built but needs a subscription, and has never been connected to NSE. It also stores end-of-day prices, and operators can watch and control it as described in [operations](docs/OPERATIONS.md). See [data sources](docs/DATA_SOURCES.md). **On your own computer only,** a free BharatStock key can fill the fund list, NAVs and portfolios, see [the steps](docs/DATA_SOURCES.md#bharatstock-on-your-own-computer). The rest of this section describes the state without it. The fund list has its tables, API and explorer page, but **holds no funds**, because AMFI's terms need written permission first. Official NAVs have their ingestion, history, API and a fund page, but **no NAV is loaded**, for the same reason. Historical performance is calculated from official NAVs, so it is also empty for now. Disclosed holdings have their file reader, history, API and a section on the fund page, but **no portfolio is loaded and no fund house is covered**, because the fund houses checked need to give written permission. The Indicative NAV engine, its API, the tracker, the contribution of each share and a section on the fund page are built for domestic equity funds. **They show no estimate yet**, because there are no funds, no portfolios and no real prices, no source for splits and dividends, and no accuracy check. See [the method](docs/FINANCIAL_CALCULATIONS.md) and [what is needed](docs/OPERATIONS.md#estimates). Fund Comparison puts two to five funds side by side with their returns, portfolios and overlap. Stock Overlap shows what they have in common, and the holdings section of a fund compares two dated portfolios. Sector Analysis and Risk & Analytics show sector weights, changes and concentration, and standard deviation and maximum drawdown. Sharpe, Sortino, alpha, beta and tracking error are built, but **have no approved source for index levels or a risk-free rate**. The Dashboard and Market Overview summarise all of it: today's session, estimated movers and sectors, returns by category, and the age of all data. **No index such as Nifty or Sensex is shown**, because that needs a licence. Stored estimates are compared with the official NAVs of the same day, and iNAV Accuracy shows the errors and every day that was left out. **No result comes from real data,** so nothing is known yet about the real accuracy. All of this is built, and also **empty until there are funds**. Operators have their own pages at `/admin`, behind a sign-in with one-time codes, to watch and repair all of it. **There is no public registration.** Methodology, Data sources, Disclaimer and Privacy explain the figures and the site. The menu entry Fund Holdings is not built yet. A server setup is prepared in `deploy/`, but **nothing is deployed**, and the [launch checklist](docs/LAUNCH_CHECKLIST.md) says what is missing.

## Run the backend

Needs Java 21 and Docker. In PowerShell, use `.\mvnw.cmd` instead of `./mvnw`.

```
docker compose up -d
cd backend
./mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
```

Then open http://localhost:8080/swagger-ui.html, http://localhost:8080/api/v1/market-data/prices, http://localhost:8080/api/v1/funds or http://localhost:8080/actuator/health.

On Windows, `mvnw.cmd` makes Maven use the certificates that Windows trusts. A virus scanner that reads HTTPS, such as Avast, would block the downloads otherwise. An own `MAVEN_OPTS` replaces that setting. The backend works and writes its log in UTC on every computer. Start it from a normal terminal window.

| Profile | Purpose |
|---|---|
| `local` | Development, with simulated prices at any time of day |
| `staging` | Like production, but always with simulated prices |
| `prod` | Production. Needs `FUNDPULSE_DB_URL`, and refuses simulated prices |

Settings are environment variables, listed in `backend/.env.example`. The application does not read `.env` files.

Run the tests with `./mvnw test`, or `./mvnw verify` to also build the package. They start their own PostgreSQL in Docker. Without Docker, set `FUNDPULSE_TEST_DB_URL`, `FUNDPULSE_TEST_DB_USERNAME` and `FUNDPULSE_TEST_DB_PASSWORD` for an empty database that the tests may overwrite.

## Run the frontend

Needs Node 22.22.2 or later, or Node 24.15 or later. The same commands work in PowerShell.

```
cd frontend
npm ci
npm run dev
```

Then open http://localhost:5173. The admin pages are at http://localhost:5173/admin and need an account, which [this command](docs/OPERATIONS.md#admin-accounts) makes. Explore Mutual Funds, Historical Performance and the page of each fund are built. The header shows the price status when the backend is running, and says that it is not available otherwise. http://localhost:5173/design-system shows every shared component with invented content.

| Command | Purpose |
|---|---|
| `npm run check` | Formatting, lint, types, unit tests and production build |
| `npm test` | Unit and component tests |
| `npm run format` | Fix the formatting |
| `npx playwright install chromium`, then `npm run e2e` | Browser and accessibility tests. No backend is needed. The install is needed once |
| `npm run build`, then `npm run preview` | Production build on http://localhost:4173 |

Settings are optional. To change one, copy `frontend/.env.example` to `frontend/.env.local`. Values starting with `VITE_` are visible to every visitor, so they must never hold a secret.

## Layout

| Path | Purpose |
|---|---|
| `backend/` | Spring Boot backend, and its [change log](backend/backend_details.md) |
| `frontend/` | React and TypeScript frontend, and its [change log](frontend/frontend_details.md) |
| `deploy/` | Setup for a server, see the [deployment guide](docs/DEPLOYMENT_GUIDE.md) |
| `docs/` | [Product requirements](docs/PRODUCT_REQUIREMENTS.md), [system architecture](docs/SYSTEM_ARCHITECTURE.md), [interface design](docs/UI_UX_SPECIFICATION.md), and the [progress log](docs/DEVELOPMENT_PROGRESS.md). Also [data sources](docs/DATA_SOURCES.md), [financial calculations](docs/FINANCIAL_CALCULATIONS.md), [API](docs/API_DOCUMENTATION.md) [database schema](docs/DATABASE_SCHEMA.md), [operations](docs/OPERATIONS.md), [testing](docs/TESTING_STRATEGY.md), [deployment](docs/DEPLOYMENT_GUIDE.md), the [launch checklist](docs/LAUNCH_CHECKLIST.md) and [regulatory questions](docs/REGULATORY_AND_COMPLIANCE.md) |
| `INSTRUCTIONS.md` | Permanent product scope and development rules |

## Proposed development baseline

These are proposals from Module 0. Exact versions are in `backend/pom.xml` and `frontend/package-lock.json`.

| Area | Proposal |
|---|---|
| Backend | Java 21, Maven, Spring Boot 4.2.x, Flyway |
| Frontend | Node 24, npm, React 19, Vite 8, TypeScript |
| Database | PostgreSQL 17 in Docker on host port 5433 |

Port 5433 avoids a clash with a PostgreSQL server already using the default port 5432. Docker must be running for Testcontainers tests.

## Secrets

Never commit secrets. `.env` files and `credentials.md` are ignored by Git; only `.env.example` files with placeholders are committed. Local development needs none. `backend/.env.example` lists what a real price feed needs, and `deploy/.env.example` what a server needs.
