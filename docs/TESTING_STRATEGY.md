# FundPulse: Testing Strategy

What is tested, how to run it, what the review of Module 19 (2026-12-26) found, and what is still open. The deployment files have their own checks, listed in [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md#what-was-rehearsed). All test data is invented. **No real provider file has ever been read, and nothing here says how accurate the estimates are for real funds.**

## Levels

| Level | Tools | What it proves |
|---|---|---|
| Calculations | JUnit 5, AssertJ | Formulas, rounding and missing data, with examples worked out by hand |
| Backend with a database | Spring Boot Test, Testcontainers with PostgreSQL 17 | Migrations, SQL, jobs, rights, API answers and errors. H2 is not used, because it behaves differently |
| Module boundaries | Spring Modulith | Modules use only the public parts of each other |
| Components | Vitest, React Testing Library | Formatting, states and forms |
| Journeys | Playwright with Chromium, axe | Pages, keyboard, themes, phone widths and WCAG 2.2 AA rules, with invented API answers |
| Review by hand | Throwaway scripts, not in the repository | Load, hostile input, outages, two servers and an independent recalculation. Repeat before a launch |

## Commands

Docker must be running for the backend.

```bash
cd backend
./mvnw test                                                    # everything
./mvnw test "-Dtest=OfficialNavIntegrationTest"                # one class
./mvnw test "-DargLine=-Duser.timezone=Pacific/Kiritimati"     # server clock 14 hours ahead of UTC

cd frontend
npm ci
npx prettier --check .
npx eslint . --max-warnings 0
npx tsc -b
npx vitest run
npx playwright test --trace off
npm audit
```

The same commands run on GitHub for each push to `main` and every Monday, together with a check for known vulnerabilities, a search for secrets and a check of the deployment files (`.github/workflows/ci.yml`).

The order of the backend tests differs between computers, so a test must not rely on what another one left. To check this: `./mvnw test -Dsurefire.runOrder=random -Djunit.jupiter.testmethod.order.default='org.junit.jupiter.api.MethodOrderer$Random'`.

On 2026-12-27 the backend tests ran on Windows for the first time, in another order again. `NsePricesIntegrationTest` left rows behind that two tests of `OfficialNavIntegrationTest` counted. It now cleans up after each test, and all 709 passed. The tests run in UTC like the application, set by `argLine` in `backend/pom.xml`.

If Playwright has no browser of its own, set `PLAYWRIGHT_CHROMIUM_PATH` to an installed Chromium. After a failure, run only the failed class again until it passes, then everything once.

## Where each area is covered

| Area | Tests |
|---|---|
| Returns and risk | `ReturnMathTest`, `PeriodReturnTest`, `RollingReturnsTest`, `GrowthOf100Test`, `RiskMathTest`, `RiskCalculatorTest`, `FallsTest` |
| Estimate and contributions | `EquityMethodTest`, `ContributionsTest`, `SectorMovementsTest`, `IndicativeNavIntegrationTest` |
| Accuracy | `ReconcilerTest`, `AccuracyStatisticsTest`, `AccuracyServiceTest`, `AccuracyIntegrationTest` |
| Overlap, sectors, comparison | `OverlapCalculatorTest`, `PortfolioChangesTest`, `SectorProfileTest`, and the matching integration tests |
| Provider failure, stale data | `AmfiNavSourceTest`, `NseSnapshotPriceSourceTest`, `NsePricesIntegrationTest`, `FreshnessCalculatorTest`, `StockPriceOperationsIntegrationTest` |
| Missing holdings and prices | `EquityMethodTest`, `HoldingsIntegrationTest`, `OverlapIntegrationTest` |
| Holidays and time zones | `FreshnessCalculatorTest`, `MarketOverviewIntegrationTest`, `IndicativeNavIntegrationTest`, and the run in another time zone |
| Corporate actions | `EquityMethodTest`, `SecurityEventsTest`, `OverlapIntegrationTest` |
| Duplicate files, overlapping jobs | `OfficialNavIntegrationTest`, `HoldingsIntegrationTest`, `StockPriceOperationsIntegrationTest`, `EstimateJobTest` |
| Validation and errors | `FoundationIntegrationTest`, `ApiExceptionHandlerTest`, and each integration test |
| Admin access and secrets | `AdminIntegrationTest`, `AdminSettingsTest`, `OneTimeCodeTest`, `ProductionSafetyTest` |
| Shared answers | `SharedResultTest`, `AccuracyServiceTest`, `MarketOverviewIntegrationTest` |
| Phone layout and accessibility | All of `frontend/e2e` |

## Results of the review, 2026-12-26

Linux, 4 processor cores, Java 21, Node 22, Chromium.

| Check | Result |
|---|---|
| Backend before any change, `mvn -B test` | 696 run, 0 failed |
| Backend after the first five fixes, in two halves at the same time | 707 run, 0 failed |
| The same in the time zone `Pacific/Kiritimati` | 707 run, **1 failed**: `SharedResultTest`. The cause was defect 6 and not the time zone |
| Backend on the final code, in `Pacific/Kiritimati`, in two halves | **708 run, 0 failed** |
| Frontend, `npx vitest run`, also with `TZ=America/Los_Angeles` | 326 run, 0 failed, both times |
| Browser, `npx playwright test --trace off` | 229 run, 0 failed. A first start failed completely because the path of the browser was not set |
| Formatting, lint, types, build | Clean |
| `npm audit` | 0 known vulnerabilities |
| Search for secrets in all files and the history of Git | Only test values and placeholders |

The frontend was not changed in this module, so its results are for the final code.

### Measurements

On a temporary database with 1,900 invented funds, 13,300 plans, 2.1 million NAVs, 760,000 estimates, 750,000 stock prices and 366,000 holdings. The clients and the database ran on the same machine, so the figures compare before and after. They do not predict the speed of a real server.

| Check | Result |
|---|---|
| Independent recalculation in Python, without shared code: returns, yearly returns, standard deviation, maximum drawdown, estimates of 60 funds | 140 comparisons, 0 differences |
| 1,295 requests with hostile or malformed input | 60 answers of 500 before the fixes, 0 after |
| 20 visitors on the accuracy overview | 8 answers a second before, 3,320 after |
| 40 visitors on the accuracy list of funds | Before: 27 of 89 answers were 503, and other pages failed too. After: 3,150 a second, no errors |
| 20 visitors on other addresses, answers a second | Market overview 2,000, fund 950, performance 650, estimate 575, search 112, comparison 85 to 96, **risk of 100 funds 22** |
| Fund page beside 40 visitors on the risk of 100 funds | Median 1.55 s, no errors |
| Estimates of 500 funds | 1.9 s, no failures |
| Two servers on one database for 66 price runs, one of them killed | Each file and estimate stored once, no overlapping runs, the other server went on |
| Database stopped under load | 503 on all four addresses tried, and 200 again by itself after it returned |
| Built pages with the real backend, 360 px dark and 1440 px light | 54 page views: no accessibility violations, sideways scrolling or script errors |

No missing index was found. The slowest query reads the accuracy results, about 0.1 s on average, and is now shared between visitors.

## Defects

### Fixed

| | Severity | Defect | Fix |
|---|---|---|---|
| 1 | High | The accuracy pages worked everything out for each visitor. About 40 at once used all database connections, and the whole site answered 503 | One calculation for all visitors, kept for 30 seconds. Those who wait hold no connection |
| 2 | Medium | After a corrected or late NAV, the next NAV kept its old mark for a change above 20%. Returns then showed a wrong warning, or none | The next NAV is compared again. `V14` repairs stored marks. NAVs and returns themselves were right |
| 3 | Medium | Text in an address that is not UTF-8 gave 500 and a long error in the log each time | 400 |
| 4 | Medium | While the database restarted, requests gave 500 instead of 503 | 503 |
| 5 | Low | A character with the number 0 in a username or pause reason gave 500 | 400 |
| 6 | Low | A request at the exact moment a shared calculation ended could start it again | It takes the finished result |

Each fix has a test. For 2 and 6, the tests were also seen to fail without the fix.

### Closed in Module 20

Findings 1 to 4 and 6 of the review, on 2026-12-26. They were tried on the hosted setup, not on a public server.

| | Finding | Solution |
|---|---|---|
| 1 | No limit per visitor | Limits in Nginx, stricter for the heavy addresses. Another visitor is not affected |
| 2 | Anyone could reach the admin sign-in | Allow-list in Nginx. Without an entry nobody gets in |
| 3 | Java libraries not checked | 0 known vulnerabilities in 112 packages, with Trivy and with the OSV list of 7,427 Maven advisories. The second check was first seen to find an old Log4j and POI |
| 4 | No security headers for the pages | Strict Content Security Policy and others. 241 browser tests against the hosted pages without a violation |
| 6 | Tests run only by hand | GitHub Actions |

### Open, most important first

| | Priority | Finding | What to do |
|---|---|---|---|
| 5 | **Before launch** | No real file of a provider has been read | Test each adapter with real files as soon as permission is given |
| 7 | Medium | Prices and estimates are never deleted. Estimated growth is 7 GB a year for prices and 2.5 GB for estimates | Decide how long to keep them, which also depends on the licence |
| 8 | Medium | The risk of 100 funds reads the whole NAV history of each | Read only the chosen period, or allow fewer funds |
| 9 | Low | 429 at the sign-in has no `Retry-After` | Add it |
| 10 | Low | An address such as `/%00` gets the web server's HTML page instead of the usual error format | Accept |
| 11 | Low | Accuracy results whose permission ends can be seen for up to 90 more seconds: 30 in the application and 60 in browsers | Accept, or shorten `fundpulse.accuracy.keep-for` |

## Not tested

- Firefox, Safari, real phones and real screen readers.
- Real provider files, a real network to a provider, and real corporate actions. No source is approved.
- Load over hours, and a real server, domain and certificate.
- An outside security review.
