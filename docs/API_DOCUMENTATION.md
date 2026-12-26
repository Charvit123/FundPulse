# FundPulse: API

Public endpoints accept `GET` only and need no account. Every other route is refused. With the backend running locally, the full contract is at `/swagger-ui.html`.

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

Returns `data`, `page` and `feed`. `feed` is the status object above. Each price has `symbol`, `series`, `name`, `isin`, `currency`, `lastPrice`, `previousClose`, `changePercent`, `volume`, `tradeDate`, `priceAt` and its own `status`. `isin`, `previousClose`, `changePercent` and `volume` can be `null`.

A stock that did not trade on the feed's latest day is `STALE`. If a stock stops trading during the day, its status still follows the feed, so `priceAt` shows when it last traded.
