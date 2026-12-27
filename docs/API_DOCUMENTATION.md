# FundPulse: API

Public endpoints accept `GET` only and need no account. The [operator endpoints](#operator-endpoints) need a sign-in or a token. Every other route is refused. With the backend running locally, the full contract is at `/swagger-ui.html`.

- Prices are in INR, as decimal strings. Percentages are in percent, as decimal strings with 4 decimals.
- Times are UTC instants. `tradeDate` is the date in IST.
- Errors use one format, described below.
- A missing value is `null`, never zero.

## Errors

Every error is an RFC 9457 body with the type `application/problem+json`:

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "size must be less than or equal to 100.",
  "code": "VALIDATION_FAILED",
  "requestId": "f5f1b04f-e079-4f28-abbd-3fc98c005ad8",
  "errors": [{ "field": "size", "message": "must be less than or equal to 100" }]
}
```

| `code` | Status | Meaning |
|---|---|---|
| `VALIDATION_FAILED` | 400 | An input is not valid. Only this code has `errors` |
| `INVALID_REQUEST` | other 4xx | The request could not be read or handled, for example text that is not UTF-8 or contains the character with the number 0 |
| `SIGN_IN_REQUIRED` | 401 | Only for operator addresses: nobody is signed in, the session has ended, or the sign-in was refused |
| `ACCESS_DENIED` | 403 | The address or method is not public |
| `NOT_FOUND` | 404 | The address or the requested item does not exist |
| `METHOD_NOT_ALLOWED` | 405 | Another method is needed |
| `TOO_MANY_REQUESTS` | 429 | Too many requests from one address, answered by the web server with `Retry-After`. Or too many sign-ins at the same moment. The limits are in [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md#web-server-rules) |
| `SERVICE_UNAVAILABLE` | 503 | The database is not available or is restarting. Try again later |
| `INTERNAL_ERROR` | 5xx | A fault in FundPulse. The cause is only in the server log |

Codes are stable. `title` and `detail` may be reworded. An address that is not valid HTTP, such as `/a%zz`, is refused by the web server itself with an HTML page.

`requestId` is also in the `X-Request-Id` header of every response, and in the server's log lines for that request. A client may send its own ID of 8 to 64 letters, digits and hyphens.

## Successful responses

New endpoints return `data`, `page` for lists, and `meta`:

| Field | Meaning |
|---|---|
| `data` | The result |
| `page` | `number` (from 0), `size` and `totalElements`. Left out when the result has no pages |
| `meta.demo` | `true` when any of the data is invented. Clients must show a demo banner |
| `meta.sources` | `name`, `attribution` and `delayMinutes` of each source |
| `meta.disclaimerCode` | The disclaimer to show, or `null` |

## Health

`GET /actuator/health/liveness` says whether the application runs. `GET /actuator/health/readiness` also needs the database. Both return only a status. Old prices do not make the application unhealthy.

## Funds

No fund list is loaded yet, so these return empty lists. Only data whose source has display rights is returned. When rights end, answers cached for up to 60 seconds are the last ones shown.

### `GET /api/v1/funds`

| Parameter | Default | Meaning and limits |
|---|---|---|
| `q` | none | Up to 100 characters. Every word must be in the fund or AMC name, or the text must be one complete scheme code or ISIN. Letter case does not matter |
| `amc`, `category` | all | Up to 50 codes each, comma-separated. More codes widen the result |
| `plan` | all | `DIRECT` or `REGULAR` |
| `option` | all | `GROWTH`, `IDCW` or `BONUS` |
| `status` | all | `ACTIVE`, `MERGED` or `CLOSED`. A fund without a known status matches none of them |
| `sort` | `NAME` | `NAME`, `AMC` or `CATEGORY`. Funds without a category are last in both directions |
| `direction` | `ASC` | `ASC` or `DESC` |
| `page` | 0 | 0 to 100000 |
| `size` | 25 | 1 to 100 |

The list has one entry per scheme. `plans` holds only the plans that fit `plan`, `option` and a searched code or ISIN. One plan must fit all of them.

| Field | Meaning |
|---|---|
| `name` | Scheme name |
| `amc` | `code` and `name` |
| `category` | `code`, `group`, `name`, `validFrom` and `validTo`, or `null` |
| `benchmark` | Name, or `null` when unknown or not permitted |
| `structure` | `OPEN_ENDED`, `CLOSE_ENDED`, `INTERVAL` or `null` |
| `status`, `statusAsOf` | Both `null` when no source states the status |
| `mergedInto` | Name of the fund it was merged into, or `null` |
| `launchDate` | Date or `null` |
| `sourceAsOf` | Date of the edition of the source |
| `plans[]` | `schemeCode`, `plan`, `option`, `planText`, `optionText`, `isin` and `isinReinvestment`. All but `schemeCode` can be `null`. The two texts are the source's own words |

### `GET /api/v1/funds/{schemeCode}`

The same fields for the fund that the code belongs to, with all its plans. 404 when it is unknown or may not be shown.

### `GET /api/v1/funds/{schemeCode}/nav`

The latest official NAV of one plan. Never an estimate. 404 when the fund is unknown or may not be shown.

| Field | Meaning |
|---|---|
| `schemeCode`, `currency` | The plan, and always `INR` |
| `officialNav` | `null` when none was received or it may not be shown |
| `officialNav.value` | Rupees per unit, exactly as published, as a string |
| `officialNav.navDate` | The day the NAV applies to |
| `officialNav.corrected` | `true` when the source changed the value after first publishing it |
| `officialNav.sourcePublishedAt` | When the source says it last changed its file, or `null` |
| `officialNav.receivedAt` | When FundPulse first received this value |
| `expectedNavDate` | The latest trading day whose NAV should have arrived. A day's NAV is expected by 11:00 IST on the next day |
| `late` | Whether the NAV is older than that. `null` when there is no NAV or the calendar does not cover the date |

`late` uses one rule for all funds. Closed funds, and funds that publish later, are also reported as late.

### `GET /api/v1/funds/{schemeCode}/nav/history`

| Parameter | Default | Limits |
|---|---|---|
| `from`, `to` | no limit | Days such as `2026-12-24`, both included. `from` must not be after `to` |
| `page` | 0 | 0 to 100000 |
| `size` | 25 | 1 to 100 |

A list of the `officialNav` objects above, newest first, with the current value of each day. Days without a published NAV are missing, never filled in.

### `GET /api/v1/funds/{schemeCode}/nav/series`

For charts: `navDate` and `value` of every published NAV, oldest first and without pages. `from` and `to` work as above.

## Historical performance

Returns from official NAVs only. [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md) defines every figure, period and reason. `methodologyVersion` is `PERF-1`, and `meta.disclaimerCode` is always `PAST_PERFORMANCE`: say that past performance may or may not be sustained in future. An unknown or hidden scheme code gives 404.

`unavailableReason` is `null` when there is a result. Otherwise it is `NO_NAV`, `NOT_PERMITTED`, `PAYOUT_DATA_MISSING`, `OPTION_NOT_SUPPORTED`, `NOT_ENOUGH_HISTORY`, `NO_NAV_NEAR_START` or `NO_NAV_NEAR_END`.

### `GET /api/v1/funds/{schemeCode}/performance`

| Field | Meaning |
|---|---|
| `firstNavDate` | The first NAV that FundPulse has. It can be later than the launch |
| `endDate` | The latest NAV, or `null` |
| `unavailableReason` | Why the plan has no returns at all. `periods` is then empty |
| `periods[]` | `1D`, `1W`, `1M`, `3M`, `6M`, `1Y`, `3Y`, `5Y`, `10Y` and `SINCE_FIRST_NAV`, in this order |
| `benchmark` | Always `available: false` with `INDEX_DATA_NOT_LICENSED` for now |

| Field of a period | Meaning |
|---|---|
| `targetStartDate` | The day on which the period should start |
| `startNav`, `endNav` | `navDate` and `value` of the NAVs used, exactly as published |
| `days` | Calendar days between them |
| `returnPercent` | Over the whole period |
| `annualisedReturnPercent` | CAGR. `null` for periods up to one year |
| `includesLargeNavChange` | A NAV in the period is more than 20% away from the one before it |
| `unavailableReason` | Why this period has no return. Its other values are then `null` |

### `GET /api/v1/funds/performance`

`schemeCodes`: 1 to 100 codes, comma-separated. Repeated codes count once. Returns `endDate`, which is common to all, `warnings`, and `plans` in the order of the request. Each plan has `schemeCode`, `firstNavDate`, `unavailableReason` and `periods` as above, from `1W` to `10Y`.

`warnings` can have `DIFFERENT_CATEGORIES`, `DIFFERENT_PLANS` and `DIFFERENT_DATES`. They must be shown, because the returns are then not like-for-like.

### `GET /api/v1/funds/{schemeCode}/performance/rolling`

`window` is `1Y` (default), `3Y` or `5Y`. Returns `annualised` (`true` for 3Y and 5Y), `count`, `skipped`, `minimumPercent`, `medianPercent`, `maximumPercent`, `largeNavChanges` (days), and `returns` with `startDate`, `endDate` and `returnPercent`, oldest first and without pages.

### `GET /api/v1/funds/{schemeCode}/performance/daily`

`from`, `to`, `page` and `size` as for the NAV history. Each NAV, newest first, with `navDate`, `value`, `previousNavDate`, `returnPercent`, `largeNavChange` and `unavailableReason`. The NAV is also given when the change is not.

## Disclosed holdings

Portfolios that fund houses published for a past day. **They are not live positions.** Only selected fund houses are covered, and today there are none.

### `GET /api/v1/funds/{schemeCode}/holdings`

The latest portfolio, or the one of the day in `asOf` (`YYYY-MM-DD`). A day without a portfolio gives 404. All plans of a fund have the same portfolio.

| Field | Meaning |
|---|---|
| `currency` | `INR` |
| `disclosure` | `asOfDate` (the day the portfolio was held), `publishedOn` and `sourceUrl` (`null` when unknown), `receivedAt`, `revised`, `holdingCount`, `statedTotalPercent`. `null` when there is no portfolio |
| `unavailableReason` | `AMC_NOT_COVERED`, `NOT_PERMITTED` or `NOT_RECEIVED`. `null` when there is a portfolio |
| `latestAsOfDate` | The day of the latest portfolio, which can be later than the one shown |
| `ageDays` | Days since `asOfDate`, in India |
| `overdue` | `true` when the latest portfolio is older than 45 days |
| `summary` | `totalPercent`, `assetClasses` and `industries`, each with `name`, `weightPercent` and `holdings`. Sums of the known weights, not adjusted to 100%. `name` is `null` when unknown. `null` when the source does not allow calculations |
| `holdings` | Every line, largest weight first, without pages |

Each holding has:

| Field | Meaning |
|---|---|
| `name` | `null` when the file has only an ISIN |
| `isin`, `statedIsin` | The valid ISIN, and the file's text |
| `assetClass` | `EQUITY`, `FOREIGN_EQUITY`, `REIT_INVIT`, `DEBT`, `MONEY_MARKET`, `CASH`, `DERIVATIVE`, `MUTUAL_FUND`, `OTHER`, or `null` when not known |
| `section`, `industry`, `rating` | In the fund house's words |
| `quantity`, `marketValue` | Decimal text. The value is in rupees, on `asOfDate` |
| `weightPercent` | Percent of net assets with 4 decimals. Negative for payables and short positions. `null` when the file has no number, and `weightText` then has what it shows |
| `stockMatch`, `symbol` | See below. `symbol` only for `MATCHED` |

| `stockMatch` | Meaning |
|---|---|
| `MATCHED` | One stock in the price source has this ISIN |
| `UNMATCHED`, `AMBIGUOUS` | No stock has it, or several do |
| `NO_ISIN`, `INVALID_ISIN` | There is no usable ISIN |
| `NOT_CHECKED` | No price source may be shown |
| `NOT_APPLICABLE` | Not an Indian share |

### `GET /api/v1/funds/{schemeCode}/holdings/history`

The days with a portfolio, newest first, as `disclosure` objects. `page` and `size` (1 to 100, default 25).

### `GET /api/v1/funds/{schemeCode}/holdings/changes?from=2026-10-31&to=2026-11-30`

What differs between two disclosed portfolios. **These are differences between two dated files, not trades.** Method: `PORT-2`, section 3. Cached for 60 seconds.

`to` is the latest portfolio when left out, and `from` the one before `to`. 400 when `from` is not before `to`, 404 for an unknown code or a day without a portfolio.

| Field of `data` | Meaning |
|---|---|
| `methodologyVersion`, `schemeCode` | |
| `earlier`, `later` | The two `disclosure` objects, with `asOfDate`. `earlier` is `null` together with a reason |
| `unavailableReason` | As in [disclosed holdings](#disclosed-holdings), or `NO_EARLIER_PORTFOLIO`. `NOT_PERMITTED` also when the source does not allow calculations |
| `daysBetween` | Days between the two |
| `counts` | `change` and `holdings`, for all six kinds |
| `holdings` | One for each security, the largest changes first |
| `earlierUnmatched`, `laterUnmatched` | Lines without a valid ISIN: `name`, `statedIsin`, `assetClass`, `weightPercent` |
| `assetClasses`, `industries` | `change`, `name`, `earlierWeightPercent`, `laterWeightPercent`, `differencePoints` |

Each holding has the same five fields and `isin`, `earlierName` (only when clearly different), `assetClass`, `industry`, `earlierQuantity`, `laterQuantity`, `quantityChange` (`MORE`, `FEWER`, `SAME` or `null`, not adjusted for splits), `events` and `possiblySameAsIsin` (same company code, not confirmed by any source).

`change` is `NEW`, `REMOVED`, `INCREASED`, `DECREASED`, `UNCHANGED` (below 0.01 points) or `UNKNOWN` (a weight is not known). `differencePoints` is in percentage points, and `null` unless both weights are known.

`events` have `isin`, `kind` (`ISIN_CHANGED`, `MERGED`, `DELISTED`), `effectiveOn` and `successorIsin`. They are empty until a source is approved.

## Fund comparison

Two to five plans side by side, on the same dates. Methods: `PERF-1`, `RISK-1` and `PORT-2` in [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md). There is no score, order or best value, and the answer says nothing about what suits a person. Cached for 60 seconds.

### `GET /api/v1/funds/compare?schemeCodes=100001,100002`

| Parameter | Meaning |
|---|---|
| `schemeCodes` | 2 to 5 different scheme codes, comma-separated |
| `fields` | `OFFICIAL_NAV`, `RETURNS`, `RISK`, `PORTFOLIO`, `OVERLAP`, comma-separated. All when left out. A part that was not asked for is `null` |

| Situation | Answer |
|---|---|
| Fewer than 2 or more than 5 codes, a repeated code, a code that is not valid | 400 |
| A field that is not supported or not known | 400 with the reason, for example `cannot have AUM: NO_APPROVED_SOURCE` |
| Some codes are not known | 200. They are in `unknownSchemeCodes`, and the others are compared |
| No code is known | 404 |

| Field of `data` | Meaning |
|---|---|
| `fields`, `returnsMethodologyVersion`, `riskMethodologyVersion`, `portfolioMethodologyVersion` | What was compared, and how |
| `returnsEndDate` | The end of all returns. `null` without any |
| `warnings` | See below. They must be shown |
| `funds` | In the order of the request |
| `overlaps` | One for each pair |
| `unsupportedFields` | `AUM` and `EXPENSE_RATIO` (`NO_APPROVED_SOURCE`), `BENCHMARK_RETURNS` and `BENCHMARK_RISK` (`INDEX_DATA_NOT_LICENSED`), `RISK_ADJUSTED_RETURN` (`NO_APPROVED_SOURCE`) |

Each fund has `schemeCode`, `name`, `amc`, `category`, `benchmark` (the stated name), `plan`, `option`, `planText`, `optionText`, `ended` (closed or merged), and:

| Field | Meaning |
|---|---|
| `officialNav` | `navDate` and `value` in rupees, exactly as published. `null` when there is none |
| `returns` | `firstNavDate`, `unavailableReason`, and `periods` from `1W` to `10Y` with `startDate`, `endDate`, `returnPercent`, `annualisedReturnPercent`, `includesLargeNavChange` and `unavailableReason`, as in [historical performance](#historical-performance) |
| `risk` | `unavailableReason`, and `periods` with `period`, `startDate`, `endDate`, `standardDeviationPercent`, `maximumDrawdownPercent`, `includesLargeNavChange` and `unavailableReason`, as in [risk metrics](#risk-metrics) |
| `portfolio` | `asOfDate`, `ageDays`, `overdue`, `holdings` (lines), `holdingsWithoutWeight`, `securities`, `largestPercent`, `topTenPercent`, `equityWithoutIsinPercent`, `topHoldings` (up to 10) and `industries`. Without a portfolio, `unavailableReason` as in [disclosed holdings](#disclosed-holdings) |

Each overlap has `firstSchemeCode`, `secondSchemeCode`, `overlapPercent`, `unavailableReason` (`NO_PORTFOLIO` or `NO_SHARES`), `sameFund`, `commonStocks`, `commonStocksWithoutWeight`, and `largestCommonStocks` (up to 10) with `name`, `isin`, `firstWeightPercent` and `secondWeightPercent`.

| Warning | Meaning |
|---|---|
| `DIFFERENT_CATEGORIES`, `DIFFERENT_BENCHMARKS`, `DIFFERENT_PLANS`, `DIFFERENT_OPTIONS` | Known values differ |
| `UNKNOWN_DETAILS` | One of these is not known for at least one fund |
| `DIFFERENT_NAV_DATES` | The latest official NAVs are from different days |
| `DIFFERENT_RETURN_DATES` | For at least one period, the NAVs used are from different days |
| `DIFFERENT_HISTORY` | At least one period has a return for only some funds |
| `DIFFERENT_PORTFOLIO_DATES` | The portfolios are from different days |
| `DIFFERENT_INDUSTRY_NAMES` | The industries come from different fund houses, whose names need not match |
| `SAME_FUND` | Two of the plans belong to one fund |

### `GET /api/v1/funds/compare/growth?schemeCodes=100001,100002&period=MAX`

`schemeCodes` as above. `period` is `1Y`, `3Y`, `5Y` or `MAX` (default, the longest period that all share). Returns `methodologyVersion`, `period`, `startDate`, `endDate`, and `plans` with `schemeCode`, `unavailableReason`, `includesLargeNavChange` and `points`. Each point has `navDate` and `value`, oldest first, starting at `100.0000`. Unknown codes are left out.

## Stock overlap

### `GET /api/v1/funds/overlap?schemeCodes=100001,100002`

What the latest disclosed portfolios of two to five funds have in common. Public funds are compared with each other, never with anybody's own investments. Method: `PORT-2`. The figures equal those of the comparison. `schemeCodes`, errors and unknown codes as [above](#fund-comparison). Cached for 60 seconds.

| Field of `data` | Meaning |
|---|---|
| `methodologyVersion`, `unknownSchemeCodes` | |
| `warnings` | `DIFFERENT_PORTFOLIO_DATES`, `DIFFERENT_INDUSTRY_NAMES`, `SAME_FUND`. They must be shown |
| `funds` | In the order of the request: `schemeCode`, `name`, `amcName`, `categoryName`, `plan`, `option`, `planText`, `optionText`, `ended`, and `portfolio` as in the comparison, with `topFivePercent` and without `topHoldings` |
| `pairs` | One for each pair, see below |
| `sharedStocks` | Every Indian share in at least two portfolios: `isin`, `name`, `heldBy`, `events`, and `holdings` with `held` and `weightPercent` in the order of `funds`. A share that is held without a known weight has `held: true` and `null` |

| Field of a pair | Meaning |
|---|---|
| `firstSchemeCode`, `secondSchemeCode`, `sameFund` | |
| `overlapPercent`, `unavailableReason` | The sum, or `NO_PORTFOLIO` or `NO_SHARES` |
| `firstInCommonPercent`, `secondInCommonPercent` | Weight of the counted common shares in each fund |
| `commonStocks` | All of them, the largest shared weight first: `isin`, `name`, `firstWeightPercent`, `secondWeightPercent`, `sharedPercent` |
| `commonStocksWithoutWeight` | Common shares that are not in the sum, because a weight is not known |
| `sectorOverlapPercent`, `commonSectors` | The same over industry names. `null` when a portfolio names none |

## Sectors

Method: `SECT-1`, with the weights of `PORT-2`. Percentages are of net assets, on the day of each portfolio. A sector is the fund house's own industry name. Cached for 60 seconds.

### `GET /api/v1/funds/{schemeCode}/sectors`

404 for an unknown code.

| Field of `data` | Meaning |
|---|---|
| `methodologyVersion` | `SECT-1` |
| `portfolio` | The latest one: `asOfDate`, `ageDays`, `overdue`, `unavailableReason`, `sharesPercent`, `unnamedPercent` (shares without a sector), `sharesWithoutWeight`, `concentration` and `concentrationUnavailableReason` (`INDUSTRIES_INCOMPLETE` or `NO_SHARES`) |
| `portfolio.concentration` | `sectors` (how many have a name), `largestName`, `largestPercent`, `topThreePercent` |
| `earlierAsOfDate` | The portfolio before, or `null`. Then there are no changes |
| `sectors` | The largest first: `name` (`null` for shares without a sector), `weightPercent`, `earlierWeightPercent`, `change`, `differencePoints` |

For two dates of your choice, use [the changes](#get-apiv1fundsschemecodeholdingschangesfrom2026-10-31to2026-11-30). For the estimated contribution of each sector, use `industries` in [the contributions](#get-apiv1fundsschemecodeindicative-navcontributions).

### `GET /api/v1/funds/sectors?schemeCodes=100001,100002`

Two to five funds. Codes, errors and unknown codes as in the [comparison](#fund-comparison).

| Field of `data` | Meaning |
|---|---|
| `warnings` | `DIFFERENT_PORTFOLIO_DATES`, `DIFFERENT_INDUSTRY_NAMES`, `SAME_FUND`. They must be shown |
| `unknownSchemeCodes`, `funds` | In the order of the request |
| `sectors` | `name`, `weightPercents` in the order of `funds`, and `spreadPoints` |

`null` in `weightPercents` means that the portfolio does not name the sector. It must not be shown as 0%. `spreadPoints` is `null` unless every disclosed portfolio names it.

## Risk metrics

Method: `RISK-1`. Weekly returns of official NAVs, whole weeks only. The disclaimer about past performance must be shown. Cached for 60 seconds.

**No benchmark levels and no risk-free rate are loaded, because no source is approved.** Sharpe, Sortino, alpha, beta and tracking error therefore always have `value: null` and a reason.

### `GET /api/v1/funds/{schemeCode}/risk-metrics`

| Field of `data` | Meaning |
|---|---|
| `assumptions` | `methodologyVersion`, `returnFrequency` (`WEEKLY`), `periodsPerYear` (52), `riskFreeRateName` (`null` when none is in use) |
| `plan` | `schemeCode`, `firstNavDate`, `benchmark` (the stated name), `benchmarkAvailable`, `unavailableReason` (why there are no metrics at all) and `periods` |

Each of `periods` (`1Y`, `3Y`, `5Y`) has `period`, `startDate`, `endDate`, `expectedReturns`, `includesLargeNavChange`, `metrics` and `maximumDrawdown` (`percent`, `peakDate`, `lowDate`, and `recoveredDate`, which is `null` while the NAV is below the peak).

| Field of a metric | Meaning |
|---|---|
| `metric` | `STANDARD_DEVIATION`, `MAXIMUM_DRAWDOWN`, `SHARPE_RATIO`, `SORTINO_RATIO`, `ALPHA`, `BETA`, `TRACKING_ERROR` |
| `unit` | `PERCENT` or `RATIO` |
| `value` | 4 decimals, or `null` |
| `observations` | Weekly returns used, or NAVs for the maximum drawdown |
| `unavailableReason` | `BENCHMARK_UNKNOWN`, `BENCHMARK_DATA_MISSING`, `RISK_FREE_RATE_MISSING`, `PERIOD_TOO_SHORT`, `NOT_ENOUGH_HISTORY`, `TOO_MANY_GAPS`, `NOT_DEFINED` |

### `GET /api/v1/funds/risk-metrics?schemeCodes=100001,100002&period=3Y`

The same for 1 to 100 codes and one period (`1Y`, `3Y` or `5Y`), all with the same end date. `warnings` can have `DIFFERENT_CATEGORIES`, `DIFFERENT_PLANS`, `DIFFERENT_BENCHMARKS` and `LARGE_NAV_CHANGE`, and must be shown.

### `GET /api/v1/funds/{schemeCode}/risk-metrics/drawdown?period=3Y`

How far each NAV was below the highest one so far in the period. `available`, `maximumDrawdown` as above, and `falls` with `navDate` and `percent`, oldest first, zero or below.

## Indicative NAV

> Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or a guarantee of the NAV applicable to any purchase or redemption.

Clients must show this text wherever they show an estimate. `meta.disclaimerCode` is `INAV_STANDARD`. It is `INAV_UNVERIFIED` when estimates from real data are shown before their accuracy was checked, which happens only on one's own computer. Clients must then say so as well. The market endpoints do the same. The method is `EQ-1` in [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md). Answers may be cached for 30 seconds. An unknown scheme code gives 404.

### `GET /api/v1/funds/{schemeCode}/indicative-nav`

`data` has `estimate` and `holdings`, the Indian shares behind it.

| Field of `estimate` | Meaning |
|---|---|
| `schemeCode`, `methodologyVersion` | |
| `status` | `COMPLETE` (coverage of 95% or more), `PARTIAL` (85% or more), `WITHHELD` or `UNAVAILABLE` |
| `reason` | Why it is withheld or unavailable, otherwise `null` |
| `basis` | What it is based on. `null` when `UNAVAILABLE` |
| `estimatedMovement` | `changePercent` since the previous close, `fromPricedPercent` from shares with a price, and `assumedPercent` for the others. `null` without an estimate |
| `officialNav` | `value` and `navDate` of the official NAV that the rupee value starts from, as published. `null` when none was used. It is not always the latest one |
| `indicativeNav` | `currency`, `value` and `change`. `null` when there is only a percentage |
| `indicativeNavUnavailableReason` | `NO_NAV_OF_PREVIOUS_DAY`, `NAV_NOT_PERMITTED`, `PAYOUT_DATA_MISSING`, `OPTION_NOT_SUPPORTED` or `null` |

| Reason with `UNAVAILABLE` | Meaning |
|---|---|
| `CATEGORY_NOT_SUPPORTED` | The category is not approved for the method |
| `NOT_CALCULATED` | There is no estimate yet |
| `NOT_PERMITTED` | A source does not allow display and calculations |
| `NOT_RELEASED` | It uses real data, and the method has not passed its accuracy check |

The reasons with `WITHHELD` are in sections 1, 3 and 5 of the method.

| Field of `basis` | Meaning |
|---|---|
| `tradeDate`, `valuationAt`, `calculatedAt` | The session, the newest price time of the source, and when it was calculated |
| `freshness` | `CURRENT`, `DELAYED` or `STALE`. `STALE` means that newer prices should have arrived |
| `sessionEnded` | `true` for the last estimate of a session |
| `priceDelayMinutes` | How far the source is behind |
| `oldestPriceAt`, `newestPriceAt` | Of the prices that were used |
| `portfolioDate` | The day the holdings are from |
| `weightBasis` | `UPDATED` to the previous close, or as `DISCLOSED` |
| `coveragePercent` | Share of the equity with a usable price, rounded down |
| `equityPercent`, `cashPercent`, `otherPercent` | Of the portfolio. The last two are assumed not to move |
| `pricedHoldings`, `unpricedHoldings` | Numbers of shares |

Each item of `holdings` has `name`, `isin`, `symbol`, `weightPercent`, `price`, `priceAt`, `previousClose`, `changePercent`, `contributionPercent` (percentage points of the fund) and `problem`. With a `problem`, `contributionPercent` is `null`, and the other figures are what was found. The codes are in section 4 of the method. A withheld estimate still lists what was found for its shares. For contributions that are checked against the estimate, use the next endpoint.

### `GET /api/v1/funds/{schemeCode}/indicative-nav/contributions`

How much each share contributed to the latest estimate. Section 10 of the method defines the figures. `top` (1 to 25, default 5) is the length of the two top lists.

These are estimates from the portfolio of `estimate.basis.portfolioDate` and the available prices. They do not show what the fund manager holds, buys or sells now, and clients must not present them that way.

| Field | Meaning |
|---|---|
| `estimate` | As above, from the same moment as the contributions |
| `unavailableReason` | `null`, `ESTIMATE_UNAVAILABLE`, `ESTIMATE_WITHHELD`, or `NOT_RECONCILED` when the parts do not add up. With a reason, `totals` and `others` are `null` and the lists are empty, apart from `missing` |
| `totals` | See below |
| `topPositive`, `topNegative` | The largest rises and falls, each the largest first |
| `others` | `holdings` and `contributionPercent` of the priced shares in neither list |
| `contributions` | Every share with a usable price, from the largest rise to the largest fall |
| `missing` | Every share without one, the largest weight first |
| `industriesComplete` | Whether at least 95% of the shares by weight have a sector. If not, `industries` is empty |
| `industries` | By sector (`SECT-1`): `name`, `pricedHoldings`, `unpricedHoldings`, `weightPercent`, `pricedWeightPercent`, `contributionPercent` (`null` without any price) and `changePercent` (`null` when less than 85% of the weight has a price). Together with `assumedPercent` they add up to `totalPercent` |

| Field of `totals` | Meaning |
|---|---|
| `positivePercent`, `negativePercent` | Sums of the rises and of the falls |
| `assumedPercent` | For the shares without a usable price |
| `totalPercent` | The three together |
| `movementPercent` | The estimated movement |
| `differencePercent`, `tolerancePercent` | Total minus movement, and the largest difference allowed |
| `assumedChangePercent` | The average change of the priced shares, assumed for the others. 4 decimals |
| `missingWeightPercent` | Weight of the shares without a usable price. 4 decimals |

A share has `name`, `isin`, `symbol`, `disclosedWeightPercent` (as in the portfolio, `null` when not known), `weightPercent` (the one used), `price`, `priceAt`, `previousClose`, `changePercent`, `contributionPercent` and `problem`. In `missing`, `problem` is set and `contributionPercent` is `null`.

Contributions and totals are percentage points of the fund with 8 decimals, everything that is stored, so that they add up. Weights and changes have 4.

### `GET /api/v1/funds/indicative-nav?schemeCodes=100001,100002`

The `estimate` object of 1 to 100 plans, in the order of the request. If one code is unknown, the answer is 404.

### `GET /api/v1/funds/{schemeCode}/indicative-nav/history`

The estimates of one trading day, oldest first. `date` is `YYYY-MM-DD`, by default the latest day with estimates. `data` has `tradeDate`, `unavailableReason` and `estimates`, each with `valuationAt`, `status`, `changePercent` and `coveragePercent`. Times without an estimate are left out, never filled in.

## iNAV accuracy

Past estimates beside the official NAVs that were published later. The method is [`ACC-1`](FINANCIAL_CALCULATIONS.md#accuracy-of-the-indicative-nav-acc-1). Every answer has `meta.disclaimerCode` `INAV_STANDARD`, and `meta.demo` is `true` when the results come from invented data. Such results say nothing about real accuracy.

| Parameter | Values |
|---|---|
| `basis` | `LAST_INTRADAY` (default), the last estimate of each session, or `OFFICIAL_CLOSE`, the same method with official closing prices |
| `period` | `1M`, `3M` (default), `6M`, `1Y`, counted back from today in IST |
| `category` | Optional category code. Not for a single plan |
| `method` | Optional version of the estimate method, by default the one in use. Versions are never combined |

A value that is not allowed gives 400. Answers may be kept for 60 seconds. The application also keeps the figures over all funds and the list of funds for 30 seconds, so new results can take up to 90 seconds to appear.

### `GET /api/v1/estimation-accuracy`

Over all funds. Each fund counts with one plan.

```json
{
  "data": {
    "scope": {"estimateVersion": "EQ-1", "accuracyVersion": "ACC-1", "estimateVersions": ["EQ-1"], "basis": "LAST_INTRADAY", "period": "3M", "from": "2026-09-24", "to": "2026-12-24"},
    "unavailableReason": null,
    "summary": {
      "comparisons": 40, "days": 20, "funds": 2, "excluded": 1, "requiredDays": 20,
      "statistics": {
        "absoluteError": {"medianPercent": "0.1050", "meanPercent": "0.1050", "percentile95Percent": "0.1900", "largestPercent": "0.2000"},
        "noChangeError": {"medianPercent": "0.6100", "meanPercent": "0.6400", "percentile95Percent": "1.2000", "largestPercent": "1.3000"},
        "averageSignedErrorPercent": "-0.0050", "closerThanNoChangePercent": "95.0000",
        "averageCoveragePercent": "97.4000", "averagePortfolioAgeDays": "24.5"
      }
    },
    "groups": [{"group": "COVERAGE_COMPLETE", "summary": {}}],
    "days": [{"date": "2026-12-24", "compared": 2, "excluded": 0, "medianAbsoluteErrorPercent": "0.0356", "medianNoChangeErrorPercent": "0.3511"}],
    "exclusions": [{"reason": "ESTIMATE_WITHHELD", "count": 1}],
    "categories": [{"code": "equity-large-cap", "name": "Large Cap Fund"}]
  }
}
```

The values are invented, and `summary` in `groups` is shortened.

| Field | Meaning |
|---|---|
| `comparisons`, `excluded` | Funds times days, with and without a comparison |
| `statistics` | `null` when `days` is below `requiredDays`. The number of funds does not help |
| `absoluteError` | Sizes of the errors in percent of the official NAV, without their sign |
| `noChangeError` | The same for a forecast that the NAV does not change |
| `averageSignedErrorPercent` | Above zero when the estimates were too high on average |
| `groups` | `COVERAGE_COMPLETE`, `COVERAGE_PARTIAL`, `PORTFOLIO_UP_TO_15_DAYS`, `PORTFOLIO_16_TO_30_DAYS`, `PORTFOLIO_OVER_30_DAYS`. `summary` has the same fields as above |
| `days` | Oldest first. The medians are `null` when every fund was excluded |
| `exclusions` | `NO_ESTIMATE`, `ESTIMATE_NOT_NEAR_CLOSE`, `ESTIMATE_WITHHELD`, `SOURCE_NOT_PERMITTED`, `NO_BASE_NAV`, `NO_OFFICIAL_NAV`, `LARGE_NAV_CHANGE` |

| `unavailableReason` | Meaning |
|---|---|
| `NO_RESULTS` | No day has been compared in this period |
| `NOT_PERMITTED` | A right to show or derive the data is missing |
| `NOT_RELEASED` | The results use real data, and the estimate method is not released |
| `CATEGORY_NOT_SUPPORTED`, `PAYOUT_DATA_MISSING`, `OPTION_NOT_SUPPORTED` | Only for a single plan: no approved category, an IDCW option, or an option that is a bonus option or not known |

With a reason, the numbers are 0 and the lists are empty.

### `GET /api/v1/estimation-accuracy/funds?page=0&size=25`

A page of `schemeCode`, `fundName`, `amcName` and `summary`, sorted by name. There is no order by error. `size` is at most 100.

### `GET /api/v1/funds/{schemeCode}/estimation-accuracy`

One plan. `data` has `schemeCode`, `scope`, `unavailableReason`, `summary`, `groups`, `exclusions` and `results`, newest first:

```json
{
  "date": "2026-12-24", "exclusionReason": null, "withheldReason": null, "valuationAt": "2026-12-24T10:10:00Z",
  "comparison": {
    "indicativeNav": "50.2821", "officialNav": "50.3000", "baseNav": "50.1234", "baseNavDate": "2026-12-23",
    "estimatedChangePercent": "0.3167", "officialChangePercent": "0.3523",
    "signedError": "-0.0179", "absoluteError": "0.0179", "errorPercent": "-0.0356", "noChangeErrorPercent": "-0.3511",
    "coveragePercent": "94.7368", "weightBasis": "DISCLOSED", "portfolioDate": "2026-11-30", "portfolioAgeDays": 24
  }
}
```

NAVs and `signedError` are rupees per unit. An excluded day has an `exclusionReason` and `comparison` `null`. `withheldReason` is that of the estimate. An unknown code gives 404.

## Market overview

### `GET /api/v1/market/overview`

Everything the dashboard and the Market Overview page show, read at one moment. One request, about 36 kB before compression with 64 funds and a whole day. Every part says for itself why it has no data, and nothing missing is filled in.

| Field | Meaning |
|---|---|
| `createdAt` | When the answer was put together. It is at most 30 seconds older than the request |
| `session` | `date` in India, `state`, `opensAt`, `closesAt`, `endsAt` (end of the closing auction), `holiday` and `next` (`date`, `opensAt`). The times are `null` on a day without trading. `state` is `BEFORE_OPEN`, `OPEN`, `CLOSING_AUCTION`, `CLOSED`, `HOLIDAY`, `WEEKEND` or `UNKNOWN` |
| `notices` | Problems with the data, the most serious first: `kind`, and `funds` where it is about single funds |
| `estimates` | **Model estimates, never official.** See below |
| `categories` | **Past returns from official NAVs only.** `endDate`, and for each category its `funds` and `periods` from `1W` to `10Y` with `medianReturnPercent`, `annualised`, the `funds` that have a return, and `fundsWithLargeNavChange`. `unavailableReason` is `NO_NAV` or `NOT_PERMITTED` |
| `indices` | Closing levels of total return indices that funds name as their benchmark: `level`, `date`, `changePercent` since `previousDate`. Empty with `INDEX_DATA_NOT_LICENSED`, as it is today. There are never levels from during the day |
| `freshness` | `prices`, `officialNavs` (`newest`, `expected`, and the funds that are `upToDate`, `late` or `missing`) and `portfolios` (`newest`, `oldest`, `disclosed`, `overdue`, `missing`) |

`kind` is `PRICES_UNAVAILABLE`, `PRICES_STALE`, `ESTIMATES_STALE`, `ESTIMATES_NOT_RELEASED`, `FUNDS_WITHOUT_ESTIMATE`, `NAVS_LATE`, `PORTFOLIOS_OVERDUE` or `HOLIDAYS_UNKNOWN`.

`estimates` has:

| Field | Meaning |
|---|---|
| `unavailableReason` | `NO_SUPPORTED_FUNDS`, `NOT_CALCULATED`, `NOT_PERMITTED`, `NOT_RELEASED` or `null`. With a reason, `basis` is `null` and the lists are empty |
| `basis` | `tradeDate`, `valuationAt` (newest price), `calculatedAt`, `freshness`, `sessionEnded`, `priceDelayMinutes`, lowest and median coverage, and the oldest and newest portfolio behind the estimates |
| `funds`, `withoutEstimate` | How many are up, down, unchanged or without an estimate, and the reasons with their counts |
| `direction` | `MOSTLY_UP`, `MOSTLY_DOWN`, `MOSTLY_UNCHANGED`, `MIXED`, or `null` when all are withheld |
| `medianChangePercent`, `day` | The median fund, now and at each stored time of the day |
| `rises`, `falls` | Up to 10 funds each, with `changePercent`, `coveragePercent`, `complete`, `portfolioDate`, and `dayChangePercents` for the times of `day`. `null` there means that the fund had no estimate |
| `sectors` | `funds`, `fundsWithoutSectors` and `sectors` with `averageWeightPercent` and `changePercent`, the largest weight first. `changePercent` is `null` when too few of its shares have a usable price |

Definitions are in section 11 of `EQ-1` and section 10 of `PERF-1` in [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md). `meta.disclaimerCode` is `INAV_STANDARD`, and `categories.disclaimerCode` is `PAST_PERFORMANCE`. The header `Cache-Control: max-age=30, public` allows shared caches.

### `GET /api/v1/market/movers?category=equity-large-cap&limit=10`

The same lists for one category, or for all without `category`. `limit` is 1 to 50. `funds` is the number of funds with an estimate, and `day` the times that `dayChangePercents` belong to. An unknown category gives empty lists. A value in another form gives 400.

## Fund houses and categories

### `GET /api/v1/amcs` and `GET /api/v1/amcs/{code}`

`code`, `name`, `websiteUrl` (can be `null`) and `schemeCount`. The list is sorted by name and has no pages.

### `GET /api/v1/fund-categories`

`code`, `group`, `name`, `validFrom` and `validTo`, sorted by group and name. The list has no pages.

## Market data

The two endpoints below are older and keep their own shape, because the frontend already reads it.

### `GET /api/v1/market-data/status`

Returns the source of stock prices and their age:

| Field | Meaning |
|---|---|
| `demo` | `true` when prices are invented. Clients must show a demo banner |
| `source`, `attribution` | Provider name and the credit to display |
| `delayMinutes` | The provider's stated delay |
| `status` | `CURRENT`, `DELAYED`, `STALE` or `UNAVAILABLE` |
| `unavailableReason` | `PROVIDER_NOT_CONFIGURED`, `DISPLAY_RIGHTS_NOT_CONFIRMED`, `NO_PRICES_RECEIVED` or `null` |
| `message` | The same in words |
| `marketOpen` | Whether continuous trading is under way |
| `pricesAsOf` | Newest price time from the provider |
| `receivedAt` | When FundPulse received it |

### `GET /api/v1/market-data/prices`

| Parameter | Default | Limits |
|---|---|---|
| `symbols` | all | Up to 100 upper-case symbols, comma-separated |
| `page` | 0 | 0 to 100000 |
| `size` | 50 | 1 to 100 |

Returns `data`, `page` and `feed`. `feed` is the status object above. Each price has:

| Field | Meaning |
|---|---|
| `symbol`, `series`, `name`, `isin` | `isin` can be `null` |
| `currency`, `lastPrice`, `volume` | `volume` can be `null` |
| `tradeDate`, `priceAt` | The day in IST, and the provider's time of the price |
| `previousClose` | `null` when it is not known |
| `previousCloseSource` | `WITH_PRICE`: sent by the provider with the price. `END_OF_DAY`: the official close of the trading day before, not adjusted for corporate actions. Or `null` |
| `changePercent` | Change from `previousClose`, or `null` |
| `changeUnavailableReason` | `NO_PREVIOUS_CLOSE`, `POSSIBLE_CORPORATE_ACTION` (more than 20% away from an `END_OF_DAY` close, which a split or bonus issue would also cause) or `null` |
| `status` | As for the feed. `STALE` when the stock did not trade on the feed's latest day, or its price is more than 30 minutes older than the feed's newest one |

## Operator endpoints

They are not in the public API description. Every address under `/api/v1/admin` is closed, also one that does not exist. There are two ways in:

| | For people | For scripts |
|---|---|---|
| How | `POST /session`, then the cookie | Header `Authorization: Bearer <FUNDPULSE_ADMIN_TOKEN>` |
| Role | `VIEWER` can only use `GET`. `OPERATOR` can use everything | As `OPERATOR`, but without `/session` and without recording rights, which need the name of a person |
| Changes | Need the header `X-XSRF-TOKEN` with the value of the cookie `XSRF-TOKEN` | Need nothing more, because browsers never send this header by themselves |
| Without it | 401 `SIGN_IN_REQUIRED`, or 403 for a change without `X-XSRF-TOKEN` | 403 `ACCESS_DENIED` for a wrong token, or when none is configured |

[OPERATIONS.md](OPERATIONS.md#admin-accounts) says how accounts are made. These addresses serve the admin pages, so they can change together with them:

| Endpoint under `/api/v1/admin` | Purpose |
|---|---|
| `GET /session` | `account` with `username`, `role` and `sessionEndsAt`, or `null`. Open to everyone, and sets the `XSRF-TOKEN` cookie |
| `POST /session` | JSON with `username`, `password` and `code`. Every refusal is the same 401 |
| `DELETE /session` | Signs out |
| `GET /overview` | `problems` as `area` and `code`, and the state of `prices`, `navs`, `portfolios` and `estimates` |
| `GET /metrics` | Requests, memory, database and the runs of the last 24 hours |
| `GET /jobs` | Every job with its schedule, pause, last run and last success. `inputs` names the days it accepts |
| `POST /jobs/{job}/runs` | Starts a job, such as `FUND_DATA`. JSON with `tradeDate`, `from` or `to`, all optional |
| `PUT /jobs/{job}/schedule` | JSON with `paused`, and `reason` for a pause. Both price jobs are paused together |
| `GET /runs` | Runs of all jobs, newest first. `job`, `status`, `page` (0 to 100) and `size` (1 to 100) |
| `GET /rejected-data` | `kind` is `STOCK_PRICES`, `OFFICIAL_NAV` or `PORTFOLIO_DISCLOSURE`. With `page` and `size` |
| `POST /portfolio-files/{fileId}/runs` | Reads a stored portfolio file again. 400 when a later file has replaced it |
| `GET /providers` | Sources with rights, evidence, and the `state` of each setting: `SET`, `NOT_SET`, `MISSING`, `PLACEHOLDER` or `FILE_NOT_READABLE`. Never a value |
| `PUT /providers/{code}/rights` | JSON with all `rights`, `rightsEndOn` and `evidenceUrl` (`https`). Replaces what is recorded |
| `GET /audit-log` | Newest first, with `page` and `size` |

A started job answers 200 with `result`, `runId` and `message`. After 8 seconds the answer is `RUNNING`, and the run goes on. `BUSY` means that four such runs are active and nothing was started. The other results are those of each job below, and for estimates also `MARKET_CLOSED`, `MARKET_OPEN` and `NO_PRICES`.

The addresses below answer only when the run has ended.

### `POST /api/v1/admin/official-nav-runs`

Starts official NAV ingestion now, and answers when it has ended. That usually takes seconds, and up to about 9 minutes when the source does not answer. It also accepts a sign-in, like every address here.

```
curl -X POST -H "Authorization: Bearer $FUNDPULSE_ADMIN_TOKEN" http://localhost:8080/api/v1/admin/official-nav-runs
```

The status is 200 for every attempt, and `result` says how it went:

| `result` | Meaning |
|---|---|
| `SUCCEEDED` | The file was stored. Single rows may still be rejected |
| `PARTIAL` | The file was read, but none of its rows could be used |
| `FAILED` | Nothing was stored. `message` says why |
| `ALREADY_RUNNING` | Another run is in progress |
| `PAUSED` | Only in the history of the schedule. A run that an operator starts ignores a pause |
| `NOT_PERMITTED` | The right to store the source's data is not recorded. Nothing was fetched |
| `NO_PROVIDER` | `FUNDPULSE_NAV_PROVIDER` is `NONE` |

`runId`, `accepted`, `rejected` and `message` give the details. `runId` is `null` when nothing was started.

### `POST /api/v1/admin/portfolio-disclosures`

Stores a fund house's public portfolio file. [Data sources](DATA_SOURCES.md) says what must be set up first.

| Form field | Meaning |
|---|---|
| `provider` | The source, as in `disclosure_source` |
| `file` | `.xls` or `.xlsx`, up to 10 MB |
| `sourceUrl` | Optional. The `https` page where the file was published. It is shown publicly |
| `publishedOn` | Optional. When it was published, `YYYY-MM-DD` |

```
curl -H "Authorization: Bearer $FUNDPULSE_ADMIN_TOKEN" -F provider=EXAMPLE_PORTFOLIOS -F file=@portfolio.xlsx -F publishedOn=2026-12-08 http://localhost:8080/api/v1/admin/portfolio-disclosures
```

`result` is `SUCCEEDED`, `PARTIAL` (a portfolio was refused, or none was found), `FAILED`, `ALREADY_RUNNING`, `NOT_PERMITTED` (the right to store is not recorded) or `NOT_SUPPORTED` (the source has no format). `portfolios` lists what was stored, with `change` as `ADDED`, `REVISED` or `UNCHANGED`. `issues` lists the problems with `sheet`, `row`, `reason` and `source`. The file is kept even when it cannot be read. When two uploads differ for the same day, the newer upload is shown.

### `GET /api/v1/admin/estimation-accuracy`

The same answer as the public one in `accuracy`, also before the release, by default for `1Y`. `releaseCheck` has `released`, `days`, `requiredDays` (60), `enoughDays` and `medianBeatsNoChange` (`null` without statistics). It decides nothing by itself, and with `meta.demo` `true` it is no evidence.

### `POST /api/v1/admin/reconciliation-runs?from=2026-12-07`

Compares finished days now. Without `from` it looks at the last 10 trading days, and `from` can be at most 366 days back. The status is 200 for every attempt that was accepted. `result` is `SUCCEEDED`, `FAILED`, `ALREADY_RUNNING` or `NOTHING_TO_DO`. `runId`, `from`, `to`, `compared`, `excluded` and `message` give the details. The two counts are new or changed results, so a repeated run has 0.

### Stock prices: `/api/v1/admin/stock-prices`

[OPERATIONS.md](OPERATIONS.md) has examples and says what to do about each problem.

| Endpoint | Purpose |
|---|---|
| `GET /health` | `problems`, the provider and `rightsEndOn`, `pause`, `prices` (status, times and numbers of stocks), `priceJob`, `dailyPriceJob` and `holidaysKnownUntil` |
| `GET /runs` | Runs of the three jobs, newest first. `page` (from 0) and `size` (1 to 100, default 25) |
| `POST /runs` | Fetches prices now. `tradeDate` is optional and must be a past or current trading day |
| `POST /daily-runs` | Fetches end-of-day prices from `from` to `to`, at most 366 days apart |
| `PUT /schedule` | JSON with `paused`, and `reason` (up to 200 characters) for a pause. Returns the health |
| `POST /isins` | Form with `provider` (the source of the ISINs) and `file` (CSV with `symbol,series,isin`) |

A valid `POST` request always gets the status 200. `result` is `SUCCEEDED`, `PARTIAL` (some files or rows could not be used), `FAILED`, `ALREADY_RUNNING`, `NOT_PERMITTED` or `NO_PROVIDER`. Price runs also have `runId`, `files`, `accepted`, `rejected` and `message`. An ISIN upload has `runId`, `accepted`, `withIsin` (listed stocks with an ISIN), `rejected`, `rejections` (the first 100, with `line` and `reason`) and `message`.
