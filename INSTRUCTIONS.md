# FundPulse - Permanent Project Instructions

# Part A --- Permanent Project Instructions

## 1. Product purpose

FundPulse helps people research, explore, compare, and monitor Indian
mutual funds using public fund information, official NAV history,
publicly disclosed holdings, market data obtained through appropriately
licensed sources, and transparent analytics.

The key differentiator is an **Indicative Intraday NAV (iNAV)
estimate**. It estimates possible intraday movement using the latest
eligible disclosed portfolio and sufficiently fresh market prices for
underlying assets.

FundPulse is an information and analytics product. It is not a
transaction platform, portfolio manager, personal investment tracker, or
personalized financial adviser.

## 2. Non-negotiable product scope

### Public features in scope

-   Mutual fund and AMC discovery.
-   Fund categories and scheme details.
-   Official NAV and historical NAV.
-   Clearly labelled indicative intraday NAV estimates.
-   Historical performance and benchmark comparisons.
-   Publicly disclosed fund holdings and dated portfolio snapshots.
-   Estimated stock-level contribution to fund movement.
-   Fund-to-fund comparison.
-   Stock overlap between mutual funds.
-   Historical disclosed portfolio changes.
-   Sector allocation and sector analytics.
-   Market overview and fund/category rankings.
-   Risk and performance analytics.
-   iNAV estimation history, reconciliation, and accuracy reporting.
-   Public educational explanations of financial metrics and
    methodology.
-   Admin-only tools for ingestion operations, data-provider
    configuration, and system maintenance.

### Explicitly out of scope --- never implement

Do not create, propose, reserve for later, or include in the
architecture:

-   My Portfolio or My Investments.
-   Personal investment tracking or investor accounts.
-   Personal investment amounts, units, purchase prices, or cost basis.
-   Personal P&L, XIRR, realized/unrealized gains, or individual
    returns.
-   Personal asset allocation or personal portfolio analytics.
-   Personal transaction, SIP, purchase, or redemption history.
-   Bank, broker, demat, or investment-account integrations.
-   Personal financial records or portfolio uploads/imports.
-   Personalized investment recommendations or suitability assessments.

Do not create database tables, APIs, frontend routes, navigation items,
backend modules, tests, documentation sections, or roadmap items for
these excluded capabilities.

**No public user registration or login is required.** Public research
pages should be accessible without an account. Admin authentication is
allowed only for authorized operational and configuration functions. Any
optional fund-level watchlist or fund alert must not require or store
personal financial information; do not build it unless separately
approved.

## 3. Core functional areas

1.  **Dashboard / Market Overview:** market status, category
    performance, estimated fund movers, sector summaries, data freshness
    and provider health.
2.  **Fund Explorer:** search, filters, sorting, pagination, scheme and
    AMC details.
3.  **Official NAV:** latest published NAV, NAV date, historical NAV
    series and source.
4.  **Live NAV Tracker:** official NAV and indicative estimate shown
    separately, timestamps, estimated movement, data coverage and
    freshness.
5.  **Fund Detail:** fund overview, NAV, performance, holdings, sector
    allocation, contribution analysis, risk and benchmark information.
6.  **Historical Performance:** absolute returns, CAGR, rolling returns,
    benchmark comparisons and charts, using appropriate official
    historical data and total-return methodology where needed.
7.  **Holdings:** dated disclosed holdings, weights, available
    quantities, sectors, cash/debt allocations where supported, and
    historical snapshots.
8.  **Stock Contribution:** estimated positive/negative contributors and
    transparent assumptions.
9.  **Fund Comparison:** compare up to five funds on comparable metrics
    and disclose category/benchmark differences.
10. **Stock Overlap:** common holdings and weights across selected
    funds; this is fund-to-fund analysis, not investor portfolio
    exposure.
11. **Portfolio Disclosure Changes:** compare dated disclosures; never
    describe them as real-time trading by a fund manager.
12. **Sector Analytics:** sector weights, changes, concentration and
    estimated contribution.
13. **Risk Analytics:** volatility, Sharpe, Sortino, alpha, beta,
    drawdown, tracking error and concentration, with calculation periods
    and explanations.
14. **iNAV Accuracy:** reconcile stored estimates with later official
    NAV observations and report estimation error and coverage.

## 4. Financial-data integrity rules

These rules are mandatory.

### Official NAV versus indicative NAV

-   **Official NAV** is the NAV published by the AMC or an authorized
    official source. Preserve the source value and its applicable date.
-   **Indicative NAV (iNAV)** is a model estimate based on available
    market prices and the latest eligible disclosed portfolio.
-   Never overwrite, alter, or relabel official NAV as iNAV.
-   Never present iNAV as official, exact, guaranteed, executable, or
    the price at which an investor can transact.
-   Display a clear disclaimer wherever iNAV appears:\
    "Indicative NAV is an estimate, not the official NAV published by
    the AMC. It is not a transaction price or a guarantee of the NAV
    applicable to any purchase or redemption."

### Holdings and freshness

-   Fund holdings are disclosed periodically; they are not necessarily
    live.
-   Always show the portfolio disclosure date.
-   Show market price timestamps and market-data source.
-   Show the last iNAV calculation time.
-   Show coverage: the portion of relevant portfolio exposure for which
    usable prices/data were available.
-   Identify missing, stale, suspended, or unmapped holdings.
-   Never silently treat missing prices as zero.
-   Never claim "live" or "real-time" when data is delayed, stale,
    sampled, or otherwise limited.

### Calculation methodology

A simple equity approximation may begin with:

`Estimated contribution = disclosed portfolio weight × underlying stock return`

This is only a conceptual approximation. Do not describe it as a
complete NAV calculation.

Before production use, investigate and document relevant treatment of: -
Cash and cash equivalents. - Debt and money-market instruments. -
Derivatives and hedges. - Foreign assets and FX. - Accrued income and
expenses. - Assets and liabilities. - Corporate actions. - Portfolio
changes between disclosure and calculation. - Outstanding units and
applicable valuation rules. - Category-specific valuation and pricing
rules.

Start with domestic equity funds only. Expand to other categories only
after separate methodology and validation.

### Accuracy and historical records

-   Store each estimate with its calculation timestamp, source price
    timestamps, holdings disclosure date, coverage, missing-data details
    and methodology version.
-   When the corresponding official NAV becomes available, reconcile the
    estimate using a clearly defined comparable timestamp/convention.
-   Report absolute and percentage error with methodology and
    limitations.
-   Do not claim accuracy or validation unless calculations and tests
    have actually been run.

### Returns and risk

-   Use official historical NAV for historical performance.
-   Handle IDCW distributions appropriately; use a suitable total-return
    approach when comparing performance.
-   Define observation frequency, period, annualization convention,
    benchmark and risk-free-rate assumptions for risk metrics.
-   Do not compare incomparable categories without a clear warning.
-   Explain assumptions and missing-data limitations.

## 5. Data sources, licensing, and compliance

Potential research starting points: - AMFI: https://www.amfiindia.com/ -
NSE: https://www.nseindia.com/ - BSE: https://www.bseindia.com/ - SEBI:
https://www.sebi.gov.in/ - AMC websites and official portfolio
disclosures. - Official benchmark/index providers. - Licensed
market-data providers.

Before selecting any provider, verify and document: - Exact data fields
available. - API or file availability and documentation. - Update
frequency and latency. - Historical coverage. - Pricing and free-tier
limits. - Rate limits. - Commercial use rights. - Display and
redistribution rights. - Attribution requirements. - Retention
restrictions. - Technical limitations and reliability.

Never invent APIs, endpoints, prices, provider capabilities, or
licensing rights. Do not assume that publicly viewable or free data may
be commercially redistributed. Do not scrape in violation of terms. Mark
unverified facts as unverified and provide source links for current
claims.

Research relevant Indian regulatory and compliance obligations,
including whether any planned analytics, commentary, or distribution
model triggers registration, licensing, or other obligations. Do not
assume an informational label automatically removes regulatory
requirements. This document is not legal advice; obtain qualified review
before public launch.

## 6. Recommended technical direction

Treat these as defaults to validate in the architecture phase, not as
permission to add unnecessary complexity.

### Frontend

-   React.
-   TypeScript.
-   Vite.
-   Tailwind CSS.
-   React Router.
-   TanStack Query for server state.
-   Lucide React icons.
-   TradingView Lightweight Charts or another suitable chart library,
    subject to licensing and product fit.
-   Vitest and React Testing Library.
-   Playwright for end-to-end tests.

### Backend

-   Java 17 or a currently supported LTS version selected and documented
    at project kickoff.
-   Spring Boot version compatible with the selected Java version.
-   Spring Web.
-   Spring Data JPA / Hibernate.
-   Bean Validation.
-   Spring Security for admin-only endpoints.
-   Spring Scheduler for controlled ingestion/calculation jobs.
-   Swagger/OpenAPI.
-   JUnit 5, Mockito, Spring Boot Test and Testcontainers.

### Data and operations

-   PostgreSQL.
-   Flyway or Liquibase; select one and use it consistently.
-   Redis only where caching or coordination has a measured use case.
-   Docker for reproducible local development.
-   Git and GitHub.
-   Environment variables / secret manager for credentials.
-   Structured logs and health checks.

Begin as a **modular monolith**. Do not introduce microservices, Kafka,
Kubernetes, WebSockets, or other infrastructure unless a demonstrated
requirement justifies them. Use polling or server-sent events only if
the product needs them and the chosen data/hosting model supports them.

## 7. Suggested frontend navigation

-   Dashboard
-   Explore Mutual Funds
-   Live NAV Tracker
-   Historical Performance
-   Fund Holdings
-   Fund Comparison
-   Stock Overlap
-   Sector Analysis
-   Market Overview
-   Risk & Analytics
-   iNAV Accuracy

Do not add personal portfolio or investment navigation.

## 8. Suggested backend functional boundaries

-   Fund Master
-   Official NAV
-   Market Data
-   Holdings and Disclosures
-   Indicative NAV Engine
-   Performance Analytics
-   Fund Comparison
-   Stock Overlap
-   Sector Analytics
-   Risk Analytics
-   Market Overview
-   Data Ingestion
-   iNAV Reconciliation
-   Admin and Configuration

Keep clear separation between controllers, services/domain logic,
repositories, entities, DTOs, mappers, validation, configuration,
scheduled jobs and provider adapters.

## 9. Database design principles

Potential public-data entities/tables, subject to the approved ERD:

-   amcs
-   fund_categories
-   mutual_fund_schemes
-   fund_nav_history
-   fund_intraday_estimates
-   stock_master
-   stock_prices
-   fund_holdings
-   fund_historical_holdings / disclosure snapshots
-   fund_benchmarks
-   fund_performance
-   fund_expense_ratios
-   fund_aum_history
-   data_providers
-   data_ingestion_logs
-   fund_estimation_accuracy
-   market_holidays
-   sector_master
-   fund_manager_history, only if reliable source data exists

The schema must support source provenance, timestamps, data quality,
historical snapshots, idempotent ingestion and methodology versions.

Do not add personal-user investment or portfolio tables. Admin
identity/authorization tables may exist only if needed for admin access.

## 10. API conventions

-   Version public APIs, e.g. `/api/v1`.
-   Use DTOs rather than exposing persistence entities.
-   Validate inputs.
-   Use consistent error response structures.
-   Add pagination and sorting for large result sets.
-   Document units, currencies, dates, time zones, timestamps and
    nullable fields.
-   Include data source and freshness metadata where relevant.
-   Keep public research APIs read-only.
-   Protect ingestion, provider configuration and maintenance endpoints
    as admin-only.
-   Never add personal portfolio or transaction endpoints.

Possible public endpoint families (finalize during API design): -
`/api/v1/funds` - `/api/v1/amcs` - `/api/v1/funds/{schemeCode}/nav` -
`/api/v1/funds/{schemeCode}/nav/history` -
`/api/v1/funds/indicative-nav` -
`/api/v1/funds/{schemeCode}/indicative-nav` -
`/api/v1/funds/{schemeCode}/holdings` -
`/api/v1/funds/{schemeCode}/holdings/history` -
`/api/v1/funds/{schemeCode}/performance` -
`/api/v1/funds/{schemeCode}/risk-metrics` - `/api/v1/funds/compare` -
`/api/v1/funds/overlap` - `/api/v1/sectors` -
`/api/v1/market/overview` -
`/api/v1/funds/{schemeCode}/estimation-accuracy`

These are examples, not finalized contracts. Design and approve API
contracts before implementation.

## 11. Code quality and implementation standards

For all code:

-   Use clear, descriptive names.
-   Follow SOLID where appropriate; avoid ceremony and overengineering.
-   Keep business logic out of controllers and React components.
-   Keep calculation logic deterministic and independently testable.
-   Use decimal-safe types for financial values (e.g. Java
    `BigDecimal`); define scale and rounding rules explicitly.
-   Avoid floating-point arithmetic for money/NAV calculations unless
    there is a documented reason and controlled conversion.
-   Store timestamps consistently (prefer UTC instants) and render them
    in the user's/local market context with explicit time zone.
-   Define currency and units explicitly.
-   Do not hardcode secrets, API keys, URLs that vary by environment, or
    provider credentials.
-   Use configuration and environment variables.
-   Add validation and meaningful error messages.
-   Avoid duplicated logic.
-   Use database migrations for schema changes.
-   Add indexes based on actual query patterns.
-   Add logs without leaking secrets.
-   Never fabricate external data in production paths.
-   Mock provider data only in clearly labelled development/test
    fixtures.
-   Do not mark TODOs as completed.
-   Do not claim code compiles or tests pass unless you actually ran
    them and report the result.

### Backend standards

-   Use layered architecture: controller → service/domain →
    repository/provider adapter.
-   Define DTOs for API contracts.
-   Use `BigDecimal` for financial arithmetic.
-   Define rounding/scale rules in the methodology.
-   Use transactions appropriately.
-   Make ingestion idempotent.
-   Handle provider timeouts, retries, rate limits and partial failures.
-   Avoid overlapping scheduled jobs.
-   Keep provider-specific parsing behind adapters.
-   Test financial calculations with hand-checked examples.
-   Secure admin endpoints and leave public read-only endpoints
    accessible.

### Frontend standards

-   Use TypeScript strictly; avoid `any`.
-   Build reusable components and feature-based folders.
-   Use TanStack Query or an approved consistent approach for API state.
-   Keep URL query parameters for shareable search/filter state where
    useful.
-   Handle loading, empty, stale, partial and error states.
-   Display data timestamps and disclaimers near estimates.
-   Use accessible labels, keyboard support and responsive layouts.
-   Format INR, percentages, dates and large numbers consistently.
-   Do not fabricate charts or market values; use explicit demo fixtures
    only in demo mode.
-   Do not imply a value is live when it is not.

## 12. Required project documentation

Maintain these files and update them as the project evolves:

-   `README.md`
-   `PRODUCT_REQUIREMENTS.md`
-   `SYSTEM_ARCHITECTURE.md`
-   `DATABASE_SCHEMA.md`
-   `API_DOCUMENTATION.md`
-   `FINANCIAL_CALCULATIONS.md`
-   `DATA_SOURCES.md`
-   `TESTING_STRATEGY.md`
-   `DEPLOYMENT_GUIDE.md`
-   `DEVELOPMENT_PROGRESS.md`
-   `REGULATORY_AND_COMPLIANCE.md`

`DEVELOPMENT_PROGRESS.md` must record completed work, changed files,
commands run, test results, known issues, decisions and the next
approved task.

## 13. Required response format for every development module

For each module, Claude must provide:

1.  **Goal:** What this module delivers.
2.  **Scope:** Included and explicitly excluded work.
3.  **Dependencies:** What must already exist.
4.  **Design:** Architecture and decisions.
5.  **File plan:** Exact files to create or modify.
6.  **Implementation:** Complete code for the approved scope.
7.  **Explanation:** Explain important classes, components and
    decisions.
8.  **Commands:** Exact commands to install, run, migrate and test.
9.  **Tests:** Tests added and actual execution results.
10. **Manual verification:** Step-by-step acceptance checks.
11. **Documentation:** Files updated.
12. **Risks and limitations:** Especially data, licensing and financial
    assumptions.
13. **Completion checklist:** Mark each item complete, incomplete or
    blocked.
14. **Next module:** State the next module, but do not start it.

Do not dump the entire application in one answer. Do not silently expand
scope. If requirements are ambiguous, make and document a safe, reversible, well-reasoned assumption. Ask one focused question only when no safe decision is possible.

## 14. Autonomous execution and decision-making

- Complete the entire task in the current module without pausing for routine user input, confirmation, or approval. Do not ask the user to choose between ordinary technical alternatives.
- When information is missing or a requirement is mildly ambiguous, make the safest, most maintainable, industry-standard decision that fits this document and the existing repository. Record the decision, rationale, assumptions, and alternatives considered in the relevant documentation and `DEVELOPMENT_PROGRESS.md`.
- Prefer a working, tested, maintainable implementation over a plan that waits for the user. Do not leave avoidable TODOs, partial scaffolding, or placeholder business logic when the task can reasonably be completed.
- Do not compromise module quality to move faster. Preserve correctness, security, financial-data integrity, accessibility, maintainability, documentation, and meaningful automated tests. Run the relevant checks and fix failures within the module before declaring it complete. Report anything genuinely blocked accurately.
- Work only on the module prompt currently submitted. Finish that module fully, then stop and report the next module; do not automatically begin another module unless the user submits it. This is sequencing, not a reason to leave the current module incomplete.
- Ask a question only when a decision is genuinely impossible to make safely from the available information. Do not ask for credentials; use documented placeholders as described below.
- Explicit authorization is still required before irreversible/destructive actions, spending money, subscribing to paid services, deploying to production, enabling data redistribution without verified rights, or taking actions that require legal/regulatory approval. Complete all safe local development and preparation work without waiting.

## 15. Credentials and configuration placeholders

- Whenever development requires an API key, password, token, database credential, signing key, or other secret that is not available, create or update a root-level `credentials.md` immediately. Do not pause development to request it.
- In `credentials.md`, record each required credential's purpose, provider/service, environment variable name, where/how it must be obtained, and a clearly marked placeholder such as `REPLACE_WITH_PROVIDER_API_KEY`. Never invent a real credential.
- Create or update `.env.example` (or the stack-appropriate example configuration) with matching placeholder variable names. Ensure real `.env` files and `credentials.md` are excluded from version control where appropriate; commit only the placeholder documentation and example configuration.
- Never place actual secrets in source code, frontend bundles, logs, screenshots, tests, documentation, or committed files. Never echo secrets in responses. Load real values only from local environment variables or a suitable secret manager.
- If a credential is optional for local development, provide a safe mock/test mode and complete the module using it. Clearly label mock data and never present it as real market/fund data. If a live integration cannot be verified without credentials, complete its adapter, validation, error handling, tests, and setup documentation; mark only the live connectivity check as blocked.
- Keep `credentials.md` current as new providers or environments are introduced. Do not store actual passwords, API keys, tokens, private keys, or other secret values in it.

## 16. Development workflow and module boundaries

-   Work on only one module at a time.
-   Read this `INSTRUCTIONS.md` before every new module.
-   Inspect the existing repository before proposing file changes.
-   Preserve established naming, architecture and conventions unless a
    change is justified.
-   Do not overwrite existing work without explaining why.
-   At the end of each module, summarize changed files and tests.
-   Finish the current module completely, then stop. Start another module only when I submit its prompt.
-   If a module reveals a necessary architecture change within its scope, make the smallest safe change and document the rationale. For broad, destructive, or cross-module changes, complete safe preparatory work and clearly identify any action that genuinely requires authorization.
-   Never skip tests or documentation to move faster.
-   Prefer small, reviewable commits.

------------------------------------------------------------------------

# Part C --- Standard Prompt Header for Every Future Claude Session

If I give you a task that is not one of the module prompts above, apply
this header:

> Read `INSTRUCTIONS.md` first. Treat it as the permanent product scope
> and engineering standard for FundPulse. Inspect the existing
> repository before changing code. Work only on the task I explicitly
> approved. Do not implement personal portfolios, personal investments,
> transactions, SIPs, personal P&L, XIRR, bank/broker/demat
> integrations, or public user registration. Do not invent financial
> data, API capabilities, provider pricing, licensing rights, or test
> results. Preserve existing work, explain every meaningful change,
> provide complete code and exact commands, run relevant tests, update
> documentation and `DEVELOPMENT_PROGRESS.md`, and complete the current
> module without waiting for routine user input. Make and document safe
> technical decisions. Stop after the current module; do not start another
> module unless I submit its prompt. Create/update root `credentials.md`
> and `.env.example` with placeholders for any missing credentials; never
> ask me to provide secrets or commit real secrets.

# Part D --- Definition of Done

A module is complete only when:

-   Its agreed scope is implemented.
-   No excluded functionality has been introduced.
-   Code follows the approved architecture and conventions.
-   Required database migrations are included.
-   API contracts and validation are documented.
-   Loading, error, empty and stale-data states are handled where
    applicable.
-   Financial assumptions and limitations are documented.
-   Relevant tests are added and actually executed.
-   Exact run/test commands are provided.
-   Documentation and development progress are updated.
-   Known issues and incomplete work are disclosed.
-   The current module is complete and documented; user review is needed only before choosing/starting a subsequent module.

**Always build FundPulse incrementally. Correctness, data transparency,
licensing and maintainability are more important than shipping a large
number of features quickly.**


## 17. Required project structure and change documentation

Maintain the following documentation files in the project root/repository. Create them if they do not exist; preserve and update existing content rather than replacing useful history.

```text
FundPulse/
├── backend/
│   └── backend_details.md
├── frontend/
│   └── frontend_details.md
├── credentials.md
└── INSTRUCTIONS.md
```

The actual source-code layout may use conventional nested application directories (for example, `backend/src/...` and `frontend/src/...`). The two folders above are also the homes of their respective change-log documents.

### Backend change log — `backend/backend_details.md`

For every backend update, append a dated entry recording:
- Functional behavior added, changed, or fixed.
- Technical implementation changes, including architecture, services, APIs, database/schema/migrations, ingestion, calculations, jobs, security, dependencies, and configuration as applicable.
- Affected files/components and API/data-contract changes.
- Tests actually executed and their observed results.
- Decisions, assumptions, risks, limitations, and follow-up work.

### Frontend change log — `frontend/frontend_details.md`

For every frontend update, append a dated entry recording:
- Functional behavior and user-facing UI/UX changes.
- Technical implementation changes, including pages, components, routing, state management, API integration, charts, styling, accessibility, dependencies, and build configuration as applicable.
- Affected files/components and API/data-contract changes.
- Responsive/accessibility considerations.
- Tests actually executed and their observed results.
- Decisions, assumptions, risks, limitations, and follow-up work.

### Mandatory update discipline

- Update the relevant change log(s) in the same task as the implementation; do not defer documentation to a later module.
- If a change spans frontend and backend, update **both** files and explain the end-to-end functional flow and corresponding technical contract.
- If a module changes only one side, update that side's log and explicitly state in the other side's log only when a cross-layer impact or intentional non-change needs recording; do not create misleading entries.
- Preserve a chronological history by appending entries. Do not delete or rewrite previous entries unless correcting a clearly identified factual error; explain the correction.
- Include a concise change-log summary in the module completion report.
- Never claim implementation, test execution, or test success that did not happen.
- Keep credentials and secret values out of both logs. Record environment-variable names/placeholders only and refer to root `credentials.md`.

## 18. Credentials and configuration tracking

Whenever a feature or integration requires credentials, create or update the root `credentials.md` during the same development task. Also provide safe placeholders in the appropriate `.env.example` file(s), such as `backend/.env.example` or `frontend/.env.example` when relevant.

For each required credential, document its purpose, environment-variable name, where/how an authorized operator obtains it, which application component uses it, and whether it is required for local development, staging, or production. Use obvious placeholders such as `REPLACE_WITH_PROVIDER_API_KEY`; never invent or store actual secret values. Never commit `.env` files containing real secrets. Prefer environment variables or a secrets manager, and ensure secrets are excluded from version control.

If credentials are not needed for a module, do not create fake credential entries; state that none were required in the module report.
