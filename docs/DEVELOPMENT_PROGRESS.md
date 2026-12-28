# FundPulse: Development Progress

Entries are appended in date order.

## 2026-12-24: Module 1, Product requirements and technical architecture

**Status:** Complete. Charvit's instruction on 2026-12-24, in reply to the approval request: "Do not wait for any approval from now onwards and fetch live stock data from NSE even if the data is delayed that should be fine".

**Goal and scope:** Planning only. No application code, project setup, dependency or database was created.

**Dependencies:** Module 0 discovery and `INSTRUCTIONS.md`.

**Files created**

- `docs/PRODUCT_REQUIREMENTS.md`
- `docs/SYSTEM_ARCHITECTURE.md`
- `docs/DEVELOPMENT_PROGRESS.md`

**File changed:** `README.md`, to link the documents.

The `docs/` location is part of the proposal. Charvit decided on 2026-12-24 to keep the repository public, so no licensed market data, secrets or private details may be committed.

**Main decisions proposed**

- Modular monolith with PostgreSQL only, and polling instead of push updates.
- Build on synthetic data. Real sources are switched on through launch gates A to E.
- The live price-based estimate is the core and is built first (Charvit's clarification, 2026-12-24).
- Percentage movement works without an official NAV. Rupee values need one.
- A 5-minute refresh. It starts with delayed prices.
- One portfolio estimate per scheme, applied to each plan's official NAV.
- "Indicative NAV Tracker" instead of "Live NAV Tracker" until a feed that justifies "live" is licensed.
- TypeScript 6.0.x until the lint tools support version 7.

**Checks run**

- All 5 Mermaid diagrams in the architecture rendered without errors.
- The module dependency table was checked by script: 17 modules, no cycles.
- The iNAV worked example and storage estimate were recalculated by script.
- No application tests exist or were run.

**Known issues and limits**

- Data rights are unresolved for AMFI, AMC files, prices and benchmarks (Q-1, Q-5, Q-6, Q-10).
- Portfolio disclosure deadlines in the 2026 SEBI rules are not confirmed (Q-4).
- Some SEBI circulars were read through secondary sources, marked in the documents.
- Legal review has not taken place.

**Credentials:** None required.

**Change logs:** `backend_details.md` and `frontend_details.md` need no entry, because neither side changed.

**Completion**

- [x] Requirements document
- [x] Architecture document
- [x] Go-ahead from Charvit (no line-by-line review recorded)

**Next module:** Project setup. Not started.

## 2026-12-24: Stock price ingestion

**Status:** Complete with simulated prices. Real NSE prices are blocked until there is a subscription.

**Request:** Charvit asked to fetch stock data from NSE, delayed if necessary, without waiting for approvals.

**Finding:** NSE's website terms prohibit automated collection, so the permitted route is NSE's paid feed. Buying it needs Charvit's decision.

**Scope:** Backend project, price tables, simulated and NSE sources, scheduled fetching and a read-only API. Not included: iNAV calculation, frontend and admin pages.

**Files:** `backend/` application, `compose.yaml`, and `docs/DATA_SOURCES.md`, `API_DOCUMENTATION.md` and `DATABASE_SCHEMA.md`. `README.md` and `SYSTEM_ARCHITECTURE.md` were updated.

**Commands run:** `mvn test`, `mvn test -Dtest='Nse*'`, `mvn -DskipTests package`, then the packaged application with the `local` profile.

**Results, decisions and known issues:** in `backend/backend_details.md`.

**Credentials:** `credentials.md` (not in Git) and `backend/.env.example` describe the NSE and database settings.

**Completion**

- [x] Backend project and database
- [x] Simulated prices, end to end
- [x] NSE adapter, tested against a local SFTP server with invented files
- [ ] Connection to NSE: blocked, needs a subscription
- [ ] Tests on PostgreSQL 17 through Docker: not run

**Next module:** Fund holdings and the iNAV calculation on simulated data. Not started.

## 2026-12-24: Module 3, UX, navigation and design system

**Status:** Design complete and ready for Charvit's review. The module asks for approval before coding, so no frontend code was started.

**Goal and scope:** Design of all public pages, navigation, states and visual system. Not included: API, backend, frontend code, admin screens, logo and legal text.

**Dependencies:** `PRODUCT_REQUIREMENTS.md` and `SYSTEM_ARCHITECTURE.md` from Module 1. No Module 2 prompt has been submitted. This module does not depend on it.

**Files created**

- `docs/UI_UX_SPECIFICATION.md`
- `docs/design/mockups.html`, a static design reference with invented data, and 6 images made from it

**Files changed:** `README.md`, `frontend/frontend_details.md` and this file.

**Main decisions** (all are in section 15 of the specification)

- "Indicative NAV Tracker" is used instead of "Live NAV Tracker", following accepted decision A-3.
- Estimates have their own colour, dashed border, `est.` suffix and 2 decimals. Official NAV has none of these.
- Once a day's official NAV is published, that day's estimate becomes a comparison line.
- The contribution list shows the part assumed for stocks without a price, so that it adds up.
- No winner highlighting, scores or saved fund lists.

**Checks run**

- Contrast of 27 colour pairs calculated by script. All meet WCAG AA for their use.
- Fund series colours checked by script for colour blindness: no failures, but 4 of 5 need direct labels or a table. The gain and loss pair is borderline, so signs and arrows are required.
- Mockups rendered in Chromium at 1440 px and 360 px and inspected. A script found no overflowing panels or cells.
- No application tests were run, because no application code changed.

**Known limits:** no user testing. Section 14 of the specification lists data the API does not provide yet.

**Credentials:** None required.

**Completion**

- [x] Specification covering all 14 requested items
- [x] Mockups of the dashboard, tracker, fund estimate, overlap, phone layouts and states
- [ ] Charvit's approval

**Next module:** Frontend project setup, once its prompt is submitted. Not started.

## 2026-12-25: Module 3, revision 2 of the design

**Status:** Ready for Charvit's review. No frontend code was started.

**Request:** Charvit: "design should be looks impressive not just regular design", and "no reference just do design on yourself but should be attractive".

**What changed**

- Estimates now sit on a solid blue field, and published data on white. Blue is used for nothing else apart from the logo.
- New signature graphics: a bar for every fund on the dashboard, a holdings map, contribution steps, and bands joining shared stocks.
- Very large figures and headlines in Archivo, replacing IBM Plex Sans. Full-width blocks replace bordered cards.
- Header menus replace the sidebar, so charts get the full width. The same 11 pages remain.
- Page scope, data rules, states and wording are unchanged.

**Files changed:** `docs/UI_UX_SPECIFICATION.md`, `docs/design/` (all mockups), `frontend/frontend_details.md` and this file. `mockups.html` is now a clickable, responsive preview with invented data. It is a design reference, not application code.

**Checks run**

- Contrast of 24 colour pairs calculated by script. All meet WCAG AA for their use.
- Colour-blindness check: the fund series passed, with yellow needing labels. Gain and loss are borderline on white and on blue, so signs, arrows and direction are required.
- The preview was rendered in Chromium at 1440, 820, 390 and 360 px, with no script errors and no sideways scrolling. At 360 px, the text of three small holdings tiles is slightly cut off. The specification handles this by combining small tiles.
- No application tests were run, because no application code changed.

**Credentials:** None required.

**Completion**

- [x] Redesign and specification
- [ ] Charvit's approval

**Next module:** Frontend project setup, once its prompt is submitted. Not started.

## 2026-12-25: Module 3, revision 3, matching light and dark themes

**Status:** Complete. Charvit approved the design on 2026-12-25 ("looks good"). No frontend code was started.

**Request:** Charvit rejected the blue design ("it should be good colours and should be looks good to watch"), asked for a more elegant look with light animations, liked the dark and the green looks from three that were shown, and then asked for one light and one dark theme with matching colours.

**What changed**

- One green and gold colour family with a light and a dark theme. Layout, fonts, animations and the estimate card are identical in both.
- Theme switch in the header. The first visit follows the device setting.
- Light animations: cards fade in, chart lines draw, bars grow, and the latest estimate point pulses. All are off for people who ask for reduced motion.
- Source Serif 4 and Figtree replace Archivo. Rounded cards replace full-width blocks.
- The dashboard shows the median fund's day and an up/down gauge instead of a bar per fund. The fund page shows a sector ring and a contribution list instead of the holdings map.
- All 11 pages, 4 fund tabs and the data states are drawn. The fund Overview tab, AMC pages and reference pages are only described.
- Page scope, data rules, states and wording are unchanged.

**Files changed:** `docs/UI_UX_SPECIFICATION.md`, `docs/design/` (all mockups), `frontend/frontend_details.md` and this file.

**Checks run**

- Text contrast of the 16 screens measured in Chromium in both themes at 1440 px. No text was below WCAG AA.
- Colour-blindness check by script: compared-fund, sector and dark gain/loss colours passed. Light gain and loss are borderline, so signs and direction are required.
- The 16 screens rendered in both themes at 1440, 820, 390 and 360 px: no script errors and no page-wide sideways scrolling.
- Search, sorting, menus, overlap pairs, theme switch, remembered theme, device setting and reduced motion were exercised by script and worked.
- No application tests exist or were run.

**Known limits:** all data in the mockups is invented. No users have tested the design. Real accessibility testing needs the built interface.

**Next:** no module is started. Frontend setup would follow when Charvit submits its prompt.

## 2026-12-25: Module 4, Frontend foundation

**Status:** Complete.

**Goal and scope:** The React application, theme, navigation, shared components, error and empty states, and test setup. Not included: fund features, charts, authentication and anything personal.

**Dependencies:** the approved design (Module 3, revision 3) and the existing price status endpoint. No Module 2 prompt was submitted, and this module does not depend on one.

**Files:** the application in `frontend/`. `README.md`, `docs/SYSTEM_ARCHITECTURE.md` (one version note), `docs/UI_UX_SPECIFICATION.md` (status line) and `frontend/frontend_details.md` were updated. The backend did not change.

**Main decisions**

- Header menus, not a sidebar, following approved decision UX-3.
- Pages without data say "This page is not built yet". No example figures appear outside `/design-system`.
- The header uses the real price status instead of a mock.

**Checks run on 2026-12-25** (Node 22.24, Linux)

- `npm run check`: formatting, lint and types clean, 71 of 71 unit and component tests passed, production build succeeded (122 kB of script, compressed).
- `npm run e2e`: 30 of 30 browser tests passed in Chromium. They include automated WCAG 2.2 AA checks of 4 pages in both themes at 360 and 1440 px, and a check for sideways overflow at 6 widths from 320 to 1440 px.
- Started with the real backend on simulated prices: the header showed the demo label, session, price time and delay from the API.
- Not run on Windows or Node 24.

Structure, decisions and limits are in `frontend/frontend_details.md`.

**Credentials:** None required.

**Completion**

- [x] Project setup, environment settings, linting, formatting and tests
- [x] Theme, shell, navigation and responsive layout
- [x] Buttons, inputs, table, cards, badges, tooltip, skeletons, error and empty states
- [x] Documentation
- [ ] Real screen reader, Firefox and Safari: not tested

**Next module:** the next backend step on record is fund holdings and the iNAV calculation on simulated data, which the first real pages need. Not started.

## 2026-12-25: Module 5, Backend foundation

**Status:** Complete.

**Goal and scope:** The Spring Boot base that all modules share. Not included: business logic, new tables, new public endpoints, admin login and anything personal.

**Dependencies:** the approved architecture and the stock price backend of 2026-12-24, which was kept.

**Files:** `backend/pom.xml`, configuration files, `shared`, `sourcing`, one `package-info.java` for each module, and tests. `README.md`, `docs/API_DOCUMENTATION.md`, `docs/SYSTEM_ARCHITECTURE.md`, `backend/.env.example` and `backend/backend_details.md` were updated. The frontend did not change and needs no change.

**Commands run:** `./mvnw -B verify`, `docker compose up -d --wait`, and the packaged application with the `local`, `staging` and `prod` profiles.

**Results:** 61 of 61 tests passed on PostgreSQL 17 in Docker. Details, decisions and limits are in `backend/backend_details.md`.

**Credentials:** None new.

**Completion**

- [x] Java, Spring Boot, Maven, profiles, PostgreSQL, Flyway, JPA and validation
- [x] Standard responses and errors, logging, health and OpenAPI
- [x] Package structure for all 17 modules, with checked boundaries
- [x] Tests with Docker, including the check left open on 2026-12-24
- [x] Documentation
- [ ] Windows and a successful `prod` start: not tested

**Next module:** fund holdings and the iNAV calculation on simulated data are still the next step on record. Not started.

## 2026-12-26: Module 6, Database schema and fund/AMC master

**Status:** Complete. No real funds are loaded, because no source permits it yet.

**Goal and scope:** Tables, public API and explorer page for AMCs, categories, schemes, plans and options, with benchmark and status. Not included: NAV, holdings, iNAV, an importer, fund and AMC pages, and anything personal.

**Dependencies:** Modules 4 and 5. There is no separately approved ERD, because no Module 2 prompt was submitted. The model follows `docs/SYSTEM_ARCHITECTURE.md` section 4.3, which was accepted for development on 2026-12-24. The API contract was not reviewed separately. Charvit's instruction of that day, not to wait for approvals, was taken to cover it.

**Source fields:** confirmed on 2026-12-26 from AMFI's two NAV files. `docs/DATA_SOURCES.md` has the mapping.

**Files:** migration `V2__fund_master.sql`, the `fund` module, small changes in `sourcing` and `shared`, `frontend/src/features/funds`, `Pagination`, routes, tests, and the documents. Both change logs have the details.

**Commands run:** `./mvnw -B verify`, `npm run check`, `npm run e2e`, and the packaged application with the frontend on a temporary database.

**Results:** 105 backend tests, 80 frontend tests and 38 browser tests have passed. Some passed only in a new run after a fix. The change logs say which.

**Decisions**

- Scheme, plan and option are not unique together, because AMFI's files repeat the combination.
- Unknown plan, option and status stay empty.
- The explorer lists all plans at first, which differs from the design.

**Risks and limits:** the explorer stays empty until a fund list is permitted and an importer is built. Only part of AMFI's files was read. Not tested on Windows, in Firefox or Safari, or with a real screen reader.

**Credentials:** None required.

**Completion**

- [x] Migration, entities, repositories, services, validation and public read-only API
- [x] Search, filters, sorting and pages
- [x] Explorer page
- [x] Tests and documentation
- [ ] Real fund data: blocked until AMFI gives written permission or another source is approved

**Next module:** official NAV or fund holdings. Both need the scheme master. Not started.

## 2026-12-26: Module 7, Official NAV ingestion and history

**Status:** Complete. No real NAV is loaded, because AMFI's permission is missing.

**Goal and scope:** Fetch, check, store and show official NAVs. Not included: a fund list importer, backfill of earlier NAVs, charts, returns, estimates, operator login and anything personal.

**Dependencies:** Modules 4 to 6. The data-source decision is AMFI, as recorded in `docs/SYSTEM_ARCHITECTURE.md` section 5.2, with rights still open (Gate A).

**Operator trigger:** the module asks for it "if approved". Charvit's instruction of 2026-12-24, not to wait for approvals, was taken to cover it. It is off until a token is set.

**Files:** migration `V3__official_nav.sql`, the `officialnav`, `ingestion`, `admin`, `fund`, `sourcing` and `shared` modules, `frontend/src/features/official-nav`, `FundPage`, tests, and the documents.

**Commands run:** `./mvnw -B verify`, `npm run check`, `npm run e2e`, and the packaged application with the frontend on a temporary database and an invented NAV file.

**Results:** 184 backend tests, 93 frontend tests and 45 browser tests passed. Details, decisions and limits are in both change logs.

**Manual check without AMFI:** start both parts as in the README, open `/api/v1/funds/100001/nav` for the standard 404, and set `FUNDPULSE_ADMIN_TOKEN` to call the operator endpoint. It answers `NO_PROVIDER`, or `NOT_PERMITTED` with `FUNDPULSE_NAV_PROVIDER=AMFI`.

**Credentials:** `FUNDPULSE_ADMIN_TOKEN`, optional.

**Completion**

- [x] Provider adapter, parsing, validation, scheme mapping and retries
- [x] Idempotent storage with corrections, times and sources
- [x] Operator trigger, public API and fund page
- [x] Tests and documentation
- [ ] Real NAVs: blocked until AMFI gives written permission and a fund list is loaded

**Next module:** fund holdings, which the estimate needs. Not started.

## 2026-12-26: Module 8, Historical performance analytics

**Status:** Complete. No real return is shown, because no real NAV is loaded.

**Goal and scope:** Daily, period, absolute, CAGR and rolling returns from official NAVs, with APIs, charts and tables. Not included: risk metrics, the comparison page, estimates and anything personal.

**Dependencies:** Modules 4 to 7. The prompt refers to an approved financial methodology. None existed for returns, so `docs/FINANCIAL_CALCULATIONS.md` now defines it as `PERF-1`, from requirements PF-1 to PF-7. Charvit's instruction of 2026-12-24, not to wait for approvals, was taken to cover this.

**Files:** migration `V4__large_nav_changes.sql`, the `performance`, `officialnav` and `fund` modules, `frontend/src/features/performance`, `LineChart`, `ChoiceBar`, the fund page, tests, and the documents.

**Commands run:** `./mvnw -B verify`, `npm run check`, `npm run e2e`, and the packaged application with the frontend on a temporary database with invented NAVs.

**Results:** 259 backend tests, 129 frontend tests and 58 browser tests passed, one browser test only after it was corrected. A separate recalculation of 13,218 returns matched the API. Details, decisions and limits are in both change logs.

**Manual check:** start both parts as in the README. http://localhost:5173/performance says that no fund data is available yet. http://localhost:8080/api/v1/funds/100001/performance gives the standard 404. `cd backend`, then `./mvnw test "-Dtest=ReturnMathTest,PeriodReturnTest,RollingReturnsTest"` runs the hand-calculated examples.

**Credentials:** None required.

**Completion**

- [x] Daily, period, absolute, CAGR and rolling returns
- [x] Boundaries, frequency, annualisation and missing data defined and documented
- [x] Hand-calculated tests
- [x] Performance APIs, charts and tables
- [ ] Total return for IDCW options: blocked, no payout data. Stated in the API and on the page
- [ ] Benchmark comparison: blocked, no index licence. Stated in the API and on the page
- [ ] Real returns: blocked until AMFI gives permission and a fund list is loaded

**Next module:** fund holdings, which the estimate needs. Not started.

## 2026-12-26: Module 9, Holdings and disclosure history

**Status:** Complete. No real portfolio is shown, because no fund house has given permission.

**Goal and scope:** Reading published portfolio files, matching their shares with stocks, dated history with revisions, public APIs, and a Holdings section on the fund page. Not included: comparing two portfolios, sector analytics, the page across all funds, estimates, a fund list importer, and anything personal.

**Dependencies:** Modules 4 to 8. The prompt refers to approved holdings research and approved AMC adapters. Neither existed. The research is now in `docs/DATA_SOURCES.md`, and the adapter reads the usual spreadsheet format without belonging to one fund house.

**Files:** migration `V5__portfolio_disclosures.sql`, the `holdings`, `ingestion`, `marketdata`, `fund`, `sourcing` and `admin` modules, `frontend/src/features/holdings`, `FundHoldings`, tests, and the documents.

**Commands run:** `./mvnw -B verify`, `./mvnw -B test -Dtest=HoldingsIntegrationTest`, `./mvnw -B package -DskipTests`, `npm run check`, `npm run e2e`, and the packaged application with the frontend on a temporary database with an invented file.

**Results:** all 338 backend tests, 149 frontend tests and 70 browser tests have passed. Two backend tests and one browser test passed only after a correction. Details, decisions and limits are in both change logs.

**Manual check:** start both parts as in the README. http://localhost:8080/api/v1/funds/100001/holdings gives the standard 404, because no fund is loaded. `cd backend`, then `./mvnw test "-Dtest=MonthlySpreadsheetTest,PortfolioChecksTest,HoldingsIntegrationTest"` runs the whole path from a file to the API. `cd frontend`, then `npx playwright test holdings` opens the section with invented data.

**Credentials:** None new. Uploading uses the existing optional `FUNDPULSE_ADMIN_TOKEN`.

**Completion**

- [x] Adapter for monthly portfolio spreadsheets, tested on invented files
- [x] Disclosure date, source, publication date and original file kept
- [x] Matching by ISIN, with unmatched shares kept and shown
- [x] Quantity, value, weight, asset type, industry and rating where disclosed
- [x] Historical snapshots and revisions
- [x] Public APIs and the Holdings section
- [x] Tests for parsing, mapping, weights, duplicates, missing fields and history
- [ ] Approved fund house: blocked, written permission is needed
- [ ] Check against a real file: blocked for the same reason
- [ ] Standard sectors: blocked, no classification with confirmed terms. The fund house's own industry names are shown

**Next module:** the iNAV estimate, which uses these holdings and the stock prices. Not started.

## 2026-12-26: Module 10, Market data ingestion

**Status:** Complete with simulated prices. Real prices are blocked until a provider is chosen and paid for.

**Goal and scope:** End-of-day prices and history, stock and ISIN mapping, stale prices for single stocks, waiting and reconnecting after failures, health, job history and operator controls. The adapter, 5-minute prices and session times existed since 2026-12-24. Not included: estimates, corporate actions, pages, and anything personal.

**Dependencies:** Modules 5 and 9. The prompt refers to an approved licensed provider decision. **None exists.** Charvit asked for NSE prices and accepts a delay, so NSE's paid delayed feed stays the candidate, and no subscription was bought.

**Files:** migration `V6__market_data_operations.sql`, the `marketdata`, `ingestion`, `calendar`, `admin`, `shared` and `holdings` modules, tests, the new `docs/OPERATIONS.md`, and the other documents.

**Commands run:** `mvn -B verify`, single test classes with `mvn test -Dtest=...`, `mvn package -DskipTests`, and the packaged application on a temporary database.

**Results:** all 383 backend tests have passed, 3 of them only after a correction of the tests. Details, decisions and limits are in `backend/backend_details.md`. The frontend did not change, and its tests were not run.

**Manual check:** set `FUNDPULSE_ADMIN_TOKEN` to 32 or more characters, start the backend as in the README, and follow "Daily check" and "Controls" in `docs/OPERATIONS.md`. `cd backend`, then `./mvnw test "-Dtest=StockPriceOperationsIntegrationTest,NseSnapshotFormatTest,QuotedPriceTest"` runs the main cases.

**Credentials:** None new.

**Completion**

- [x] Provider adapter for prices and end-of-day prices, tested on invented files
- [x] Mapping of symbols, series and ISINs
- [x] Latest and historical prices, with times and source
- [x] Trading calendar with a check that holidays are known
- [x] Stale prices, for the feed and for each stock
- [x] Timeouts, retries, waiting and a gap between requests
- [x] Health, job history and rejected prices
- [x] Operator controls behind the token
- [x] Tests and documentation
- [ ] Real prices: blocked, no provider contract
- [ ] ISINs of real stocks: blocked, no approved source

**Next module:** the iNAV estimate. Not started.

## 2026-12-26: Module 11, Indicative NAV engine for domestic equity funds

**Status:** Complete on invented data. No real fund has an estimate yet, see "Completion".

**Goal and scope:** Estimating today's movement of domestic equity funds from their disclosed holdings and stock prices, with quality limits, storage, a scheduled job, public APIs, a tracker page and a section on the fund page. Not included: debt, hybrid, international and other funds, comparison with official NAVs, a final estimate from closing prices, operator pages, and anything personal.

**Dependencies:** Modules 6, 7, 9 and 10. The prompt refers to an approved methodology. There was only the proposal `EQ-1` in the product requirements, covered by Charvit's go-ahead of 24 December. It is now written out in `docs/FINANCIAL_CALCULATIONS.md`, with the rules decided in this module marked.

**Files:** migration `V7__indicative_nav.sql`, the `inav` module, additions to `marketdata`, `holdings` and `fund`, `frontend/src/features/indicative-nav`, `FundEstimate`, the shared plan list in `frontend/src/features/funds`, tests, and the documents.

**Commands run:** `mvn -B verify`, `mvn -B test -Dtest=...` for single classes, `npm run check`, its parts one by one, `npm run e2e -- --trace off`, `npx playwright test indicative-nav`, and the packaged application with the frontend on a temporary database with invented funds.

**Results:** all 444 backend tests, 167 frontend tests and 92 browser tests have passed. Details, decisions and limits are in both change logs.

**Manual check:** start both parts as in the README and open http://localhost:5173/inav. It says that there is no fund data. `cd backend`, then `./mvnw test "-Dtest=EquityMethodTest,EstimateJobTest,IndicativeNavIntegrationTest"` runs the calculation, failures and the whole path to the API. `cd frontend`, then `npx playwright test indicative-nav` opens the pages with invented data.

**Credentials:** None needed.

**Completion**

- [x] Latest eligible portfolio, prices with checked times, reference NAV and valuation time
- [x] Movement from documented weights and returns, cash and other assets as documented
- [x] Missing, stale and unmatched shares, and coverage
- [x] Estimates stored with times, portfolio date, method version and quality
- [x] No estimate below the limits, and missing prices never count as zero
- [x] Market hours, holidays, and no overlapping runs
- [x] Read-only APIs, and pages with the disclaimer
- [x] Hand-calculated, integration and failure tests
- [x] Limits documented
- [ ] Estimates for real funds: blocked. They need a fund list, portfolios, prices with ISINs, a source for corporate actions, and approved categories
- [ ] Accuracy: not measured. It belongs to the next module, and real estimates stay hidden until then

**Next module:** iNAV reconciliation and accuracy. Not started.

## 2026-12-26: Module 12, Stock contribution analysis

**Status:** Complete on invented data. Real funds have no estimate yet, so they have no contributions either.

**Goal and scope:** Splitting the estimated movement of a supported fund into its shares, with coverage and missing data, a public API, and a chart and tables on the fund page. Not included: contribution by sector, contribution over several days, other fund types, and anything personal.

**Dependencies:** Module 11. The prompt refers to the approved methodology, which is `EQ-1`. Charvit has not commented on its details, and no finance professional has reviewed it. Section 10 of `docs/FINANCIAL_CALCULATIONS.md`, with the tolerance, was written in this module.

**Files:** migration `V8__disclosed_weight.sql`, `Contributions` and changes in the `inav` module, `ContributionSection`, `ContributionList`, `ContributionTable` and `contribution-data.ts` in the frontend, tests, and the documents.

**Commands run:** `mvn -B verify`, `mvn -B test -Dtest=...` for single classes, `npx prettier`, `npx eslint`, `npx tsc -b`, `npx vitest run`, `npm run build`, `npx playwright test --trace off`, and the packaged application with the frontend on a temporary database.

**Results:** all 455 backend tests, 180 frontend tests and 92 browser tests have passed. Details, decisions and limits are in both change logs.

**Manual check:** `cd backend`, then `./mvnw test "-Dtest=ContributionsTest,IndicativeNavIntegrationTest"` runs the calculation and the path to the API. `cd frontend`, then `npx vitest run contributions` and `npx playwright test indicative-nav` run the page with invented data. A normal start shows no contributions, because there is no fund data.

**Credentials:** None needed.

**Completion**

- [x] Return, disclosed weight and contribution of each share
- [x] Largest positive and negative contributors
- [x] Coverage and explanation of missing data
- [x] Chart and tables, with the statement that these are dated estimates
- [x] Public read-only API
- [x] Total checked against the estimate within a documented tolerance
- [x] Hand-calculated, edge-case and UI tests
- [x] Methodology and API documents
- [ ] Contributions of real funds: blocked by the same missing data as the estimates

**Next module:** iNAV reconciliation and accuracy. Not started.

## 2026-12-26: Module 13, Fund comparison

**Status:** Complete on invented data. No real fund can be compared yet, because none is loaded.

**Goal and scope:** Comparing two to five public funds on the same dates, with clear warnings, public APIs, and a page with tables and charts. Not included: the separate Stock Overlap page, risk metrics, today's estimate, a score or ranking, recommendations, and anything personal.

**Dependencies:** Modules 6 to 9. The prompt also refers to risk contracts. No risk module exists, so risk metrics are listed as not supported.

**Files:** the `comparison` module, `PairOverlap` in `overlap`, additions to `performance`, `fund` and `holdings`, `frontend/src/features/comparison`, the chart with several lines in `frontend/src/components/chart`, tests, and the documents. No migration.

**Commands run:** `mvn -B verify`, `mvn -B test -Dtest=...` for single classes, `npm run format:check`, `npm run lint`, `npm run typecheck`, `npx vitest run`, `npm run e2e -- --trace off` (which also builds), and the packaged application with the frontend on a temporary database with invented funds.

**Results:** all 493 backend tests, 199 frontend tests and 101 browser tests have passed. Details, decisions and limits are in both change logs.

**Manual check:** `cd backend`, then `./mvnw test "-Dtest=ComparisonIntegrationTest,PairOverlapTest,PortfolioFiguresTest,GrowthOf100Test"` runs the calculations and the path to the API. `cd frontend`, then `npx vitest run comparison` and `npx playwright test comparison` run the page with invented data. A normal start shows "No fund data is available yet" at http://localhost:5173/compare.

**Credentials:** None needed.

**Completion**

- [x] Two to five funds, with a sixth, repeated and invalid codes refused
- [x] Scheme, AMC, category, benchmark name, official NAV with date
- [x] Returns and CAGR up to one common date
- [x] Largest holdings, industries, concentration and overlap
- [x] Warnings for differing categories, benchmarks, periods, plans, options and dates
- [x] APIs, tables and charts, without recommendations
- [x] Tests for invalid, repeated and too many codes, and unsupported fields
- [x] Documents
- [ ] AUM and expense ratio: blocked, no approved source
- [ ] Benchmark returns: blocked, no index licence
- [ ] Risk metrics: not built, they belong to the risk module

**Next module:** iNAV reconciliation and accuracy, or the next prompt that Charvit submits. Not started.

## 2026-12-26: Module 14, Stock Overlap and Historical Portfolio Changes

**Status:** Complete on invented data. No real portfolio is loaded, so there is nothing real to compare yet.

**Goal and scope:** What the disclosed portfolios of two to five public funds have in common, and what differs between two dated portfolios of one fund. Not included: anybody's own investments, trades, ratings of overlap, the page `/holdings` over all funds, and sector analysis.

**Dependencies:** Modules 6, 9 and 13.

**Files:** migration `V9__security_events.sql`; the `overlap` module; `PortfolioChanges`, `PortfolioChangeService` and `PortfolioChangesController` in `holdings`; `SecurityHistory` and `SecurityEvents` in `marketdata`; `PortfolioFigures` moved from `comparison` to `holdings`; `frontend/src/features/overlap`, `PortfolioChangesView` and its parts in `frontend/src/features/holdings`, `FundSetPage` shared with the comparison; tests and the documents.

**Commands run:** `mvn -B verify`, `mvn -B test -Dtest=...` for single classes, `npm run format:check`, `npm run lint`, `npm run typecheck`, `npm run build`, `npx vitest run`, `npx playwright test --trace off`, and the packaged application with the built frontend on a temporary database with invented funds.

**Results:** all 532 backend tests, 227 frontend tests and 117 browser tests have passed. What failed on the way, decisions and limits are in both change logs.

**Manual check:** `cd backend`, then `./mvnw test "-Dtest=OverlapIntegrationTest,OverlapCalculatorTest,PortfolioChangesTest,SecurityEventsTest"` runs the calculations and the path to the API. `cd frontend`, then `npx vitest run overlap changes` and `npx playwright test overlap` run the pages with invented data. A normal start shows "No fund data is available yet" at http://localhost:5173/overlap.

**Credentials:** None needed.

**Completion**

- [x] Common holdings with the weight in each fund, for all pairs
- [x] Defined overlap formula, the same figure as in the comparison
- [x] Sector overlap and concentration
- [x] Heatmap, tables and a chart of the shared weights
- [x] New, no longer listed, higher, lower and unchanged weights, sectors and asset types between two dates
- [x] Dates on every view, and no wording of trades
- [x] Renamed, merged and delisted securities by recorded events, unmapped ones listed apart
- [x] Calculation, API and UI tests, formulas and limits
- [ ] Real ISIN changes, mergers and delistings: blocked, no approved source
- [ ] A common sector classification: blocked, none with confirmed usage terms

**Next module:** iNAV reconciliation and accuracy, or the next prompt that Charvit submits. Not started.

## 2026-12-26: Module 15, Sector and Risk Analytics

**Status:** Complete on invented data. No real NAV or portfolio is loaded. Five of the seven risk metrics wait for index levels or a risk-free rate from an approved source.

**Goal and scope:** Sector weights, changes, concentration, comparison and estimated contribution, and seven risk metrics, each only when its data is sufficient. Not included: a common sector classification, averages over all funds, scores, rankings, recommendations, and anything personal.

**Dependencies:** Modules 7 to 9 and 11 to 14.

**Files:** migration `V10__sector_and_risk_inputs.sql`; the `risk` and `sector` modules; `IndustryContributions` in `inav`; `ReferenceSeries` in `marketdata`; additions to `performance`, `officialnav`, `fund`, `holdings` and `comparison`; `frontend/src/features/sectors` and `frontend/src/features/risk`, the pages `FundSectors` and `FundRisk`; tests and the documents.

**Commands run:** `mvn -B test`, `mvn -B test -Dtest=...` for single classes, `npx tsc -b`, `npx eslint . --max-warnings 0`, `npx prettier --check .`, `npx vitest run`, `npx vite build`, `npx playwright test --trace off`, `mvn -B package -DskipTests`, and the packaged application with the frontend on a temporary database with invented funds.

**Results:** all 579 backend tests, 254 frontend tests and 148 browser tests have passed. What failed on the way, decisions and limits are in both change logs.

**Manual check:** `cd backend`, then `./mvnw test "-Dtest=RiskMathTest,FallsTest,RiskCalculatorTest,RiskIntegrationTest,SectorProfileTest,SectorIntegrationTest,IndustryContributionsTest"` runs the calculations and the path to the API. `cd frontend`, then `npx vitest run sectors risk` and `npx playwright test analytics` run the pages with invented data. A normal start shows no funds at http://localhost:5173/sectors and http://localhost:5173/risk.

**Credentials:** None needed.

**Completion**

- [x] Disclosed sector weights, changes and concentration
- [x] Sectors of two to five funds side by side
- [x] Estimated contribution by sector, equal to the estimate in total
- [x] Standard deviation and maximum drawdown
- [x] Sharpe, Sortino, alpha, beta and tracking error, calculated and tested with invented series
- [x] Series, frequency, benchmark, risk-free rate, annualisation, period and missing-data rules for each metric
- [x] No value without enough data, with the reason instead
- [x] Hand-checked calculation tests, API tests and UI tests
- [x] Documents
- [ ] Values for alpha, beta and tracking error: blocked, no index licence
- [ ] Values for Sharpe, Sortino and alpha: blocked, no approved risk-free rate
- [ ] A common sector classification: blocked, none with confirmed usage terms

**Next module:** iNAV reconciliation and accuracy, or the next prompt that Charvit submits. Not started.

## 2026-12-26: Module 16, Market Overview Dashboard

**Status:** Complete on invented data. No real fund, price or index level is loaded, so a normal start shows today's session and the reasons for what is missing.

**Goal and scope:** The Dashboard at `/` and the Market Overview page at `/market`: session, estimated movers, gainers and losers, sectors, category returns, index levels where permitted, coverage, data ages and notices. Not included: an index provider, ratings, recommendations, and anything personal.

**Dependencies:** Modules 6 to 11 and 15.

**Files:** migration `V11__estimates_by_day.sql`; the `marketoverview` module; `MarketEstimates`, `SectorMovements` and `EstimateAccess` in `inav`; `PriceFeed` in `marketdata`; `ExpectedNavDate` in `officialnav`; additions to `calendar`, `holdings`, `fund` and `shared`; `frontend/src/features/market-overview`, `HomePage` and `routes.tsx`; tests and the documents.

**Commands run:** `mvn -B test`, `mvn -B test -Dtest=...` for single classes, `mvn -B package -DskipTests`, `npx prettier --check .`, `npx eslint . --max-warnings 0`, `npx tsc -b`, `npx vitest run`, `npx vite build`, `npx playwright test --trace off`, and the packaged application with the built frontend on a temporary database, first empty and then with 64 invented funds.

**Results:** all 614 backend tests, 284 frontend tests and 170 browser tests have passed. What failed on the way, decisions and limits are in both change logs.

**Manual check:** `cd backend`, then `./mvnw test "-Dtest=MarketOverviewIntegrationTest,OverviewFiguresTest,SectorMovementsTest,SharedResultTest"` runs the calculations and the path to the API. `cd frontend`, then `npx vitest run market-overview` and `npx playwright test market-overview` run the pages with invented data. A normal start shows "Not available yet" with three reasons at http://localhost:5173 and the session at http://localhost:5173/market.

**Credentials:** None needed.

**Completion**

- [x] Market status, session times, holidays and next session
- [x] Median category returns from official NAVs, for 8 periods
- [x] Estimated movers, gainers and losers, with coverage and portfolio date
- [x] Estimated movement by sector
- [x] Coverage, age of each kind of data, and notices
- [x] Official returns and estimates in separate parts of the API and the pages
- [x] Stale, withheld, unavailable, empty and error states, without placeholder values
- [x] One request for both pages, one calculation per 30 seconds, and code loaded page by page
- [x] Calculation, API, UI and browser tests, and documents
- [ ] Levels of Nifty, Sensex or any other index: blocked, no licence
- [ ] Real funds, NAVs, portfolios and prices: blocked, permissions and a paid feed are needed

**Next module:** iNAV reconciliation and accuracy, or the next prompt that Charvit submits. Not started.

## 2026-12-26: Module 17, iNAV Reconciliation and Accuracy

**Status:** Complete on invented data. No real estimate or NAV exists, so a normal start shows "Nothing has been compared yet".

**Goal and scope:** Compare stored estimates with later official NAVs, and report error, coverage and excluded days by fund and date. Not included: changes to the estimate method, a release for real data, a benchmark baseline, and anything personal.

**Dependencies:** Modules 7, 9, 10 and 11.

**Design:** method `ACC-1` in `docs/FINANCIAL_CALCULATIONS.md`. The last estimate of a session is compared with the official NAV of exactly that day, and an estimate from official closes is reported separately. Results are revisions with both method versions.

**Files:** migration `V12__inav_accuracy.sql`; the `reconciliation` module; `FinishedEstimates` and `ClosingEstimateJob` in `inav`; additions to `marketdata`, `fund`, `admin` and `shared`; `frontend/src/features/accuracy`, `routes.tsx`, `EstimateNotes.tsx`; tests and the documents.

**Commands run:** `mvn test`, `mvn test -Dtest=...` for single classes, `mvn package -DskipTests`, `npm run check`, `npx playwright test --trace off`, and the packaged application with the built frontend on a temporary database with invented funds.

**Results:** all 643 backend tests, 303 frontend tests and 186 browser tests have passed. What failed on the way, decisions and limits are in both change logs.

**Manual check:** `cd backend`, then `./mvnw test "-Dtest=ReconcilerTest,AccuracyStatisticsTest,AccuracyIntegrationTest"` runs the worked examples and the path from stored prices to the API. `cd frontend`, then `npx vitest run accuracy` and `npx playwright test accuracy` run the page with invented data. A normal start shows the empty state at http://localhost:5173/accuracy.

**Risks:** an official NAV comes from a different valuation, so an error does not name its cause. Few or calm days can look good by chance. Nothing may be said about the accuracy for real funds yet.

**Credentials:** None needed.

**Completion**

- [x] Defined which estimate is compared with which NAV, market close and valuation conventions
- [x] Absolute and percentage error, by fund and by date
- [x] Coverage and age of the portfolio beside every error
- [x] Missing NAVs and incomplete estimates, with a fixed list of reasons
- [x] Versions of the estimate and of the comparison
- [x] Job, storage with revisions, APIs and the accuracy page
- [x] No accuracy figure below 20 trading days, and no choice between estimates of a day
- [x] Limits of the comparison, in the documents and on the page
- [x] Deterministic tests, worked examples and documents
- [ ] Accuracy on real data: blocked, permissions and a paid feed are needed, then 60 trading days
- [ ] Comparison with a benchmark: blocked, no licence

**Next module:** the next prompt that Charvit submits. Not started.

## 2026-12-26: Module 18, Admin Operations and Data Quality

**Status:** Complete. It watches invented data so far, because no real source is approved.

**Goal and scope:** A secured area where operators see jobs, failures, sources, freshness and coverage, and can safely repeat or pause work. Not included: public registration, anything personal, upload pages, and changing the source or a credential in the browser.

**Dependencies:** Modules 5 to 17, whose jobs, sources and data it watches.

**Design:** section 12.2 of `docs/SYSTEM_ARCHITECTURE.md`. Named accounts made on the server, one-time codes, a server session, two roles and an audit log that can only be added to. The shared token stays for scripts, on a separate path. Each module reports its own state and history through its public interface, and `admin` only puts them together.

**Files:** migration `V13__admin_operations.sql`; the `admin` module; monitors, job histories and controls in `ingestion`, `officialnav`, `holdings`, `inav`, `reconciliation` and `sourcing`; `application-admin-account.yml`; `frontend/src/features/admin`, `routes.tsx`, `api-client.ts`; tests and the documents.

**Commands run:** `mvn test`, `mvn test -Dtest=...` for single classes, `mvn package`, `npx vitest run`, `npx tsc -b`, `npx eslint .`, `npx prettier --check .`, `npx playwright test --trace off`, and the packaged application with the built frontend on a temporary database.

**Results:** all 696 backend tests, 326 frontend tests and 229 browser tests have passed. In the full backend run 1 of 695 failed, was fixed, and passed when its class was run again. The full backend suite was not run once more after that. Details are in both change logs.

**Manual check:** make an account with the command in `docs/OPERATIONS.md`, Admin accounts. Start the backend with the `local` profile and the frontend with `npm run dev`. Open http://localhost:5173/admin, sign in, press "Run now" for stock prices, pause and resume them, and look at the audit log. Then make a `VIEWER` and see that the buttons are gone. `curl -i http://localhost:8080/api/v1/admin/jobs` without a sign-in answers 401.

**Risks:** someone who can reach the sign-in and knows a username can lock that account, so production needs the VPN or IP allow-list. The owner of the database table can remove the protection of the audit log. No outside security review has been done.

**Credentials:** new are `FUNDPULSE_ADMIN_CODE_KEY` and the values of the account command, in `credentials.md` and `backend/.env.example` as placeholders.

**Completion**

- [x] Admin sign-in, one-time codes, roles, lockout and sessions
- [x] Every admin address protected, checked by a test that goes through all of them
- [x] Provider rights, and settings as present or missing, never their values
- [x] Job status, schedule, runs, messages and rejected data
- [x] Provider health, freshness and coverage
- [x] Run now, run again, run for chosen days, read a file again, pause and resume
- [x] Basic metrics
- [x] Audit log that can only be added to
- [x] Security, integration, UI and browser tests
- [x] Setup and recovery procedures
- [ ] Upload pages and a page to enter missing fund names and ISINs: not in this module, done on the server
- [ ] VPN or IP allow-list, and log storage for 180 days: belong to the deployment

**Next module:** the next prompt that Charvit submits. Not started.

## 2026-12-26: Module 19, Quality Assurance, Security and Performance

**Status:** Complete. Six defects were found and fixed. Eleven findings are open, five of them needed before a launch.

**Goal and scope:** A review of everything built so far, with fixes for verified defects. No new features. Not included: deployment, which is Module 20.

**Dependencies:** Modules 4 to 18.

**Design:** existing tests first, on unchanged code. Then a temporary database with invented data in realistic amounts, for load, hostile input, outages, two servers and an independent recalculation. Every defect was reproduced before it was fixed.

**Files:** new are `docs/TESTING_STRATEGY.md`, `AccuracyService`, `AccuracySettings`, `V14__large_change_after_corrections.sql` and `AccuracyServiceTest`. Changed are `SharedResult` (moved to `shared.api`), `MarketOverviewService`, `AccuracyReader`, `AccuracyRepository`, `AccuracyController`, `ReconciliationService`, `OfficialNavRepository`, `NavStore`, `ApiExceptionHandler`, `application.yml`, their tests and the documents. The frontend was not changed.

**Commands run:** `mvn -B test`, also in two halves with `-Dtest=...` and with `-DargLine=-Duser.timezone=Pacific/Kiritimati`; `npx vitest run`, also with `TZ=America/Los_Angeles`; `npx playwright test --trace off`; `npx prettier --check .`; `npx eslint . --max-warnings 0`; `npx tsc -b`; `npx vite build`; `npm audit`.

**Results:** All 708 backend tests, 326 frontend tests and 229 browser tests on the final code. This also closes the gap of Module 18, whose full backend run had not been repeated. All results, including the failed runs in between, are in `docs/TESTING_STRATEGY.md`.

**Manual check:** run the commands in `docs/TESTING_STRATEGY.md`. With the backend running, `curl -i "http://localhost:8080/api/v1/funds?q=%FF"` answers 400. Stop the database container: `curl -i http://localhost:8080/api/v1/funds` answers 503, and works again once the database is back.

**Risks:** all data was invented, so the review says nothing about real provider files or the accuracy for real funds. The speed was measured on one shared machine.

**Decisions:** accuracy figures may be 30 seconds old, so that visitors share one calculation. Limits per visitor belong to Nginx, as in the architecture.

**Credentials:** None needed.

**Completion**

- [x] Backend, component and browser tests run, with exact results
- [x] Calculations checked with an independent recalculation
- [x] Provider failure, stale data, missing holdings and prices, holidays, time zones and corporate actions
- [x] Duplicate files and overlapping jobs, with two servers
- [x] Queries, indexes and shared answers under load
- [x] Validation, errors, admin access and secrets
- [x] Phone layout and accessibility
- [x] Defect list and recommendations
- [ ] Known vulnerabilities of the Java libraries: blocked, no database could be reached
- [ ] Limits per visitor and security headers of the pages: belong to the deployment
- [ ] Real provider files: blocked, permissions are needed

**Next module:** Module 20, Deployment and Launch Readiness. Not started.

## 2026-12-26: Module 20, Deployment and Launch Readiness

**Status:** Complete. **Nothing is deployed, bought or approved, and FundPulse is not ready for a public launch.** What is missing is in `docs/LAUNCH_CHECKLIST.md`: mainly data rights, legal review, a fund list importer and tests with real data.

**Goal and scope:** Everything that can be prepared for a launch without spending money: hosting files, HTTPS, limits, backups, monitoring, going back, smoke test, costs, review lists and public texts. Not included: a real server, connecting a data source, and the setup on Charvit's computer.

**Dependencies:** Modules 4 to 19.

**Design:** one server with Docker Compose, as proposed in Module 1. Nginx serves the pages and forwards the API. PostgreSQL in a container, or a managed service with other settings. Scripts instead of more tools, so that one person can run it.

**Files:** new are `deploy/`, `backend/Dockerfile`, both `.dockerignore`, `.github/workflows/ci.yml`, `.gitleaksignore`, `frontend/src/features/reference/`, `docs/DEPLOYMENT_GUIDE.md`, `docs/LAUNCH_CHECKLIST.md` and `docs/REGULATORY_AND_COMPLIANCE.md`. Changed are the footer, routes, `lib/env.ts` and `vite.config.ts` of the frontend, `.gitignore`, tests and the other documents. Two backend test classes changed. No Java code of the application and no migration changed.

**Results**

- Rehearsal of the hosted setup: `docs/DEPLOYMENT_GUIDE.md`, "What was rehearsed". It found and fixed four faults in the new files: the first certificate took longer than the smoke test waited, the web server looked for the application too early, a private key given by the input was swallowed by another command, and an outage answered 504 with a text that said 503.
- Frontend: formatting, lint, types, 328 unit tests and build passed. Browser tests: 244 of 245 passed. The one failure, in `accuracy.spec.ts`, came from a test that was some milliseconds faster than the page. It is corrected and passed 60 times in a row. The other tests were not run again after that.
- Backend: the first run on GitHub had 1 failure in 708 tests. The test classes ran in another order there, and one class counted a row that another class had left. The application was not at fault. Both classes now clean up before and after each test. The failure was repeated on purpose before the change and was gone after it, and all 708 tests then passed twice in shuffled order.
- Known vulnerabilities: none in the Java and JavaScript libraries. Findings in the base images are in the launch checklist.

**Manual check:** `docs/DEPLOYMENT_GUIDE.md`, "First setup", on a server. Without one: `npm run dev` in `frontend`, then open `/disclaimer`, `/privacy`, `/methodology` and `/data-sources`.

**Decisions**

- Certificates by Nginx itself, and no separate tool.
- Logs for one year, because of the DPDP Rules and CERT-In, until a lawyer says otherwise.
- Automatic return to the version before when a release fails, but never an automatic change of the database.
- The public texts say that FundPulse claims no registration. They are drafts for the legal review.
- No separate database user for the application, because it also runs the migrations. This stays a known limitation.

**Credentials:** new placeholders in `deploy/.env.example` and `credentials.md`.

**Completion**

- [x] Frontend, backend and PostgreSQL hosting, backups, Redis decision
- [x] Configuration, secrets, domain, HTTPS and migrations
- [x] Logs, monitoring, health checks, alerts and provider outages
- [x] Cost estimates from list prices
- [x] Recovery and going back
- [x] Review of data licences and attribution, and list for the legal review
- [x] Public disclaimers and smoke tests
- [x] Deployment guide, launch checklist, known limitations
- [ ] Real server, domain, certificate, storage and alerts: need Charvit's choice and approval
- [ ] Data rights and legal review: need other people

**Next module:** none is named. Charvit asked for the setup on the own computer next.

## 2026-12-27: Setup on Charvit's computer

**Status:** the database, backend and website run in `C:\dev\FundPulse`. The admin account is made by Charvit, who types the password there.

**Goal and scope:** run FundPulse on Windows and correct what stopped the README commands. No new feature, API or migration.

**Files changed:** `backend/mvnw.cmd`, `backend/pom.xml`, `FundPulseApplication.java`, `NsePricesIntegrationTest.java`, the new `TimeZoneTest.java`, `README.md`, `docs/TESTING_STRATEGY.md` and `backend/backend_details.md`, which has the details and decisions.

**Commands run:** `docker compose up -d --wait`, `npm ci`, `npm run dev`, `.\mvnw.cmd test` and `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`.

**Results:** all 709 backend tests passed after one correction in a test class. The frontend tests were not run, because nothing there changed. The dashboard and the admin sign-in page opened.

**Known issue:** Docker Desktop did not start because of socket files left from March. Its folder `run` was renamed, which is outside this repository.

**Credentials:** none needed.

## 2026-12-27: Data that needs no written permission

**Goal:** find sources that FundPulse may use without asking for written permission, and connect those that qualify.

**Scope:** the rules on prices delayed by 15 minutes, a comparison of free sources, and BharatStock's free plan for the fund list, NAVs and portfolios. **Not included:** stock prices, public display, paid plans, and Upstox, which is on hold.

**Finding:** prices delayed by 15 minutes are not free of permission. NSE and BSE sell them. Private use on the own computer is different, and some services allow it. Sources are in `docs/DATA_SOURCES.md`.

**Dependencies:** Modules 6, 7, 9, 10 and 18.

**Design, files and decisions:** see the entries of this day in `backend/backend_details.md` and `frontend/frontend_details.md`.

**Commands:** `./mvnw verify` in `backend`, `npm run check` and `npm run e2e -- admin` in `frontend`.

**Results:** 732 backend tests, 329 frontend unit tests and 43 browser tests of the admin pages passed.

**Manual check:** the steps in `docs/DATA_SOURCES.md`, "BharatStock on your own computer". They need a free key.

**Completion**

- [x] Rules checked against the exchanges, SEBI and the providers' terms
- [x] Fund list, NAVs and portfolios, for private use only
- [x] Servers refuse the source
- [ ] First real request: blocked until Charvit has a key
- [ ] Real stock prices, and with them the estimate: no source is approved. The estimate also needs corporate actions and an approved category

**Next module:** none is named.

## 2026-12-27: Real estimates on the own computer

**Goal:** see a NAV estimate from real stock prices on Charvit's computer, and nothing more.

**Scope:** Upstox for prices, daily prices and corporate actions, and a local way to show estimates before the accuracy check. **Not included:** anything about an Upstox account, and public display.

**Dependencies:** Modules 10, 11 and 16, and the BharatStock connection of the same day.

**Design, files and decisions:** see the entries of this day in `backend/backend_details.md` and `frontend/frontend_details.md`.

**Commands:** `./mvnw verify` in `backend`, `npm run check` in `frontend`.

**Results:** 753 of 754 backend tests passed, and the last one after a correction. 330 frontend unit tests passed. Browser tests were not run.

**Manual check:** the steps in `docs/DATA_SOURCES.md`, "BharatStock on your own computer" and "Upstox on your own computer".

**Completion**

- [x] Prices, splits and dividends from Upstox, for private use only
- [x] Estimates without SQL on the own computer, marked as unverified
- [x] Servers refuse both
- [ ] First real request: blocked until Charvit has a key and a token
- [ ] Accuracy: unknown until estimates were compared with official NAVs

**Next module:** none is named.

## 2026-12-28: Real funds from BharatStock on Charvit's computer

**Status:** the connection works. The details, tests and limits are in `backend/backend_details.md` and `frontend/frontend_details.md`.

**Done:** the start script that keeps the key encrypted, admin passwords from 8 characters in local development, the connection behind Avast, and the corrections after the first real answers.

**Open:** prices from Upstox, which need Charvit's token. Until then there are no estimates.
