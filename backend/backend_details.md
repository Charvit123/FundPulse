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

### 2026-12-25: Backend foundation (Module 5)

The application, database, Flyway, validation and health endpoint already existed. This entry fills the gaps and keeps that work.

**Functional**

- Every error now has one format, with a stable code and a request ID. Validation errors name each invalid input. `docs/API_DOCUMENTATION.md` has the codes.
- When the database is down, the API answers 503 within about 5 seconds instead of 500.
- Health has separate liveness and readiness checks. Readiness includes the database.
- The API description has a title, the iNAV disclaimer and the error format, and lists only `/api/v1`.
- No business logic was added. The market data responses are unchanged.

**Technical**

- Spring Data JPA was added. Hibernate only checks the schema, and Flyway still owns it. JPA and the existing SQL code share transactions. There are no entities yet.
- All 17 modules of the architecture exist. Each `package-info.java` lists the modules it may use, and the boundary test fails on any other use. 12 of them are still empty: `fund`, `officialnav`, `holdings`, `inav`, `reconciliation`, `performance`, `risk`, `overlap`, `sector`, `comparison`, `marketoverview` and `admin`.
- `shared` has the response body (`ApiResponse`, `PageInfo`), `ResourceNotFoundException`, the error handler and the request ID filter.
- Each request logs one line with method, path, status and time. Query strings and client addresses are left out.
- New profiles `staging`, `hosted` and `test`. `application-prod.yml` became `application-hosted.yml`, which `staging` and `prod` share.
- The check against simulated prices in production now runs before any database connection. Before, Flyway could change the database first.

**Tests run:** `./mvnw verify`: 61 of 61 passed, on PostgreSQL 17 through Testcontainers. This closes the gap from the last entry: the full set has now passed after the NSE fix, and Docker works. `compose.yaml` was started, and the packaged application ran on it with the `local` and `staging` profiles. Stopping the database gave 503, and starting it again recovered. `prod` refused to start with simulated prices and without a database URL. A deliberate forbidden dependency made the boundary test fail. All on Linux, not on Windows.

**Decisions**

- Java 21, Spring Boot 4.2.1, Maven and Flyway stay, as approved in the architecture. 4.2.1 is the newest release on Maven Central.
- Addresses that are not public get 403, not 404, because the list of public addresses is explicit. Each module adds its own.
- No Dockerfile for the application. It belongs to the deployment module.

**Limits and follow-up**

- `ApiResponse` has no real endpoint yet. The first fund endpoint should use it.
- Moving the market data endpoints to it would need a matching frontend change.
- A successful `prod` start was not tested, because no real price source is available.
- No new credentials. `backend/.env.example` gained the profile and port.

### 2026-12-26: Fund and AMC master (Module 6)

**Functional**

- New public endpoints: fund search with filters, sorting and pages, one fund by scheme code, AMCs, and categories. The contract is in `docs/API_DOCUMENTATION.md`.
- A fund is listed once, with its plans and options inside. Searching a scheme code or ISIN lists only that plan.
- No funds are loaded. AMFI's terms do not allow showing its list without written permission, and no fund was invented outside the tests.
- An invalid choice, such as `plan=direct`, is now answered with the allowed values. This applies to all endpoints.

**Technical**

- Migration `V2__fund_master.sql`: `amc`, `fund_category`, `benchmark`, `scheme` and `scheme_plan`. See `docs/DATABASE_SCHEMA.md`. `data_provider.declared_delay_minutes` can now be empty.
- The `fund` module has the first JPA entities. They are read-only.
- `DataProviders.displayable()` in `sourcing` lists the sources that may be shown today. Invented sources are left out in production. Every fund query is limited to that list, including AMC, category, plan, benchmark and successor.
- `/api/v1/funds/**`, `/api/v1/amcs/**` and `/api/v1/fund-categories` were added to the public addresses, for `GET` only.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `./mvnw verify` ran 104 tests and all passed. It had skipped the check that production hides invented funds, because that test was a nested class. The test became its own class, `ProductionFundMasterTest`, and passed in a separate run, so all 105 tests have passed. The packaged application was also started on an empty database and on the test fixture. With 4,000 extra test schemes and 20,000 plans, each request took about 0.1 seconds or less.

**Decisions**

- Scheme, plan and option are not unique together, because AMFI has several codes for the same combination.
- Status stays empty unless a source states it. A listed code does not prove that a scheme is active.
- There are no text search indexes, because the list is small and the measured times are low.
- The older tests now empty their tables with `CASCADE`, because the new tables refer to `ingestion_run`.

**Limits and follow-up**

- There is no importer. It belongs to the ingestion module and needs AMFI's permission or another approved source.
- A scheme has one current category and benchmark. Their history, former scheme names and fund managers are not stored.
- The iNAV eligibility filter and sorting by NAV date or returns need later modules.

**Credentials:** none needed.

### 2026-12-26: Official NAV ingestion and history (Module 7)

**Functional**

- Fetches AMFI's daily NAV file, checks each row, and stores official NAVs with their history and corrections. Switched off by default, and nothing is fetched until the right to store AMFI's data is recorded.
- New public endpoints: latest NAV and NAV history of a plan. New operator endpoint to start a run. The contracts are in `docs/API_DOCUMENTATION.md`.
- No real NAV is loaded. AMFI was not contacted by the application.

**Technical**

- Migration `V3__official_nav.sql`: `official_nav`, `rejected_nav`, general names for the run counters, and who started a run. See `docs/DATABASE_SCHEMA.md`.
- `ingestion`: the `OfficialNavSource` port, the `adapter.amfi` package, the job and its schedule. `officialnav`: checks, storage and reading. `fund.api`: finds plans by scheme code. `admin`: token check and the operator endpoint, with its own security chain.
- `DataProviders.activeNavProvider()` and `NavProviderSettings` select the source. `SourceCredits` replaces code that was private to the fund controller.
- The scheduler has 2 threads, so a slow NAV source does not hold up prices.
- Settings: `fundpulse.official-nav`, `official-nav-ingestion`, `amfi-nav` and `admin`.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `./mvnw verify`, 184 of 184 passed. 79 are new: file format, HTTP failures and retries against a local server, value and date checks, duplicates, corrections, unknown schemes, shortened files, rights, lateness, API and operator access. A first run found one failure: plans were read through the JPA cache, so a scheme added in the same transaction was missed. They are now read with a direct query.

The packaged application was also run on a temporary database with an invented file of about 14,000 rows. Storing all of them took 1.1 seconds, and repeating the file 0.3 seconds without adding rows. The token did not appear in the log.

**Decisions**

- A file is always processed again, even with the same checksum, because an unknown scheme may be known by then.
- Large changes are marked, not held back. This differs from the first plan, see `docs/SYSTEM_ARCHITECTURE.md` section 6.
- A bearer token instead of a login, because operator accounts belong to the admin module.
- No backfill, because AMFI documents no address for it. The history starts with the first run.
- No invented NAV source for local use, so nothing invented can be taken for an official NAV.

**Limits and follow-up**

- Needs AMFI's written permission and a fund list importer before any NAV appears.
- The format was read from AMFI's file, but the adapter has never read a complete real one.
- Raw files are not kept. The checksum, each published value and each rejected row are.
- Whether a NAV is late uses one rule for all funds. There are no alerts apart from the log.
- An operator run waits for its result. A proxy with a short timeout may cut the answer, but not the run.

**Credentials:** `FUNDPULSE_ADMIN_TOKEN`, optional. `backend/.env.example` and `credentials.md` describe it. AMFI's file needs none.

### 2026-12-26: Historical performance (Module 8)

**Functional**

- Returns of a plan for 10 periods, CAGR for periods over one year, rolling 1, 3 and 5-year returns, daily changes, and returns of up to 100 plans to one common end date. Only from official NAVs.
- Every period without a return says why. IDCW, bonus and unknown options have no returns. No benchmark comparison, because no index data is licensed.
- New endpoint with all NAVs of a plan, for charts. The contracts are in `docs/API_DOCUMENTATION.md`.
- No real return can be shown yet, because no real NAV is loaded.

**Technical**

- `performance` module: `ReturnMath`, `ReturnPeriod`, `PeriodReturn` and `RollingReturns` are plain calculations without Spring, database or clock. `PerformanceService` reads the data and checks rights. It may now also use `sourcing`, for rights and credits.
- `officialnav.api.OfficialNavReader` gives NAVs to other modules. `SchemePlans` finds several plans with their option, plan and category, and `OptionType` and `PlanType` moved to `fund.api`.
- Migration `V4__large_nav_changes.sql` adds one index. No returns are stored.
- Responses are compressed, because a chart can have thousands of NAVs.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `./mvnw verify`, 259 of 259 passed. 75 are new: hand-calculated formulas, period boundaries, missing NAVs, rolling windows, rights, options, common end date, warnings, pages and invalid input. A first run had one failure, a wrong expected value in a test case that was removed.

The packaged application was also run on a temporary database with about 10,000 invented NAVs. A separate script recalculated 13,218 returns from the raw NAVs with 50 digits, and all were equal. Single requests took 0.05 to 0.12 seconds.

**Decisions**

- No approved methodology for returns existed, so `docs/FINANCIAL_CALCULATIONS.md` defines one, version `PERF-1`. Section 9 there has the reasons.
- Returns are calculated on request, not stored as the architecture first planned. Corrections then apply at once, and nothing can become out of date.
- Returns need the right to derive, not only to display.
- The total-return and benchmark formulas are described but not built, because no data exists to use or check them with.

**Limits and follow-up**

- Not measured with 14,000 plans or many visitors at once.
- Unit splits are only marked when the NAV changes by more than 20%.
- "1D" can cover more than one trading day when a NAV is missing.

**Credentials:** none needed.

### 2026-12-26: Holdings and disclosure history (Module 9)

**Functional**

- An operator can upload a fund house's monthly portfolio file. FundPulse checks it and stores each scheme's portfolio with its date, source and history.
- New public endpoints: the latest portfolio of a fund or the one of an earlier day, and the list of days. The contracts are in `docs/API_DOCUMENTATION.md`.
- Shares are matched with stocks by ISIN. Lines without a match, a weight or a valid ISIN stay in the portfolio and say what is missing.
- A fund without a portfolio says why, for example that its fund house is not covered. Today that is every fund house.

**Technical**

- Migration `V5__portfolio_disclosures.sql`: five tables and an index on `security.isin`. See `docs/DATABASE_SCHEMA.md`.
- `ingestion`: the `PortfolioFormat` port, the `adapter.portfolio` package and the job. The file is stored before it is read, so a failed file is not lost. `holdings`: checks, revisions, matching and the API. `marketdata.api.SecurityLookup` finds stocks by ISIN. `admin`: the upload endpoint, behind the existing token.
- `PlanProfile` and `SchemePlans` also give the scheme and fund house. `DataProviders.find` gives one source.
- New library Apache POI 6.0.1, for `.xls` and `.xlsx`. Uploads are limited to 10 MB.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `./mvnw verify` ran 338 tests, and 336 passed. 79 are new: file layouts, dates, units, weights, missing and invalid fields, damaged files, scheme names, totals, duplicates, revisions, history, matching, rights and operator access. The other 2 counted runs that other tests had left in the shared test database. They were corrected and their class passed, 24 of 24. The full set was not run again, because only those tests had changed. An earlier run of the new tests found one real fault: a weight written as "0.60" instead of "0.6" counted as another portfolio. It is fixed.

The packaged application was also run on a temporary database with an invented file of four sheets. Three portfolios of 32 lines were stored, and the sheet of an unknown scheme was refused and reported. The token did not appear in the log.

**Decisions**

- One adapter that finds columns by their headings, instead of one for each fund house, because no real file could be used to write those. A fund house with another layout gets its own adapter behind the same port.
- Upload by hand first, as decision D-14 of the architecture says. Nothing is downloaded.
- Anything unclear is refused, not guessed: scheme names, dates such as 05/06/2026, units, and two versions in one file.
- The match with a stock is looked up on each request, so it is never out of date.
- Adding weights up needs the right to calculate. Showing the lines does not.

**Limits and follow-up**

- The adapter has never read a real file.
- NSE's price files have no ISIN, so with that feed no share is matched until ISINs come from another source. The estimate needs this.
- Scheme names must be equal to the names in the file. Alternative names cannot be stored yet.
- Only headings in a single row are understood.
- The newest upload wins, so an old file of the same day, uploaded later, replaces a newer one. Both revisions are kept.

**Credentials:** none new.

### 2026-12-26: Market data ingestion (Module 10)

This completes the stock price work of 2026-12-24. The adapter, 5-minute prices, session times and delay check existed already.

**Functional**

- Official end-of-day prices are fetched, stored as history, and used as the previous close. NSE prices can therefore show a change in percent. The change is left out when a split or bonus issue could explain it.
- A stock that has not traded for more than 30 minutes is marked as stale, even while the feed works.
- Operators can see the health and all runs, fetch missed days, load history, pause and resume, and upload ISINs. See `docs/OPERATIONS.md`.
- Uploaded ISINs connect NSE's stocks with fund holdings, which was not possible before.
- **No real price has been fetched.** No provider is chosen or paid for.

**Technical**

- Migration `V6__market_data_operations.sql`: end-of-day prices, uploaded ISINs, rejected prices, the pause and calendar years. `security` gets `listed_on` and `isin_source_code`.
- `ingestion`: `PriceJobRunner` has what both price jobs share, `DailyPriceIngestion` and `IsinIngestion` are new. After a lost connection a run goes on over a new one. After 3 failed runs the schedule waits. Requests to NSE have a minimum gap.
- NSE adapter: reads `CMBhavcopy_DDMMYYYY.txt`, which is described in the same document as the price files.
- `marketdata`: `QuotedPrice` decides on the previous close, and `PriceMonitor` gives operators numbers. `FreshnessStatus` moved to `marketdata.api`, and `Isin` from `holdings` to `shared.api`.
- API: prices have the new fields `previousCloseSource` and `changeUnavailableReason`. Nothing was removed. New operator endpoints under `/api/v1/admin/stock-prices`, behind the existing token.
- New settings in `application.yml`: `failures-before-wait`, `wait-after-failures`, `stock-stale-after` and `request-gap`. The scheduler has 3 threads.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `mvn verify` ran 383 tests, and 380 passed. The other 3 were in `HoldingsIntegrationTest` and had causes in the tests: two met stocks that other tests had left in the shared database, and one built its spreadsheet twice, which gives different files when the second changes. That one also failed on the earlier code. They were corrected and the class passed, 24 of 24. The full set was not run again, because only that class and its fixture had changed. 45 tests are new. They use a local SFTP server with invented files, and cover file formats, missed days, lost connections, repeated failures, pause, rejected prices, ISINs, changed symbols, delisted stocks, health and access. One of them found a real fault, a query for the health page that failed, and it is fixed.

The packaged application was also run on an empty temporary database with simulated prices. All six migrations, health, history for 14 trading days, pause and the run list worked. The token did not appear in the log.

**Decisions**

- The end-of-day file of the same NSE product, instead of another source, because it needs no second contract as far as the document shows.
- ISINs are uploaded in a small CSV format of our own, because no source for them is approved.
- A new symbol loses its uploaded ISIN. A missing match is visible, and a wrong one is not.
- Large moves are stored and shown without a change, instead of being held back as first planned.
- No public price history endpoint, because no page needs one.

**Limits and follow-up**

- The NSE adapter has never read a real file. `docs/DATA_SOURCES.md` lists what to check first.
- No corporate actions. Smaller ones, such as dividends, give a wrong change on that day. The estimate needs them.
- Corrected end-of-day prices replace the earlier ones without a history.
- Suspended stocks are not marked as such, because NSE's document contradicts itself about that field. They become stale.
- No alerts apart from the health page and the log.

**Credentials:** none new. The operator endpoints use the optional `FUNDPULSE_ADMIN_TOKEN`.

### 2026-12-26: Indicative NAV engine (Module 11)

**Functional**

- Every approved domestic equity fund gets one estimate for each new price time in a session. It has the movement since the previous close, the coverage, and the reason for every share that could not be used.
- A fund that does not meet the limits gets a stored record with the reason, and no figure.
- A Growth option also gets a value in rupees, when the official NAV of exactly the previous trading day may be used. Other options get only the percentage.
- Estimates from real data stay hidden until the method is released after an accuracy check. Rights, category and release are checked on every request.
- **No category is approved and no real data exists**, so today the API answers that there is no estimate.

**Technical**

- `inav.domain.EquityMethod` is the calculation, without clock or database. `Exposure` decides whether a portfolio is suitable. `EstimateJob` runs it, and `IndicativeNavService` applies the result to the NAV of a plan.
- Migration `V7__indicative_nav.sql`: seven tables, described in `docs/DATABASE_SCHEMA.md`.
- No overlap: a partial unique index allows one running row, with a lease that is renewed for each fund. A run whose lease was taken over stops.
- New interfaces for the `inav` module: `EstimatePrices` in `marketdata.api`, `DisclosedPortfolios` in `holdings.api`, and `SchemeProfile` in `fund.api`. `FreshnessCalculator` moved to `marketdata.api`.
- API: three new `GET` endpoints, see `docs/API_DOCUMENTATION.md`. Nothing existing changed.
- Setting `fundpulse.indicative-nav` in `application.yml`. The scheduler has 4 threads.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `mvn -B verify` ran 444 tests, and all passed. 61 are new: 35 for the method with hand-calculated results and each limit, 3 for failures of the job, and 23 from the tables to the API, with holidays, session times, a second run at the same time, withdrawn rights and missing data.

The packaged application was also run with simulated prices on a temporary database with invented funds and a test session. The stored movement was equal, to 10 decimals, to a separate calculation from the prices in the API.

**Decisions**

- Corporate actions are entered by an operator, together with the days for which the list is complete. Without that statement, estimates from real prices are withheld, because an unknown split would give a wrong figure that looks right.
- When no closes of the portfolio's day are stored, disclosed weights are used and marked. The alternative, no estimate until February 2027, would hide a small error behind a missing feature.
- The rupee value is calculated on request and not stored, so it always follows the official NAV.
- The estimate job looks for new prices itself, instead of being called by the price job, because the two modules must not depend on each other.
- Full holdings are kept only for the newest estimate of a day.

**Limits and follow-up**

- The method has not been compared with any official NAV, and no finance professional has reviewed it. Section 9 in `docs/FINANCIAL_CALCULATIONS.md` lists what it leaves out.
- Categories, corporate actions and the release are set in the database. There is no operator address for them.
- Old estimates are not deleted.
- The estimate job is not part of the operators' health answer.

**Credentials:** none needed.

### 2026-12-26: Stock contribution analysis (Module 12)

**Functional**

- A new public address answers how much each share contributed to the latest estimate of a fund: its return, disclosed weight, weight used and contribution, the largest rises and falls, and the shares without a usable price with the reason.
- What is assumed for shares without a price is a part of its own, so everything adds up to the estimate.
- The parts are added up again on every request. If they do not match the estimate within the documented tolerance, none is shown.
- A withheld or unavailable estimate has no contributions. Rights, category and release are checked as for the estimate, so **real data stays hidden** and there is still nothing real to show.

**Technical**

- `inav.domain.Contributions` holds the calculation, without clock or database. `IndicativeNavService.contributions` applies the checks.
- `GET /api/v1/funds/{schemeCode}/indicative-nav/contributions?top=5`, see `docs/API_DOCUMENTATION.md`. Nothing existing changed.
- Migration `V8__disclosed_weight.sql` adds the disclosed weight to `estimate_holding`. Only the weight used was stored before.
- The latest estimate and its shares are now read from one snapshot of the database. Before, a new estimate stored between the two reads could delete the shares of the first one, and the answer would have been incomplete.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `mvn -B verify` ran 455 tests, and all passed. 11 are new: 8 for the calculation, with hand-calculated results, the limit of the tolerance and 500 generated portfolios, and 3 from the tables to the API. In the first run the test with generated portfolios failed, because its portfolios had too little equity to get an estimate. The test was corrected, not the calculation.

The packaged application was also run on a temporary database with an invented fund of 16 shares. The contributions added up to the estimate with a difference of 0.

**Decisions**

- An address of its own, instead of more fields in the estimate, because the overview and other clients do not need the shares.
- Contributions have 8 decimals and not 4, because 60 figures rounded to 4 decimals would not add up.
- The method keeps its version `EQ-1`, because no figure of the estimate changed.

**Limits and follow-up**

- Only the newest estimate of a day can be split, because earlier ones do not keep their shares.
- The contributions share every limit of the estimate, whose accuracy has not been measured.

**Credentials:** none needed.

### 2026-12-26: Fund comparison (Module 13)

**Functional**

- A new public address compares two to five plans: AMC, category, stated benchmark, official NAV, returns up to one common date, the latest disclosed portfolio with its largest holdings, concentration and industries, and the stock overlap of each pair. A second one gives the growth of 100 from a common start.
- Warnings say when categories, benchmarks, plans, options, NAV dates, periods, portfolio dates or industry names differ, and when something could not be checked because it is not known.
- Repeated codes, fewer than two, more than five, and fields that are not supported are refused with the reason. An unknown code is reported while the others are compared.
- AUM, expense ratio, benchmark returns and risk metrics are listed as not supported. **There is no real data to compare yet.**

**Technical**

- `comparison` module: `ComparisonService` collects, `ComparisonWarning` and `PortfolioFigures` decide and calculate, `ComparisonController` answers. It now may use `sourcing` and `overlap`.
- `overlap.api.PairOverlap` is the calculation, ready for the Stock Overlap page.
- New interfaces for other modules: `FundReturns` in `performance.api`, `FundCatalog` in `fund.api`. `Unavailable` moved from `performance.domain` to `performance.api`. `DisclosedPortfolios` also gives the industry and the reason for a missing portfolio.
- API: two new `GET` endpoints, see `docs/API_DOCUMENTATION.md`. Nothing existing changed. No migration.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `mvn -B verify` ran 493 tests, and all passed. 38 are new: from the tables to the API with invalid, repeated, unknown and hidden codes, too few and too many, and unsupported fields, and hand-calculated cases for growth, overlap and concentration. In an earlier run 2 of the new tests failed. One expected a wrong yearly return, which a separate calculation with 50 digits showed (11.1775%), and one read a benchmark that the test itself had changed behind Hibernate. The tests were corrected.

The packaged application was also run on a temporary database with five invented funds and up to 5.8 years of NAVs. The first comparison of five took 0.3 seconds. This is not a load test.

**Decisions**

- Unsupported fields are an error only when asked for with `fields`. Otherwise they are listed with the reason, so that the page can say why they are missing.
- Unknown codes do not fail the request, because a shared link should survive a fund that disappears.
- Overlap and concentration have their own method version, `PORT-1`.

**Limits and follow-up**

- Industries of different fund houses are joined only by equal names. A common classification needs a source with confirmed usage terms.
- Swagger names response types by their short class name, so two older types called `PlanView` still share one entry there. The answers are not affected.

**Credentials:** none needed.

### 2026-12-26: Stock overlap and portfolio changes (Module 14)

**Functional**

- `GET /api/v1/funds/overlap` gives, for two to five funds, the overlap of each pair with all common shares and their weights, the weight in common in each fund, sector overlap, concentration, and every share that at least two funds hold.
- `GET /api/v1/funds/{schemeCode}/holdings/changes` gives what differs between two dated portfolios: securities, asset types and sectors. It is never described as trades.
- An operator can record a new ISIN, a merger or a delisting. Both answers then follow the security. **No source is approved, so the table is empty.**

**Technical**

- `overlap`: `OverlapCalculator` calculates, `OverlapService` collects, and `PortfolioOverlaps` is the interface that the comparison uses, so both pages show one figure. The module may now use `marketdata` and `sourcing`.
- `holdings`: `PortfolioChanges` calculates without a database. `PortfolioFigures` moved here from `comparison`, because overlap needs it too.
- `marketdata`: `SecurityHistory` reads events of sources with display and calculation rights. `SecurityEvents` follows an ISIN up to a day and stops at a loop.
- Migration `V9__security_events.sql`: one new table. Method version `PORT-2` instead of `PORT-1`, also in the answer of the comparison, whose figures are unchanged without recorded events.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `mvn -B verify` ran 532 tests, and all passed. 39 are new, with hand-calculated cases. In the first run one new test failed, because it expected another order of two shares with equal weight. The test was corrected.

The packaged application was run on a temporary database with three invented funds and up to 34 lines each. Overlap and comparison gave the same 33.9433%. The first answers took 0.23 and 0.07 seconds. This is not a load test.

**Decisions**

- Events are applied for each pair up to the later of its two portfolio dates. A third fund therefore never changes the figure of a pair.
- Two ISINs with the same company code are only named as possibly the same. Joining them would be a guess.
- Demergers are not followed, because one weight would have to be divided in a way that no file states.
- A difference below 0.01 points counts as the same weight, because files round to two decimals.

**Limits and follow-up**

- Quantities are not adjusted for splits and bonus issues.
- Splits have to be entered twice, here and in `corporate_action`, because the estimate needs other fields.

**Credentials:** none needed.

### 2026-12-26: Sector and risk analytics (Module 15)

**Functional**

- `GET /api/v1/funds/{schemeCode}/sectors` gives sector weights, concentration and the change since the portfolio before. `GET /api/v1/funds/sectors` puts two to five funds side by side.
- `GET /api/v1/funds/{schemeCode}/risk-metrics`, `/risk-metrics/drawdown` and `GET /api/v1/funds/risk-metrics` give the seven metrics for 1, 3 and 5 years, or the reason why there is no value.
- The contributions of an estimate are also added up by sector (`industries`).
- The comparison has standard deviation and maximum drawdown.
- **Sharpe, Sortino, alpha, beta and tracking error have no value for any fund,** because no source for index levels or a risk-free rate is approved.

**Technical**

- `risk`: `RiskMath` and `Falls` hold the formulas, `RiskCalculator` picks weeks, checks gaps and gives reasons, all without a database. `RiskService` collects the series. `RiskWarning` names what is not like-for-like.
- `sector`: `SectorProfile` and `SectorService`. Weights and changes come from `holdings`, so they equal the other pages.
- `inav`: `IndustryContributions`. It stays here because it must add up to the estimate.
- `marketdata`: `ReferenceSeries` reads index levels and rates only from sources with display and calculation rights.
- Migration `V10__sector_and_risk_inputs.sql`: `estimate_holding.industry` and three empty tables.

**Contract changes:** the comparison has the new field `RISK`, `riskMethodologyVersion` and `funds[].risk`. In `unsupportedFields`, `RISK_METRICS` (`NOT_BUILT`) was replaced by `BENCHMARK_RISK` and `RISK_ADJUSTED_RETURN`. The contributions have `industriesComplete` and `industries`.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `mvn -B test` ran 579 tests, and all passed, 47 more than in Module 14. Expected values were calculated by hand, or with a separate Python script for the long series. That script showed one wrong expected value for Sortino in a test, which was corrected.

The packaged application was run on a temporary database with two invented funds and 3.5 years of NAVs. A separate Python script gave the same standard deviations (9.6169% and 9.6136%) and maximum drawdown (-7.1762%). The first answers took 0.04 to 0.15 seconds. This is not a load test.

**Decisions**

- Weekly returns, 90% of them required, and three years for Sharpe, Sortino and alpha. Reasons are in `docs/FINANCIAL_CALCULATIONS.md`, `RISK-1`.
- Metrics are calculated on request and not stored, like returns.

**Limits and follow-up**

- No importer for index levels and rates, because no source or format is chosen.
- The method has not been reviewed by a finance professional, and has run on invented data only.

**Credentials:** none needed.

## 2026-12-26: Module 16, market overview

**Functional**

- `GET /api/v1/market/overview` gives the session, the estimates of all funds, median returns by category, index levels, the age of all data and notices about it in one answer.
- `GET /api/v1/market/movers` gives the largest estimated rises and falls of one category.
- **There is no index level,** because no source is approved. Today every part except the session gives a reason instead of figures.

**Technical**

- `marketoverview`: `MarketOverviewReader` collects one database snapshot (repeatable read) from the public APIs of the other modules. `Breadth`, `CategoryReturns`, `IndexLevel` and `MarketSession` are plain calculations. `SharedResult` keeps the answer for 30 seconds and lets only one thread calculate it.
- `inav`: `MarketEstimates` gives all funds at the price time of the newest finished run. `SectorMovements` adds up sectors. `EstimateAccess` holds the rules on rights, release and age that `IndicativeNavService` had, so single estimates and the overview cannot differ.
- `officialnav`: `ExpectedNavDate` came out of `OfficialNavService`, for the same reason. `shared` has an exact `Median`.
- `fund`, `holdings`, `calendar` and `marketdata` have small additions to their public interfaces.
- Migration `V11__estimates_by_day.sql`: two indexes.
- Setting `fundpulse.market-overview.keep-for`, 30 seconds.

**Contract changes:** two new public endpoints. Nothing existing has changed.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `mvn -B test` ran 614 tests, and all passed, 35 more than in Module 15. Before that, `SharedResult` returned an old answer when the clock was set back, which the new tests found. It was corrected. One new test expected the wrong NAV date.

The packaged application was run on a temporary database with 64 invented funds, 8 years of NAVs and 75 price times. A new answer took 0.1 to 0.2 seconds and a kept one about 0.01. The first one after filling the empty database took 1.5. This is not a load test, and a real fund list is many times larger.

**Decisions**

- One answer instead of one endpoint for each panel: fewer requests, and all panels show the same moment.
- The answer is kept in memory. Redis would only help with several instances, and there is no measured need.
- Every fund counts the same in medians and sectors, because no source of fund sizes is approved.

**Limits and follow-up**

- A withdrawn right or release takes effect on the overview after up to 60 seconds, 30 longer than elsewhere.
- One fund whose NAV is up to 5 days behind moves the end date of all category returns back. With a real fund list this will happen often, and the rule should then be looked at again.

**Credentials:** none needed.

## 2026-12-26: Module 17, iNAV reconciliation and accuracy

**Functional**

- Stored estimates are compared with the official NAV of the same plan and day. Each day has an error, or the reason why it was left out.
- A second estimate of each finished day uses the official closing prices, to separate the error of the method from that of the time of the prices.
- Three public endpoints: over all funds, by fund, and every day of one plan. Two operator endpoints: compare now, and see the results before the release.
- No figure over several days with fewer than 20 trading days.

**Technical**

- `reconciliation`: `Reconciler`, `NavComparison` and `AccuracyStatistics` are plain calculations, method `ACC-1`. `ReconciliationService` runs the job with a lease, `AccuracyReader` checks rights, category and release on every request.
- `inav`: `FinishedEstimates` gives the last estimate of a day, `ClosingEstimateJob` calculates the ones from official closes.
- `marketdata` (`EstimatePrices.readCloses`) and `fund` (`SchemePlans.growthPlans`) have additions to their public interfaces.
- Migration `V12__inav_accuracy.sql`: `closing_estimate`, `reconciliation_run`, `accuracy_result`.
- Setting `fundpulse.reconciliation.enabled`. The scheduler has 6 threads instead of 4.
- Security: `/api/v1/estimation-accuracy/**` is public for `GET`. The operator addresses need the token.
- Tests use at most 5 database connections for each application context. With one more test class, 11 contexts of 10 reached the 100 that PostgreSQL accepts.

**Contract changes:** new endpoints only. Nothing existing has changed.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): `mvn test` ran 643 tests and all passed, 29 more than in Module 16. On the way, 5 tests failed because the new public address was missing from the security rules, and 4 because of the connection limit above.

The packaged application was run on a temporary database with two invented funds and 73 days of invented NAVs and estimates. The first run stored 136 comparisons for the last estimate of the day and took about 2 seconds. A second run stored nothing. For one fund, all 69 errors and the median, mean, 95th percentile and largest error were worked out again by a separate script from the values in the answer, and they matched.

**Decisions:** listed with their reasons in `docs/FINANCIAL_CALCULATIONS.md`, `ACC-1`. The main ones are the very last estimate without a fallback, prices from the last 15 minutes of trading, 20 days as the minimum, and revisions instead of overwriting.

**Limits and follow-up**

- Invented data only, so nothing is known about the real accuracy. No finance professional has reviewed the method.
- The trading calendar starts on 7 December 2026. Earlier days cannot be compared.
- The benchmark baseline is missing, because index levels are not licensed.
- Statistics are worked out on request. That has not been measured with a real number of funds.

**Credentials:** none needed. The operator endpoints use the existing `FUNDPULSE_ADMIN_TOKEN`.

## 2026-12-26: Module 18, admin operations and data quality

**Functional**

- People sign in to `/api/v1/admin` with an account, a password and a one-time code. `VIEWER` reads, `OPERATOR` also changes. There is no sign-up.
- New addresses for the overview, metrics, jobs, runs, rejected data, sources, rights and the audit log. The older operator addresses also accept a sign-in now.
- Official NAVs can be paused like prices. Operators can start both estimate jobs and read a stored portfolio file again.
- Everything an operator changes is in an audit log that can only be added to.

**Technical**

- `admin`: `SignInService`, `OneTimeCode` (RFC 6238) and `CodeSecrets` (AES-256-GCM) for the sign-in, `AccountCommand` for accounts in the profile `admin-account`, `JobOverview`, `JobOperations`, `OperationsOverview` and `OperationalMetrics` for the pages, `AuditLog` for the entries.
- `AdminSecurityConfiguration` has one filter chain for the token, without a session, and one for people, with a session and CSRF protection. The token cannot sign in or record rights.
- `shared.api.JobHistory` and `@ScheduledJob`: each module reports its own runs and names its schedules. A test fails when a scheduled method has no name.
- Monitors in `officialnav`, `holdings` and `inav`, `OfficialNavControl`, `RejectedData` and `ProviderSettings` in `ingestion`, `ProviderRegistry` in `sourcing`.
- Migration `V13__admin_operations.sql`: `admin_account`, `admin_audit_entry`, `estimate_run.started_by` and two indexes.
- Settings: `FUNDPULSE_ADMIN_CODE_KEY`, and `fundpulse.admin.require-code`, `secure-cookies` and `session-length`. No new dependency.

**Contract changes**

- Without a sign-in or token, admin addresses answer 401 `SIGN_IN_REQUIRED` instead of 403. A change without a CSRF token, and a wrong token, still answer 403.
- With the token, an unknown admin address answers 404 instead of 403.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): the full suite ran 695 tests, of which 1 failed, because the new test class left runs in the shared test database. After the fix that class and `AdminIntegrationTest` passed. One more test was added later, with the rounding of the next check, and passed. That makes 696, 53 more than in Module 17. The full suite was not repeated after these two changes.

The tests found one real fault: counting a wrong sign-in failed in the database, so an account would not have been locked. It is fixed.

The packaged application was run on a temporary database, with accounts made by the command. Signing in, a refusal, starting, pausing, signing out and disabling an account during its session worked. None of the passwords, tokens and keys that were used is in the logs.

**Decisions**

- Accounts are kept in the application and not with an identity provider, because none is chosen. Sessions are kept on the server, so they can be ended at once.
- Every refused sign-in has the same answer. The reason is only in the audit log.
- The source and its credentials stay in the environment. An admin page that could change them would have to store them.
- Recording rights needs a person and an address of the evidence, because it can open real data to visitors.
- A failed start does not print a mistyped token or key, which the earlier check did.

**Limits and follow-up**

- Missing fund names, ISINs, holidays, corporate actions and the release of estimates are still entered with SQL, which the audit log does not see.
- Estimates from closing prices keep no list of runs.
- Application figures and the next check belong to one instance.
- The PowerShell commands in `docs/OPERATIONS.md` were not run, because there was no PowerShell on the machine used.

**Credentials:** `FUNDPULSE_ADMIN_CODE_KEY` and the values of the account command, see `credentials.md`.

## 2026-12-26: Module 19, defects found in the quality review

**Functional**

- The accuracy pages no longer slow down or block the site when many people open them.
- The mark for a NAV change above 20% is right again after a correction or a late NAV. NAVs and returns were not wrong, only the warning.
- Malformed text answers 400, and a database that restarts answers 503. Both gave 500 before.

**Technical**

- `AccuracyService` keeps the figures over all funds for 30 seconds for each query (`fundpulse.accuracy.keep-for`). Only approved categories and known methods get an entry, so visitors cannot fill the memory. Operators always get new figures.
- `SharedResult` moved from `marketoverview` to `shared.api`, because two modules use it now. A request that arrives at the moment a calculation ends no longer repeats it.
- `AccuracyRepository.current` picks one plan per fund in SQL.
- `OfficialNavRepository.markNextAgain` runs in the transaction that stores a correction.
- `ApiExceptionHandler` separates a lost connection, text the database cannot store, and real faults.
- Migration `V14__large_change_after_corrections.sql` repairs stored marks once. It took about 3.5 s for 2.1 million NAVs. No new table, index, dependency or environment variable.

**Contract changes:** only the status codes above, and accuracy figures that can be 30 seconds older.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): 696 passed before the changes, 708 passed on the final code. Twelve tests are new. A run in between had 1 failure, which was the fault in `SharedResult`. Commands, measurements and all findings are in `docs/TESTING_STRATEGY.md`.

**Decisions**

- The accuracy figures are shared in the memory of the application. Redis is not needed for this.
- Limits per visitor stay in Nginx, as designed, and were not added to the application.

**Limits and follow-up:** the open findings in `docs/TESTING_STRATEGY.md`. The Java libraries could not be checked for known vulnerabilities.

**Credentials:** none needed.

## 2026-12-26: Module 20, packaging for a server

**Functional:** no change of behaviour.

**Technical**

- `backend/Dockerfile` builds the package and runs it as a user without rights, on a read-only file system. Tests are not part of the image.
- `deploy/compose.yaml` passes the settings. `prod` and `staging` need no new Spring settings.
- Nginx stands in front of the application: limits for each visitor, the allow-list for admin addresses, and one answer for 10 seconds for the search and the lists over several funds. It answers 429 and 503 in the format of the application.
- No Java code, migration or dependency changed.

**Checks run:** the package was built in the image and used with PostgreSQL 17 in a container and in an encrypted, separate one. The applications of Modules 17 and 18 started on the schema `V14`. The Java libraries have no known vulnerability (112 packages, Trivy and OSV). The first run on GitHub had 1 failure in 708 tests: `StockPriceOperationsIntegrationTest` counted a row that `SyntheticPricesIntegrationTest` had left, because the classes ran in another order there. Both now clean up before and after each test, and all 708 tests passed twice in shuffled order.

**Limits:** the application still owns its tables, and one instance is assumed.

**Credentials:** see `deploy/.env.example` and `credentials.md`.

## 2026-12-27: Start on Windows in India

**Functional:** the backend starts on Charvit's Windows computer with the commands of the README. Before, Maven could not download anything behind Avast, and PostgreSQL refused every connection. No API or page changed.

**Technical**

- `mvnw.cmd` sets `MAVEN_OPTS` to the certificates that Windows trusts, unless it is set already. Certificates are still checked. The line must be kept when the wrapper is upgraded.
- `FundPulseApplication` works in UTC. The driver sends the zone of the computer to PostgreSQL, and Windows in India calls it `Asia/Calcutta`, which the image `postgres:17` does not know. Market times already named their zone, `Asia/Kolkata`.
- `pom.xml` runs the tests in UTC too. `-DargLine` still replaces it.
- `NsePricesIntegrationTest` cleans up after each test.

**Contract changes:** none. The local log now shows UTC.

**Tests run** (Windows 11, Java 21, Testcontainers with PostgreSQL 17): the first full run had 1 failure and 1 error in 709 tests, both from the rows that `NsePricesIntegrationTest` left. After the correction all 709 passed. `TimeZoneTest` is new. By hand: `mvnw.cmd validate` with an empty download folder worked, and failed without the setting. The backend started with the README command.

**Decisions:** UTC and not `Asia/Kolkata`, so that every computer behaves like the server. The certificate setting is in `mvnw.cmd`, because `.mvn/jvm.config` would also apply to Linux, where it does not exist.

**Credentials:** none needed.

## 2026-12-27: Fund list, NAVs and portfolios from BharatStock, for the own computer

**Functional**

- With a free BharatStock key, FundPulse fills the fund list, about a year of NAVs and the latest portfolio of up to 10 funds. This works only on your own computer, because the free plan does not allow showing the data to others.
- `staging` and `prod` refuse to start with this source, and hide its data if it gets there.
- Stock prices stay simulated. No source was found that allows delayed prices on a public site without a licence, see `docs/DATA_SOURCES.md`.

**Technical**

- `V15__fund_data_for_private_use.sql`: `data_provider.private_use_only`, the provider `BHARATSTOCK`, and `disclosure_source` with one row for each fund house instead of each source.
- `fund.api.FundWriter` is the first importer of funds. It never overwrites a fund or scheme code of another source.
- `ingestion.source.FundDataSource` with the adapter `ingestion.adapter.bharatstock`, the job `FUND_DATA` and its schedule. NAVs and portfolios go through the existing checks and revisions.
- `holdings.api.HoldingsWriter.connect` links a fund house with a source. Without `FUNDPULSE_NAV_PROVIDER`, the state of NAVs in the admin overview is that of this source.
- The scheduler has 7 threads instead of 6.

**API contract:** the admin endpoints know the job `FUND_DATA`. Public endpoints did not change.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): 732 passed. In an earlier run one new test failed, because it looked for a wrong field name.

**Decisions**

- Requests are saved instead of repeated: nothing is asked for that is stored or not due yet, and a failed request waits for the next run.
- Only funds with exactly the configured name are taken. The message names similar ones.
- Only Growth plans, because each plan costs a request a day.
- The end-of-day prices of BharatStock are not used, because they do not change during the day.

**Risks and limits**

- **No real request has been made.** The adapter follows the published reference and was tested on invented data.
- Zeros at the end of a NAV are lost, because the API sends numbers.
- With 10 funds, the first load takes two days, and late NAVs can use up the daily limit. Five funds are the default.
- Estimates of these funds stay off: real prices, corporate actions and an approved category are still missing.

**Credentials:** `FUNDPULSE_BHARATSTOCK_API_KEY`, a placeholder in `.env.example` and `credentials.md`.

## 2026-12-27: Stock prices from Upstox and unverified estimates, for the own computer

**Functional**

- With a free, read-only Upstox token, FundPulse reads real prices, daily prices and corporate actions of the shares that the stored funds hold. Together with BharatStock this gives real estimates on your own computer, without any SQL.
- With the profile `local`, estimates from real data are shown before their accuracy was checked, marked as unverified.
- `staging` and `prod` refuse to start with Upstox or with unverified estimates. The accuracy release is unchanged there.

**Technical**

- `V16__upstox_prices.sql`: the provider `UPSTOX`, for private use only, and the kind `UNREADABLE` of a corporate action.
- `ingestion.adapter.upstox`. `PriceSource.open` gets the shares that funds hold, `PriceSession.corporateActions` is new, and `PriceJobRunner` stores them once a day. If they cannot be read, prices are still stored, but estimates are withheld.
- `inav.domain.EstimateRelease` decides which estimates may be shown, with `fundpulse.indicative-nav.show-unverified`.
- Real prices follow market hours in every profile. The daily price job also runs 90 seconds after a start.

**API contract:** `meta.disclaimerCode` can be `INAV_UNVERIFIED` for estimates and the market overview.

**Tests run** (PostgreSQL 17 through Testcontainers, Linux): 753 of 754 passed in the full run. The other one, a check of the list of scheduled jobs, passed after a correction, together with the related tests. The full run was not repeated.

**Decisions**

- Charvit approved Upstox as an exception to the rule against broker integrations: prices only, never an account, holdings or orders.
- Corporate actions of Upstox count as complete for the last 90 days, although Upstox does not promise it. This is acceptable for a private, unverified estimate only.

**Risks and limits**

- **No real request has been made.** The adapter follows the documentation and was tested on invented data.
- Nothing is known about the accuracy. Funds with more than 5% in foreign shares stay without an estimate.

**Credentials:** `FUNDPULSE_UPSTOX_TOKEN`, a placeholder in `.env.example` and `credentials.md`.

## 2026-12-28: Start with BharatStock without saving the key

**Functional:** `backend/start-with-bharatstock.ps1` starts the database and the backend on Windows and asks for the BharatStock key with hidden input. The application itself did not change.

**Technical:** the key is passed as an environment variable to the backend only and is removed from the window when it ends. The former instruction put it into a command, which PowerShell saves in its history file.

**Checks run:** the database and the backend of this version started on Windows without a key, and the script reached its question for the key.

**Limits:** the key has to be entered at each start.

**Credentials:** `FUNDPULSE_BHARATSTOCK_API_KEY`, already in `credentials.md` and `backend/.env.example`.

## 2026-12-28: Remember the BharatStock key

**Functional:** `start-with-bharatstock.ps1` asks for the key only the first time, as Charvit asked. `-NewKey` replaces it and `-ForgetKey` deletes it. This replaces the limit in the entry before.

**Technical:** Windows encrypts the key for the account on this computer (DPAPI). The file is `.fundpulse\bharatstock-key.txt` in the user folder, outside the repository.

**Checks run:** saving and reading back an invented value gave the same value, and the file did not contain it in plain text.

**Limits:** programs that run under the same Windows account can decrypt the file.

**Credentials:** no new one.

## 2026-12-28: Shorter admin password on your own computer

**Functional:** in the `local` profile a new admin password needs 8 characters instead of 14, as Charvit asked. `staging` and `prod` still need 14.

**Technical:** the setting `fundpulse.admin.shortest-password` replaces a fixed number. It cannot be less than 8. Longer passwords stay allowed, up to 72 bytes.

**Tests run** (Windows): `AdminSettingsTest` and `AdminIntegrationTest`, all passed.

**Credentials:** no new one.

## 2026-12-28: First real data from BharatStock

**Functional:** the backend reaches BharatStock from Charvit's computer, and real funds, NAVs and portfolios are stored. Real answers differ from the documentation in three points, which are corrected:

- Some fund houses have the group "Equity Schemes" instead of "Equity Scheme". That split a category into two and left the fund out of the estimates.
- Some have the option "Growth Option" instead of "Growth". All plans were followed then, which cost extra requests.
- The list of funds adds a former name, such as "(erstwhile Bluechip Fund)". The default list has the full name now, and the portfolio is looked for without the former name too.

**Technical:** `pom.xml` lets `spring-boot:run` on Windows trust the certificates of Windows, as `mvnw.cmd` does for downloads. Behind Avast, Java refused every connection of the application before. Changed are `CategoryText`, `BharatStockSource` and `application.yml`. No migration. On Charvit's computer, the category that was stored twice was merged by hand.

**Tests run** (Windows): 756 passed. A run before had 1 failure, in `HoldingsIntegrationTest`: it made the same workbook twice, and a workbook contains its time. It is made once now.

**Checked by hand:** the NAVs of four plans for 2026-12-24 are the same at api.mfapi.in.

**Limits:** plans that were stored before the correction stay stored and cost one request a day each. No estimate is made, because the prices are simulated and belong to invented companies.

**Credentials:** no new one.
