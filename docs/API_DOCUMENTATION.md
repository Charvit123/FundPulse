# FundPulse: API

Public endpoints accept `GET` only and need no account. The [operator endpoints](#operator-endpoints) need a token. Every other route is refused. With the backend running locally, the full contract is at `/swagger-ui.html`.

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
| `INVALID_REQUEST` | other 4xx | The request could not be read or handled |
| `ACCESS_DENIED` | 403 | The address or method is not public |
| `NOT_FOUND` | 404 | The address or the requested item does not exist |
| `METHOD_NOT_ALLOWED` | 405 | Another method is needed |
| `SERVICE_UNAVAILABLE` | 503 | The database is not available. Try again later |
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

### `POST /api/v1/admin/official-nav-runs`

Starts official NAV ingestion now, and answers when it has ended. That usually takes seconds, and up to about 9 minutes when the source does not answer. It needs the header `Authorization: Bearer <FUNDPULSE_ADMIN_TOKEN>`. Without a configured token, or with a wrong one, the answer is 403. It is not in the public API description.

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
| `NOT_PERMITTED` | The right to store the source's data is not recorded. Nothing was fetched |
| `NO_PROVIDER` | `FUNDPULSE_NAV_PROVIDER` is `NONE` |

`runId`, `accepted`, `rejected` and `message` give the details. `runId` is `null` when nothing was started.

### `POST /api/v1/admin/portfolio-disclosures`

Stores a fund house's public portfolio file. It needs the same token. [Data sources](DATA_SOURCES.md) says what must be set up first.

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

### Stock prices: `/api/v1/admin/stock-prices`

They need the same token. [OPERATIONS.md](OPERATIONS.md) has examples and says what to do about each problem.

| Endpoint | Purpose |
|---|---|
| `GET /health` | `problems`, the provider and `rightsEndOn`, `pause`, `prices` (status, times and numbers of stocks), `priceJob`, `dailyPriceJob` and `holidaysKnownUntil` |
| `GET /runs` | Runs of the three jobs, newest first. `page` (from 0) and `size` (1 to 100, default 25) |
| `POST /runs` | Fetches prices now. `tradeDate` is optional and must be a past or current trading day |
| `POST /daily-runs` | Fetches end-of-day prices from `from` to `to`, at most 366 days apart |
| `PUT /schedule` | JSON with `paused`, and `reason` (up to 200 characters) for a pause. Returns the health |
| `POST /isins` | Form with `provider` (the source of the ISINs) and `file` (CSV with `symbol,series,isin`) |

A valid `POST` request always gets the status 200. `result` is `SUCCEEDED`, `PARTIAL` (some files or rows could not be used), `FAILED`, `ALREADY_RUNNING`, `NOT_PERMITTED` or `NO_PROVIDER`. Price runs also have `runId`, `files`, `accepted`, `rejected` and `message`. An ISIN upload has `runId`, `accepted`, `withIsin` (listed stocks with an ISIN), `rejected`, `rejections` (the first 100, with `line` and `reason`) and `message`.
