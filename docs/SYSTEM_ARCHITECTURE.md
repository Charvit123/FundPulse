# FundPulse: System Architecture

| | |
|---|---|
| Status | **Accepted for development** on 2026-12-24. Charvit's instruction: "Do not wait for any approval from now onwards". No line-by-line review was recorded |
| Module | 1, Product requirements and technical architecture |
| Date | 2026-12-24 |
| Companion | `PRODUCT_REQUIREMENTS.md` (requirement IDs, gates A to E, assumptions A-n, questions Q-n) |

Assumptions made only in this document are marked **[TA-n]** and listed in section 15. Database tables and API contracts here are outlines. Their modules define the final versions.

---

## 1. Architecture in brief

- The core path is **stock prices + disclosed holdings → estimated fund movement**. It is built first and does not depend on official NAV data. An official NAV only converts the percentage into rupees and measures accuracy.
- One React single-page app, one Spring Boot application and one PostgreSQL database.
- The backend is a **modular monolith**: one deployable, with module boundaries checked by tests.
- External data enters only through **provider adapters**. Raw input is kept where the licence permits, validated, and then published to the domain tables.
- Public requests read stored results. They never call a provider or start a calculation job.
- Every provider has recorded **usage rights**. Without them, its data cannot appear in the public environment.
- No Redis, Kafka, WebSockets, Kubernetes or microservices. Section 13 says what would justify adding something.

## 2. System context

```mermaid
flowchart LR
    U["Public user<br/>no account"] -->|HTTPS, read only| FP["FundPulse"]
    O["Operator"] -->|HTTPS, admin login| FP
    MD["Licensed exchange or vendor<br/>stock prices and corporate actions<br/>core, Gate C"] ==> FP
    AMC["AMC websites<br/>portfolio disclosures<br/>core, Gate B"] ==> FP
    AMFI["AMFI<br/>NAV and scheme data<br/>Gate A"] --> FP
    IDX["Licensed index provider<br/>TRI data<br/>Gate D"] --> FP
    FP --> MON["Logs, metrics, alerts"]
```

Data flows in from providers only. FundPulse sends no user data to any of them.

## 3. Components

```mermaid
flowchart TB
    B["Browser: React SPA"] --> N["Nginx<br/>TLS, static files, rate limits, caching"]
    N -->|"/api/v1"| API

    subgraph APP["Spring Boot application, one process"]
        API["Public API<br/>GET only"]
        ADM["Admin API<br/>authenticated"]
        DOM["Domain modules"]
        SCH["Scheduler and job runner"]
        ING["Ingestion pipeline"]
        AD["Provider adapters"]
        API --> DOM
        ADM --> DOM
        ADM --> ING
        SCH --> ING
        SCH --> DOM
        ING --> AD
        ING --> DOM
    end

    N -->|"/api/v1/admin"| ADM
    DOM --> DB[("PostgreSQL 17")]
    ING --> DB
    ING --> RAW["Raw file store<br/>private volume"]
    AD --> EXT["External providers"]
```

| Component | Responsibility | Deliberately not its job |
|---|---|---|
| React SPA | Display, navigation, filters, formatting | Financial calculation |
| Nginx | TLS, static files, rate limits, short response caching | Business rules |
| Spring Boot app | API, jobs, calculations, access control | Serving frontend files |
| PostgreSQL | System of record, job state | Raw file storage |
| Raw file store | Original provider files, with a checksum | Public downloads |

The application runs as **one instance** in the MVP. Jobs still use database leases (section 8.2), so a second instance would not run them twice.

## 4. Backend modules

### 4.1 Boundaries

The base package is `com.fundpulse` **[TA-1]**. Each direct subpackage is a module.

| Module | Owns | May use |
|---|---|---|
| `shared` | Decimal types, IST and UTC time helpers, error model | none |
| `sourcing` | Providers, usage rights, freshness rules and status | `shared` |
| `calendar` | Trading days, holidays, dated session times | `shared`, `sourcing` |
| `fund` | AMCs, categories, schemes, plans and options, scheme benchmark | `shared`, `sourcing` |
| `officialnav` | Official NAV history and corrections | `fund`, `calendar`, `sourcing` |
| `marketdata` | Securities, prices, corporate actions, sectors, index levels | `calendar`, `sourcing` |
| `holdings` | Disclosures, positions, mapping status, disclosure changes | `fund`, `marketdata`, `sourcing` |
| `inav` | Eligibility, estimates, contribution, method versions | `fund`, `officialnav`, `holdings`, `marketdata`, `calendar`, `sourcing` |
| `reconciliation` | Estimate versus official NAV, accuracy statistics | `fund`, `inav`, `officialnav`, `calendar`, `sourcing` |
| `performance` | Returns, rolling returns, benchmark comparison | `fund`, `officialnav`, `marketdata`, `calendar`, `sourcing` |
| `risk` | Risk metrics from official NAVs. Concentration stays in `holdings` and `sector` | `fund`, `officialnav`, `performance`, `marketdata`, `sourcing` |
| `overlap` | Stock overlap between funds | `fund`, `holdings`, `marketdata`, `sourcing` |
| `sector` | Sector weights, changes, concentration, and funds side by side. The estimated contribution by sector is in `inav`, where it is checked against the estimate | `fund`, `holdings`, `sourcing` |
| `comparison` | Aligned view of two to five funds | `fund`, `officialnav`, `performance`, `risk`, `holdings`, `overlap`, `sourcing` |
| `marketoverview` | One answer for the dashboard and the Market Overview page: session, estimates of all funds, category medians, index levels and data ages. It keeps the answer for 30 seconds, so many visitors cause one calculation | `fund`, `performance`, `inav`, `officialnav`, `holdings`, `marketdata`, `calendar`, `sourcing` |
| `ingestion` | Jobs, raw files, validation, quarantine, adapters | `fund`, `officialnav`, `marketdata`, `holdings`, `calendar`, `sourcing` |
| `admin` | Admin users, login, audit log, operator endpoints | `ingestion`, `sourcing`, `inav`, `reconciliation`, `holdings`, `officialnav`, `marketdata`, `fund` |

Every module may use `shared`. There are no cycles. This covers all 14 functional areas in `INSTRUCTIONS.md` section 8, and adds only `shared`, `sourcing` and `calendar`, which several areas need.

**Rules**

1. A module uses another only through its public API package, never its entities or repositories.
2. A table has one owning module. Other modules do not query it directly.
3. Domain modules never import `ingestion` or an adapter. Ingestion calls them.
4. Calculation classes are plain Java with no Spring, database or clock access. Inputs, including time, are passed in.
5. Each module's `package-info.java` lists the modules it may use. An automated test checks the table above, rules 1 and 3, and cycles.

### 4.2 Structure inside a module

```
com.fundpulse.officialnav
├── api/             interfaces, DTO records and events other modules may use
├── web/             REST controllers and response mapping
├── domain/          services, rules and pure calculators
└── persistence/     JPA entities and repositories (package-private where possible)
```

Small modules may skip folders they do not need.

### 4.3 The model decision that matters most

An AMFI scheme code identifies a **plan and option**, not a fund. Direct Growth and Regular IDCW have different codes and NAVs but own the same portfolio. The model is therefore:

```mermaid
erDiagram
    AMC ||--o{ SCHEME : offers
    SCHEME ||--|{ SCHEME_PLAN : "has plan and option"
    SCHEME_PLAN ||--o{ OFFICIAL_NAV : "has daily"
    SCHEME ||--o{ DISCLOSURE : "publishes dated"
    DISCLOSURE ||--|{ HOLDING : contains
    SECURITY ||--o{ HOLDING : "mapped by ISIN"
    SECURITY ||--o{ PRICE : has
    SCHEME ||--o{ PORTFOLIO_ESTIMATE : "return and coverage"
    PORTFOLIO_ESTIMATE ||--o{ PLAN_ESTIMATE : "applied to base NAV"
    SCHEME_PLAN ||--o{ PLAN_ESTIMATE : has
    PLAN_ESTIMATE ||--o| ACCURACY_RESULT : "reconciled as"
```

Holdings and estimated return are stored once per scheme and applied to each plan's NAV. This avoids repeated work and contradictory results between plans.

`PORTFOLIO_ESTIMATE` holds the percentage and has no link to an official NAV. `PLAN_ESTIMATE` holds the rupee value and exists only when the plan has a usable base NAV. Before AMFI data is available, schemes and plans can be created from AMC disclosures and operator input. Public URLs use the AMFI `schemeCode`, which is the plan-level code.

### 4.4 Data design rules

| Topic | Rule |
|---|---|
| NAV | `NUMERIC(18,6)`, storing the source value at its published precision, with the original text kept in the raw record |
| Weights and returns | `NUMERIC(14,8)` as fractions; the API converts to percent |
| Java arithmetic | `BigDecimal`, `MathContext.DECIMAL64`, `HALF_EVEN`; rounding for display happens only at the API boundary **[TA-2]** |
| Square roots and powers | `BigDecimal.sqrt`, or a documented conversion inside the calculator with a tested tolerance |
| Corrections | A new revision row is added and marked current. Old rows stay |
| Time | `TIMESTAMPTZ` in UTC for instants, `DATE` for NAV and disclosure dates |
| Provenance | Each ingested row links to its ingestion run, which links to provider and raw file |
| Migrations | Flyway, forward only. A released migration is never edited |

**Expected volume [TA-3].** With 500 eligible schemes, a 5-minute refresh gives about 76 points a day. That is about 38,000 portfolio estimates a day, or 9.5 million a year for 250 trading days. One PostgreSQL instance can hold this. Plan estimates are derived from it on read, and are stored only for the points used in reconciliation. Holding-level contributions are stored for the latest and final estimates only, since storing all would add over 2 million rows a day at 60 holdings per fund.

## 5. Provider adapters

### 5.1 Contract

`ingestion` defines one small port for each kind of data:

| Port | Returns |
|---|---|
| `SchemeMasterSource` | Schemes, plans, options and ISINs |
| `OfficialNavSource` | NAV records for a date or range |
| `DisclosureSource` | A disclosure file and its parsed positions |
| `SecurityMasterSource`, `CorporateActionSource` | ISIN data and adjustments |
| `PriceSource` | Price batch with source time and declared delay |
| `IndexLevelSource` | Dated TRI levels |
| `TradingCalendarSource` | Holidays and sessions |

Each adapter fetches, parses and maps source fields. It does not write to the database or calculate. It returns records, rejected rows with reasons, and source metadata. Provider names, URLs and field names never leave the adapter.

### 5.2 Adapters planned

| Data | Development and test | Real source candidate | Status |
|---|---|---|---|
| Schemes and NAV | Synthetic fixture | AMFI `NAVAll.txt` | NAV adapter built, never connected ([details](DATA_SOURCES.md)). No scheme importer. Rights open: Gate A |
| NAV history | Synthetic fixture | AMFI [NAV history](https://www.amfiindia.com/net-asset-value/nav-history) | At most 90 days at a time. No address is documented, so not built |
| Disclosures | Synthetic spreadsheet | AMC files; operator upload first, one parser per AMC format | Upload, one spreadsheet adapter, storage and API built, only used with invented files ([details](DATA_SOURCES.md)). No fund house has given permission: Gate B |
| Prices | Synthetic generator | NSE or BSE licence, or authorised vendor | Rights open: Gate C. Adapter for NSE's 15-minute delayed feed and its end-of-day file built, not connected ([details](DATA_SOURCES.md)) |
| Benchmarks | Synthetic series | NSE Indices or BSE index provider | Rights open: Gate D |
| Holidays | Hand-written fixture | Exchange circulars, entered by operator | Low volume, so manual first |

**Rejected:** Zerodha and Upstox APIs, whose terms prohibit public display; scraping exchange or index websites; and unofficial NAV mirrors, which cannot grant rights that the original source has not granted.

### 5.3 Usage rights as a control

Each provider has a rights record: `store`, `display`, `derive`, `redistribute`, `commercial`, retention limit, attribution text, evidence link, reviewer and review date. Unknown means **not allowed**.

- In `prod`, the app refuses to enable an adapter or publish its data without the rights that use needs.
- Expired reviews raise an alert, and access is stopped by the operator or by a contract end date.
- Fixtures are marked `SYNTHETIC` in the database. In `prod`, synthetic data prevents startup.
- Demo mode returns `meta.demo = true`, which drives the site-wide banner.

### 5.4 Calling providers safely

Connection and read timeouts are set for every call. Temporary failures get up to 3 retries with growing, randomised waits; other 4xx errors get none. `Retry-After` is respected. Request rates are set per provider. After repeated failures, calls pause for a cooling period. File size, type and row limits are applied before parsing.

## 6. Ingestion pipeline

```mermaid
flowchart LR
    A["Take job lease"] --> B["Fetch"]
    B --> C["Checksum and<br/>store raw file"]
    C --> D{"Already<br/>processed?"}
    D -->|yes| Z["Finish: no change"]
    D -->|no| E["Parse"]
    E --> F["Validate rows<br/>and whole batch"]
    F -->|bad rows| Q["Quarantine<br/>with reasons"]
    F -->|batch unsafe| X["Reject batch,<br/>keep last good data"]
    F -->|accepted| G["Publish in one<br/>transaction"]
    G --> H["Update freshness,<br/>announce event"]
    H --> I["Recalculate affected<br/>results"]
```

**Idempotent by design.** Running a job twice creates no duplicates. Natural keys are:

- NAV: plan + NAV date + revision
- Disclosure: scheme + disclosure date + revision
- Price: security (one per provider) + 5-minute interval, keeping the last price
- Estimate: scheme + calculation time + method version

**Batch checks**

| Data | Reject the batch when | Quarantine the row when |
|---|---|---|
| NAV | Header changed, or row count falls over 20% from the last good run | Code unknown, NAV not above zero, date invalid or in the future |
| NAV | | None for large moves. A move above 20% is stored and marked `large_change`. Changed on 2026-12-26: holding it would hide an official value, and every later one until someone released it |
| Disclosure | Scheme or date cannot be identified; total weight outside 98% to 102% | ISIN invalid or not mapped. The holding is kept and labelled unmapped |
| Prices | A price is newer than the provider's delay allows, or the file has another format | Price not above zero, stock unknown, or time on another day |
| Prices | | None for large moves. The price is stored, and the change in percent is left out. Changed on 2026-12-26, for the same reason as for NAVs |

The thresholds are starting values **[TA-4]** and are configurable. "N.A." from a source is stored as missing with a reason, never as zero.

## 7. Schedule

All times are IST and all jobs check the trading calendar first **[TA-5]**.

| Job | When | Purpose |
|---|---|---|
| NAV, evening | Every 30 min, 20:00 to 23:30 | Collect NAVs as schemes publish |
| NAV, catch-up | 07:30 and 10:30 next day, then 23:30 | Late and next-day schemes |
| Scheme master | With each NAV file | New, renamed or missing schemes |
| Disclosure check | Daily 06:00, days 1 to 15; weekly otherwise | New monthly files |
| Stock list | With each price run | New, renamed or missing stocks |
| End-of-day prices | 17:15, 19:15, 21:15 and 07:45 next day | Official closes, and the previous close for the next day |
| Corporate actions | Entered by an operator, no source approved | Without them, estimates from real prices are withheld |
| iNAV readiness check | Not built. Each estimate checks its own input | |
| Prices | Every 5 min while the market is open, plus the feed's delay after it closes | |
| iNAV | Looks for new prices every minute, and calculates once for each new price time. Changed on 2026-12-26: a separate job needs no link between the two modules, and is at most a minute later | The estimate |
| Estimate from official closes | 17:45, 19:45, 21:45 and 08:15 next day, after the end-of-day prices. Built in Module 17 | Only for accuracy, beside the last intraday estimate |
| Reconciliation | Every 30 min, 20:15 to 23:45, then 08:45 and 11:05 next day. Its own times instead of a link to the NAV job, since Module 17 | Match estimates and official NAV |
| Risk, summaries | After NAV publish, plus 02:00 sweep | Precompute public results. Returns are calculated on request instead, since Module 8, and risk metrics since Module 15 |
| Backup | Daily 03:00 | Recovery |

**Session times are data, not code.** Market hours are stored with effective dates. The closing auction was introduced in August 2026 and its timings changed again on 7 December 2026, so hard-coded times would already have been wrong twice.

A price delayed 15 minutes that arrives at 09:20 belongs to 09:05, before trading opened. The chain therefore uses the **source time** to decide whether a price belongs to the current session, and the first delayed estimate appears at about 09:30.

## 8. Job execution

### 8.1 How jobs run

Spring Scheduler starts jobs on a bounded thread pool, separate from web request threads. Events between modules are in-process and sent after commit. They only make things faster: if one is lost, the scheduled sweep finds and completes the missing work.

### 8.2 No overlapping runs

Each job takes a lease in a `job_run` table. A partial unique index allows one `RUNNING` row for each job and scope. Long jobs renew the lease, and a crashed job's lease expires so the next run can continue. The same table provides the job history for operators.

## 9. Freshness and failures

### 9.1 Status

The `sourcing` module calculates one status for each data domain and item:

| Status | Meaning | Interface |
|---|---|---|
| `CURRENT` | Within the expected publishing time | Date or time shown |
| `DELAYED` | Current for a feed with a known delay | "Delayed by at least 15 min" |
| `STALE` | Past the allowed age | Warning and age |
| `PARTIAL` | Some inputs missing, above the minimum | Coverage and list |
| `WITHHELD` | Too unreliable to show | Reason, no estimate |
| `UNAVAILABLE` | Never received, or not licensed | Plain explanation |

| Data | Becomes stale when [TA-6] |
|---|---|
| Official NAV | The scheme's expected publication time has passed. Next-morning schemes have their own rule |
| Disclosure | Older than 45 days, which also stops the iNAV (A-1) |
| Price, delayed feed | Source time is older than the declared delay plus 10 minutes, in market hours |
| Price of one stock | More than 30 minutes older than the newest price of the feed, or from an earlier day |
| iNAV | No successful calculation for 15 minutes in market hours |

A stale price is treated as unusable, so it lowers coverage. It is not quietly reused.

### 9.2 Failure behaviour

| Failure | Response |
|---|---|
| NAV source is down | Keep last NAV with its date, retry, alert if still missing at 11:00 next day |
| Source format changes | Reject the batch, keep old data, alert |
| Price feed fails | Stop producing estimates. Last one becomes stale. Never reuse old prices as new |
| Some prices missing | Lower coverage, then partial or withheld by the coverage bands |
| Previous official NAV missing or not licensed | Show the percentage only. Produce no rupee value |
| Corporate action unresolved | Treat that security as unpriced |
| Official NAV corrected | Add a revision, recalculate dependent results, keep the earlier accuracy result as superseded |
| Calculation fails for one scheme | Record it and continue with the others |
| Database is down | API returns 503. Nginx may serve a recently cached page or response, within its original expiry |
| Licence ends or is disputed | Operator switch stops publishing at once. Cached copies expire within 60 seconds |

### 9.3 Estimate record

Every estimate stores: calculation time, oldest and newest price times, provider, disclosure ID and date, base NAV date if used, coverage, counts and weights of missing holdings, status, reasons and method version. An input fingerprint is not stored, because the price time and the disclosure revision already identify the input. Exact input prices are kept as long as the licence allows, so an old estimate can be explained.

## 10. API principles

- Base path `/api/v1`. Public endpoints accept `GET` only.
- **Decimals are JSON strings**, such as `"nav": "104.2310"`, so JavaScript cannot change them by rounding.
- Errors use the RFC 9457 problem format with a stable `code` and a request ID. The codes are in `API_DOCUMENTATION.md`.
- Lists use `page`, `size` (maximum 100) and an allow-list of `sort` fields.
- Official and indicative values never share a field name. The names are `officialNav` and `indicativeNav`.
- `Cache-Control` and `ETag` match the data: longer for history, up to 60 seconds for iNAV.

Illustrative response with **synthetic values**:

```json
{
  "data": {
    "schemeCode": "DEMO-001",
    "officialNav": { "value": "100.0000", "navDate": "2026-12-23" },
    "estimatedMovement": {
      "changePercent": "0.3214",
      "status": "PARTIAL",
      "coveragePercent": "92.10",
      "disclosureDate": "2026-11-30",
      "oldestPriceAt": "2026-12-24T05:15:00Z",
      "newestPriceAt": "2026-12-24T05:20:00Z",
      "calculatedAt": "2026-12-24T05:36:10Z",
      "methodologyVersion": "EQ-1"
    },
    "indicativeNav": { "value": "100.3214", "baseNavDate": "2026-12-23" }
  },
  "meta": {
    "demo": true,
    "sources": [{ "name": "Synthetic fixture", "delayMinutes": 15 }],
    "disclaimerCode": "INAV_STANDARD"
  }
}
```

The response as built has the quality fields in an object of their own, `basis`. [API_DOCUMENTATION.md](API_DOCUMENTATION.md#indicative-nav) describes it.

`officialNav` and `indicativeNav` are `null`, with a reason code, when no official NAV may be used. `estimatedMovement` is still returned.

The endpoint families in `INSTRUCTIONS.md` section 10 are the starting point for the API module.

## 11. Frontend

### 11.1 Structure

```
frontend/src/
├── app/          providers, router, layout, error boundary
├── features/     funds, nav, inav, holdings, performance, comparison,
│                 overlap, sectors, risk, market, accuracy, admin
├── components/   shared UI: DataStamp, StatusBadge, Disclaimer, DataTable, ChartFrame
├── lib/          API client, formatting, dates, query keys
└── test/         fixtures and helpers
```

A feature may use `components` and `lib`, but not another feature's internal files.

- **Server data:** TanStack Query. No global state library is needed.
- **Shareable state:** filters, selected funds and periods live in the URL.
- **Types:** generated from the backend's OpenAPI file, so contract changes fail the build.
- **Refresh:** the tracker polls every 60 seconds while estimates are being produced and the tab is visible. It stops after the day's last estimate.
- **Decimals:** strings are formatted for display. No financial result is calculated in the browser. Charts convert to numbers only to place pixels, and tooltips use the original string.
- **Shared estimate component:** one `IndicativeNavValue` component always renders the percentage, the rupee value if there is one, status, times, coverage and disclaimer. Pages cannot show an iNAV without them.
- **Charts:** Lightweight Charts for time series. Its Apache-2.0 licence and TradingView attribution notice must be followed. Weights and comparisons use simple HTML and SVG bars.

### 11.2 Routes

| Route | Page | Gate for real data |
|---|---|---|
| `/` | Dashboard, led by estimated movement | C, A for official NAV parts |
| `/funds` | Explore Mutual Funds | B for disclosed schemes, A for the full list |
| `/funds/:schemeCode` | Fund detail: overview | B, A for official NAV |
| `/funds/:schemeCode/performance` | Performance tab | A |
| `/funds/:schemeCode/holdings` | Holdings and changes tab | B |
| `/funds/:schemeCode/sectors` | Sectors tab | B, C for the contribution |
| `/funds/:schemeCode/estimate` | Indicative NAV and contribution tab | B and C, A for rupee values |
| `/funds/:schemeCode/risk` | Risk tab | A, D for benchmark metrics |
| `/amcs`, `/amcs/:amcId` | AMC list and detail | A |
| `/inav` | Indicative NAV Tracker | B and C, A for rupee values |
| `/performance` | Historical Performance | A |
| `/holdings` | Fund Holdings | B |
| `/compare?schemes=` | Fund Comparison, two to five | A and B |
| `/overlap?schemes=` | Stock Overlap, two to five | B |
| `/sectors?schemes=` | Sector Analysis, two to five | B |
| `/market` | Market Overview | A, C for movers |
| `/risk` | Risk & Analytics | A |
| `/accuracy` | iNAV Accuracy | A, B and C |
| `/methodology`, `/methodology/:topic` | Methods and education | none |
| `/data-sources`, `/disclaimer`, `/privacy` | Sources and legal | none |
| `/admin/*` | Operator pages, loaded separately | admin login |
| `*` | Not found | none |

The menu has the 11 items from `INSTRUCTIONS.md` section 7, with the tracker renamed as proposed in A-3. The server tells the app which features are enabled. A hidden menu item is only a convenience: the API enforces every gate.

**Search engines.** A single-page app is weaker for search discovery than server rendering. The MVP uses real URLs, page titles, descriptions and a sitemap. Pre-rendering fund pages is reconsidered if search traffic becomes a goal.

## 12. Security

### 12.1 Public and admin separation

| | Public | Admin |
|---|---|---|
| Path | `/api/v1/**` | `/api/v1/admin/**` |
| Methods | `GET` only | As needed |
| Identity | None | Named operator |
| Session | No cookie | Server session in a `Secure`, `HttpOnly`, `SameSite=Strict` cookie |
| CSRF | Not applicable | Required |
| Rate limit | Per IP | Stricter, with login throttling |
| Data exposed | Approved DTO fields | Job, mapping and audit data, never secret values |

Two separate Spring Security filter chains apply these rules. Anything not explicitly allowed is denied, and tests check every route.

### 12.2 Admin controls

- There is no sign-up or password-reset page. The first operator is created by a one-time command that reads environment variables.
- Passwords use Argon2id or bcrypt. A time-based one-time code (TOTP) is required before production.
- Roles: `VIEWER` reads operations data, and `OPERATOR` can also change it.
- Production admin access is limited to a VPN or an IP allow-list.
- Every change is written to an append-only audit log: who, what, when, before and after. Secrets are left out.

**As built on 2026-12-26, in Module 18:**

- Accounts are made by the command in [OPERATIONS.md](OPERATIONS.md#admin-accounts). Passwords use bcrypt. One-time codes are required everywhere except in the `local` profile, and their secrets are encrypted.
- Three filter chains: public addresses, people with a session, and scripts with the shared token from the environment. The token cannot sign in or record rights, and the audit log names it `token`.
- The account is read again on every request, so a change or a disabled account takes effect at once.
- Provider settings are shown as present or missing. The provider in use and all credentials can be changed only on the server.
- Not in the application: the IP allow-list and the storage of security logs, which are in `deploy/` since Module 20.
- With several instances, sessions would need shared storage (D-12). The next check and the application figures are those of one instance.

### 12.3 Main threats

| Threat | Control |
|---|---|
| Malicious uploaded spreadsheet | Size and type limits, macros never run, protected XML and ZIP parsing, no original filename used as a path |
| Tricking the server into calling other hosts | Provider hosts are an allow-list in configuration. Operators cannot enter URLs |
| Bulk copying of licensed data | Rate limits, page limits, no bulk export |
| Injection and cross-site scripting | Parameterised queries, sort allow-list, React escaping, Content Security Policy |
| Leaked secrets | Environment or secret manager, log redaction, secret scanning in CI |
| Vulnerable dependencies | Lock files, automated update and vulnerability checks |

Security logs are kept for a rolling 180 days in India, following a cautious reading of the [CERT-In directions](https://natlawreview.com/article/cyber-security-india-revamps-rules-mandatory-incident-reporting-allied-compliances), until Q-8 is answered.

**Credentials.** This module needs none, so `credentials.md` is not created now. When an integration needs one, its module adds a placeholder to `credentials.md` (kept out of Git) and to the matching `.env.example`.

## 13. Key decisions

| # | Decision | Alternatives | Why, and what it costs | Reconsider when |
|---|---|---|---|---|
| D-1 | Modular monolith | Microservices; unstructured monolith | One team, one deployment, easy transactions. Boundaries need test enforcement | A module needs separate scaling or ownership |
| D-2 | PostgreSQL only | PostgreSQL with TimescaleDB; NoSQL | Handles the expected volume with less to operate. Large tables may need partitions later | Measured queries miss NF-1 after indexing |
| D-3 | No Redis | Redis cache | HTTP caching and stored results are enough for one instance | A measured bottleneck, or several instances needing shared state |
| D-4 | Polling | Server-sent events; WebSockets | Source data changes every few minutes at most. Polling is simple and cacheable | A licensed feed and a user need both call for updates under 10 seconds |
| D-5 | 5-minute refresh, starting with delayed prices | 5-minute snapshots; real-time feed | The engine accepts any feed. NSE lists ₹1.2 lakh a year for 15-minute delayed, ₹4.2 lakh for 5-minute snapshots and ₹29.2 lakh for real time. Charvit accepted delayed data on 2026-12-24. The estimate trails the market by at least 15 minutes | Users need fresher data and Charvit sets a budget |
| D-6 | One estimate per scheme, applied to plans | Calculate for every plan | Less work and consistent results. Needs correct scheme-to-plan grouping | Plans are found to hold different portfolios |
| D-7 | Decimal strings in JSON | JSON numbers | Protects precision. The client must format strings | Not expected |
| D-8 | Rights checks in code | Written policy only | Prevents accidental publication. Adds setup work for each source | Not expected |
| D-9 | Flyway | Liquibase | Plain SQL is easy to review. Rollback is by a new migration | Another database must be supported |
| D-10 | Database job leases | ShedLock; Quartz | No extra dependency, and gives job history. We must test the lease logic well | Scheduling becomes complex |
| D-11 | SPA with Vite | Next.js server rendering | Matches the approved stack and separates frontend from API. Weaker search discovery | Search becomes a main channel |
| D-12 | Server session for admin | JWT in the browser | Easy to revoke, nothing readable by scripts. Sessions end when a single instance restarts | Several instances are needed |
| D-13 | Nginx | Caddy; cloud gateway | Built-in rate limiting and caching. Certificates need a renewal tool | The host provides these services |
| D-14 | Operator upload for disclosures first | Automatic download from every AMC | Rights and formats are not known. More manual work at first | An AMC's rights and format are confirmed |
| D-15 | Percentage estimate works without an official NAV | Require a NAV for every estimate | The core can launch without AMFI rights. Users see no rupee value until Gate A opens | Not expected |
| D-16 | Spring JDBC for stock prices | JPA | Every write is a bulk upsert, which JPA does not express well. JPA remains open for other modules | Not expected |

## 14. Development, testing and deployment

### 14.1 Versions

Checked on 2026-12-24. Exact versions are pinned in project setup after a compatibility build.

| Tool | Proposal | Reason |
|---|---|---|
| Java | 21 LTS | Installed, and within the Java 17 to 27 range [supported by Spring Boot 4.2](https://docs.spring.io/spring-boot/system-requirements.html) |
| Spring Boot | 4.2.x (4.2.1 is on Maven Central) | Current line |
| Module tests | Spring Modulith 2.2.x, test scope | Built against Spring Boot 4.2. Checks boundaries and cycles |
| OpenAPI | springdoc v3 | [Required for Spring Boot 4](https://github.com/springdoc/springdoc-openapi). Behaviour with 4.2 must be tested |
| Build | Maven wrapper | Maven is installed, and the wrapper fixes the version. Spring Boot's parent POM manages library versions, and one application needs none of Gradle's extra flexibility |
| PostgreSQL | 17, latest patch, in Docker | Matches the installed major version |
| Node.js and npm | 24 LTS and npm 11 | Installed |
| React, Vite, React Router | 19.3, 8.4, 8.5 | Current on npm. Router 8 needs Node 22.22 or later and React 19.2.7 or later |
| **TypeScript** | **6.0.x, not 7** | typescript-eslint 8.77 accepts only versions below 6.1. [TypeScript 7 support is still open](https://github.com/typescript-eslint/typescript-eslint/issues/12518) |
| Tailwind CSS, TanStack Query | 4.3, 5.108 | Current on npm |
| Vitest, Playwright | 5.1, 1.66 | Current on npm |

**Built in Module 4:** `eslint-plugin-jsx-a11y` 6.10 does not list ESLint 10 yet, so `frontend/package.json` overrides that limit. ESLint 9 is no longer supported.

`openapi-typescript` 7.13 declares support for TypeScript 5 only. Setup must test it with TypeScript 6 and choose another generator if it fails.

### 14.2 Local environment

- Work in `C:\dev\FundPulse`, not OneDrive.
- `compose.yaml` runs PostgreSQL on port **5433**, because the installed server uses 5432.
- Backend runs on 8080 and Vite on 5173, with `/api` proxied so that no cross-origin setup is needed.
- Docker Desktop must be running for the database and Testcontainers.

| Profile | Data | Adapters |
|---|---|---|
| `local` | Synthetic, demo banner on | Fixtures |
| `test` | Small hand-checked fixtures | Fixtures and stub HTTP servers |
| `staging` | Synthetic, demo banner on, otherwise configured like `prod` | Fixtures |
| `prod` | Real, rights required | Only approved ones |

`staging` and `prod` both include the `hosted` settings: JSON logs, no API description pages, and a database URL that must be set. `prod` refuses to start with simulated prices, before it connects to anything.

Proposed repository layout:

```
FundPulse/
├── backend/      Maven project, backend_details.md, .env.example
├── frontend/     Vite project, frontend_details.md, .env.example, e2e/
├── docs/         the project documents from INSTRUCTIONS.md section 12
├── deploy/       Nginx, Compose file and scripts for a server
├── compose.yaml
├── README.md, INSTRUCTIONS.md
└── credentials.md   (ignored by Git)
```

### 14.3 Tests

| Level | Covers |
|---|---|
| Unit | Calculators with hand-checked examples, boundaries and missing data |
| Module | Boundary rules and services |
| Integration | Repositories, migrations and leases on real PostgreSQL with Testcontainers |
| Adapter | Saved synthetic files, malformed input, timeouts, retries |
| API | Contracts, validation, security for every route |
| Frontend | Components and all data states |
| End to end | Journeys J1 to J8 and accessibility checks |

GitHub Actions runs build, lint, tests, secret scan and dependency checks on each pull request. Live providers are never called in CI.

### 14.4 Deployment

```mermaid
flowchart LR
    PR["Pull request"] --> CI["CI checks"] --> IMG["Versioned images"]
    IMG --> ST["Staging<br/>synthetic data"]
    ST -->|"manual approval"| PRD["Production<br/>licensed data only"]
```

**Proposal:** one Linux server in an Indian region, running Nginx and the application in containers, with a managed PostgreSQL service if the budget allows **[TA-7]**. This is the smallest setup that meets the targets. Its cost is brief downtime during releases and server failure, which 99.5% availability allows for.

**As built on 2026-12-26, in Module 20:** the files are in `deploy/`, and [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md) describes them. Nothing is deployed.

- The host, budget and domain are not chosen. Prices are in the guide.
- Images are built on the server from a commit, without a registry.
- Nginx gets its certificates itself, with its ACME module, so D-13's renewal tool is not needed.
- Nginx shares only the costly answers, for 10 seconds, and never shows older ones when the application is down. This is less than sections 3 and 9.2 allow.
- PostgreSQL runs in a container by default. A managed service needs only other settings.
- Backups are encrypted, stored away from the server and restored in a test before launch.
- Releases that change the schema must work with the previous application version, so an application rollback is safe.
- Health checks cover the app and database. A provider failure lowers freshness status, but does not make the app unhealthy.
- Structured logs carry request and job IDs. Alerts cover failed jobs, stale data, low coverage, error rate, disk space and backup failure.

Deployment, purchases and enabling a real provider each need Charvit's explicit approval.

## 15. Technical assumptions

| ID | Assumption | Validate in |
|---|---|---|
| TA-1 | `com.fundpulse` is an acceptable package name | Project setup |
| TA-2 | 16-digit decimal arithmetic with `HALF_EVEN` is enough | Financial methodology |
| TA-3 | About 500 eligible schemes with 60 holdings each. These are sizing figures, not a count | Data-source module |
| TA-4 | Batch and row thresholds in section 6 | First ingestion module |
| TA-5 | Job times in section 7 | First month of operation |
| TA-6 | Freshness limits in section 9.1 | Ingestion and iNAV modules |
| TA-7 | One application server meets early traffic | Load test before launch |

## 16. Main risks

| Risk | Effect | Response |
|---|---|---|
| Price licence does not cover public derived estimates | The core feature cannot launch | Ask NSE first and before buying; compare BSE and authorised vendors; research-only launch is a fallback for Charvit to decide |
| AMFI refuses or delays permission | Percentage estimates only, and no published accuracy | Ask early; look for an equivalent licensed source |
| Disclosures are old | Larger errors for active funds | Show the date, limit age, validate on index funds first, publish errors |
| AMC file formats differ | Slow ingestion work | Operator upload, one parser at a time, start with a few AMCs |
| Wrong ISIN, plan or corporate-action mapping | Wrong estimate that looks plausible | Quarantine, move limits, withhold when unresolved |
| Closing auction moves the final price | Intraday estimate differs from the close | Separate final estimate using official closing prices |
| New major library versions | Tool conflicts | Compatibility build before feature work |
| Regulations change | Features may need to stop | Dated rules, per-feature switches, regular review |

## 17. Coverage of the module request

| Requested | Where |
|---|---|
| 1. MVP requirements | Requirements, sections 1 to 3 |
| 2. Functional and non-functional requirements | Requirements, sections 5 to 7 |
| 3. User journeys | Requirements, section 4 |
| 4. System context and components | Sections 2 and 3 |
| 5. Modular-monolith boundaries | Section 4.1 |
| 6. Frontend architecture and routes | Section 11 |
| 7. Backend packages and modules | Section 4 |
| 8. Provider adapter strategy | Section 5 |
| 9. Ingestion and scheduling | Sections 6 to 8 |
| 10. Freshness and failures | Section 9 |
| 11. Public and admin security | Section 12 |
| 12. Development and deployment | Section 14 |
| 13. Decisions and trade-offs | Section 13 |

## 18. Next step

The next module is **project setup**. Nothing was set up or coded in this module.
