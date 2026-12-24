# FundPulse

FundPulse is an information and analytics product for researching, comparing and monitoring Indian mutual funds. Its planned key feature is an Indicative Intraday NAV (iNAV) estimate.

> Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or a guarantee of the NAV applicable to any purchase or redemption.

FundPulse is not a transaction platform, portfolio manager, personal investment tracker or personalized financial adviser. The full product scope and engineering rules are in [INSTRUCTIONS.md](INSTRUCTIONS.md).

## Status

Repository foundation only. There is no application code yet, so there is nothing to build or run.

## Layout

| Path | Purpose |
|---|---|
| `backend/` | Future Spring Boot backend, and its [change log](backend/backend_details.md) |
| `frontend/` | Future React and TypeScript frontend, and its [change log](frontend/frontend_details.md) |
| `docs/` | [Product requirements](docs/PRODUCT_REQUIREMENTS.md) and [system architecture](docs/SYSTEM_ARCHITECTURE.md), both awaiting approval, and the [progress log](docs/DEVELOPMENT_PROGRESS.md) |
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

Never commit secrets. `.env` files and `credentials.md` are ignored by Git; only `.env.example` files with placeholders are committed. No credentials are required yet.
