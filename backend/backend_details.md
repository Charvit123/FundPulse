# Backend change log

Append a dated entry for every backend update. Do not rewrite earlier entries except to correct a factual error, and explain the correction.

Each entry records functional behavior, technical changes, affected files and API or data contracts, tests actually run with their results, and decisions, assumptions, risks, limitations and follow-up work.

## Entries

### 2026-12-24: Stock price ingestion

**Functional**

- Fetches stock prices every 5 minutes in market hours, allowing for the provider's delay, and stores them.
- Serves them at `/api/v1/market-data/prices` and `/status`, always with source, delay, time and freshness.
- Two sources: simulated prices, and NSE's licensed 15-minute delayed snapshot over SFTP. NSE's website is not used, because its terms prohibit automated collection.

**Technical**

- New Spring Boot 4.2.1 application on Java 21, with modules `shared`, `sourcing`, `calendar`, `marketdata` and `ingestion`. A test checks the module boundaries.
- Flyway migration `V1__stock_prices.sql` creates 8 tables. See `docs/DATABASE_SCHEMA.md`.
- Each file is stored in one transaction and only once. A database lease stops overlapping runs. A damaged file is retried on the next run without blocking others.
- Nothing is fetched or shown from a real source until its rights are recorded. Production refuses to start with simulated prices.
- Everything except the public `GET` routes is denied.
- Libraries added: JSch for SFTP, springdoc for OpenAPI. For tests only: Spring Modulith, Testcontainers and Apache SSHD.

**Tests run:** the full run had 41 tests. 40 passed and 1 found a wrong offset for the company name in NSE's securities file. After the fix, the 12 NSE tests were run again and all passed. This was on PostgreSQL 16, because Docker was not available. The Testcontainers setup with PostgreSQL 17 and `compose.yaml` have not been run. The packaged application was also started with simulated prices and its API checked.

**Decisions**

- One price is kept per stock for each 5 minutes, to limit growth.
- Spring JDBC instead of JPA, because every write is a bulk upsert.
- Raw provider files are not kept, only their checksum, until the licence says they may be.

**Limits and follow-up**

- The NSE adapter has never read a real NSE file. `docs/DATA_SOURCES.md` lists what to check first.
- NSE prices have no previous close or ISIN yet. Both are needed before iNAV can use them.
- Large price jumps are not held for review, because corporate actions are not known yet.
- There are no admin pages. Rights and special sessions are changed in the database.
