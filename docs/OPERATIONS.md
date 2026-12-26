# FundPulse: Operations

How to watch and control stock prices. The other jobs are described in [API_DOCUMENTATION.md](API_DOCUMENTATION.md#operator-endpoints).

Every address below starts with `/api/v1/admin/stock-prices` and needs the header `Authorization: Bearer <FUNDPULSE_ADMIN_TOKEN>`. Examples use `$ADMIN` for `http://localhost:8080/api/v1/admin/stock-prices` and `$AUTH` for the header.

## What runs by itself

| Job | When | What it does |
|---|---|---|
| `STOCK_PRICES` | Every 5 minutes in market hours, plus the provider's delay and 30 minutes | Reads every price file of the day that is not stored yet |
| `DAILY_STOCK_PRICES` | 17:15, 19:15, 21:15 and 07:45 IST | Reads the end-of-day prices of the last 7 trading days that are not stored yet |

NSE does not say when its end-of-day file is ready, so these times are a guess to be corrected with the first real files.

## Daily check

`curl -H "$AUTH" $ADMIN/health`. An empty `problems` list means that everything is in order.

| Problem | What to do |
|---|---|
| `NO_PROVIDER` | Set `FUNDPULSE_PRICE_PROVIDER` |
| `STORE_RIGHT_NOT_CONFIRMED`, `DISPLAY_RIGHT_NOT_CONFIRMED` | Record the contract's rights, see [DATA_SOURCES.md](DATA_SOURCES.md) |
| `RIGHTS_END_SOON` | The rights end within 30 days. Fetching and showing prices then stop by themselves. Renew the contract and update `rights_end_on` |
| `PAUSED` | `pause` says why and since when. Resume when that is solved |
| `REPEATED_FAILURES` | Look at the messages in `/runs`. The schedule tries again at `nextAttemptAt`. Start a run to test a fix at once |
| `NO_PRICES`, `PRICES_STALE` | Look at `/runs`. If runs succeed without files, ask the provider |
| `DAILY_PRICES_MISSING` | The trading day before today has no end-of-day prices, so prices have no change in percent. Start a daily run for it |
| `STOCKS_WITHOUT_ISIN` | `prices.withoutIsin` stocks cannot be matched with fund holdings. Upload their ISINs |
| `HOLIDAYS_MISSING` | The holiday list ends within 45 days. Add the next year, see below |

Simulated prices always have `STOCKS_WITHOUT_ISIN`, because the invented companies have no ISINs. With `local`, `DAILY_PRICES_MISSING` goes away after one daily run.

## Controls

```
# Past runs, newest first
curl -H "$AUTH" "$ADMIN/runs?size=25"
# Fetch now, or fetch the missed files of an earlier trading day
curl -X POST -H "$AUTH" $ADMIN/runs
curl -X POST -H "$AUTH" "$ADMIN/runs?tradeDate=2026-12-22"
# End-of-day history, up to 366 days in one request. Days that are already stored are read again
curl -X POST -H "$AUTH" "$ADMIN/daily-runs?from=2026-12-07&to=2026-12-24"
# Pause and resume the schedule
curl -X PUT -H "$AUTH" -H "Content-Type: application/json" -d '{"paused": true, "reason": "Provider maintenance"}' $ADMIN/schedule
curl -X PUT -H "$AUTH" -H "Content-Type: application/json" -d '{"paused": false}' $ADMIN/schedule
# ISINs
curl -H "$AUTH" -F provider=EXAMPLE_ISINS -F file=@isins.csv $ADMIN/isins
```

- A run that an operator starts ignores market hours, a pause and the wait after failures. It never ignores missing rights.
- A pause does not hide prices that are already stored. To hide them at once, set `can_display = FALSE` for the provider.
- NSE's document does not say how long old folders stay on its server, so fetch missed days soon.

## When something fails

| Situation | What the application does |
|---|---|
| Server does not answer | Tries 3 times, on both of NSE's servers, with growing random waits |
| Login or host key refused | Does not repeat it within the run |
| Connection lost during a run | Keeps what is stored and goes on over a new connection, at most 3 in a run |
| One file cannot be read | Uses the others. The run is `PARTIAL`, and the next one tries the file again |
| 3 failed runs in a row | Waits 30 minutes after each further failure |
| The application stops during a run | The next run takes over when the lease ends, after at most 10 minutes |

Requests to NSE are at least 0.2 seconds apart. NSE's document states no limit, so ask for it with the contract.

Prices that could not be used:

```sql
SELECT record_key, reason, trade_date, last_seen_at FROM rejected_price
WHERE provider_code = 'NSE_SNAPSHOT15' ORDER BY last_seen_at DESC;
```

| Reason | Meaning |
|---|---|
| `PRICE_NOT_POSITIVE` | Zero or below. Normal for a stock that has not traded |
| `UNKNOWN_SECURITY` | Not in the provider's list of securities |
| `WRONG_TRADE_DATE` | The time belongs to another day |
| `INCONSISTENT_RANGE` | The lowest price of the day is above the highest |
| `DUPLICATE` | The stock appears twice in an end-of-day file. The first line is used |

## ISINs

The file is a CSV with the header `symbol,series,isin`, one line for each stock:

```
symbol,series,isin
EXAMPLE,EQ,INE000X01014
```

Its source needs a row in `data_provider` with a confirmed `can_store`, like every other source. ISINs are shown and used only while that source also has `can_display`. Stocks that are not in the file keep their ISIN. When a stock gets a new symbol, it loses its ISIN until the new symbol is uploaded, because the provider's number could also have gone to another company. The run then names both symbols.

## Holidays

Add each year when the exchange publishes its list, normally in December. The last line confirms that the year is complete:

```sql
INSERT INTO market_calendar_exception (trade_date, description) VALUES ('2028-01-26', 'Republic Day');
INSERT INTO market_calendar_year VALUES (2028, 'ADDRESS_OF_THE_CIRCULAR');
```

A special session on a holiday or weekend also has times: `open_time`, `close_time` and `end_time`, in IST.
