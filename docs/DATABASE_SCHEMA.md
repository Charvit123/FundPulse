# FundPulse: Database Schema

PostgreSQL, changed only through Flyway files in `backend/src/main/resources/db/migration`. The SQL there is the definition. This page explains it.

| Table | Module | Holds |
|---|---|---|
| `data_provider` | sourcing | Each source, its delay and confirmed usage rights. A real source cannot have a right without evidence, a reviewer and a date. `private_use_only` marks rights that hold only on your own computer. `staging` and `prod` ignore them |
| `market_timetable` | calendar | Session times in IST, by the date they start to apply |
| `market_calendar_exception` | calendar | Holidays and special sessions |
| `market_calendar_year` | calendar | Years whose holidays are complete, with the source |
| `amc` | fund | Fund houses |
| `fund_category` | fund | Categories, with the dates they apply. Rows, because SEBI changes them |
| `benchmark` | fund | Benchmark names |
| `scheme` | fund | One fund with one portfolio: AMC, category, benchmark, structure, status, launch date |
| `scheme_plan` | fund | One plan and option of a scheme, with its AMFI scheme code and ISINs |
| `official_nav` | officialnav | Published NAVs, with every correction. Never estimates |
| `security` | marketdata | Stocks as each provider names them |
| `stock_price` | marketdata | The last price of each stock in each 5-minute interval |
| `stock_daily_price` | marketdata | Official open, high, low, close and volume of each stock and trading day |
| `security_isin` | marketdata | ISINs that an operator uploaded for a provider without ISINs |
| `price_feed_state` | marketdata | How far each provider's prices reach |
| `corporate_action` | marketdata | Splits, bonus issues, dividends and similar events. Read from Upstox on one's own computer, otherwise entered by an operator. `UNREADABLE` marks a share whose events could not be read that day |
| `corporate_action_coverage` | marketdata | The days for which a source's list of them is complete |
| `security_event` | marketdata | New ISINs, mergers and delistings, with the evidence. Entered by an operator. Empty |
| `benchmark_total_return_level` | marketdata | Closing levels of the Total Return Index of a benchmark. Empty |
| `risk_free_series` | marketdata | Risk-free rate series. At most one is in use. Empty |
| `risk_free_rate` | marketdata | The yearly rate of a series on each day. Empty |
| `estimate_method` | inav | Versions of the estimate method, and whether they are released |
| `estimate_category` | inav | Fund categories approved for a method. Empty |
| `estimate_run` | inav | History of the estimate job. A partial unique index allows one running row |
| `portfolio_estimate` | inav | One estimate for each scheme and price time, also when it was withheld |
| `estimate_holding` | inav | The shares behind an estimate |
| `closing_estimate` | inav | The estimate of a finished day from official closes, for the accuracy check only |
| `reconciliation_run` | reconciliation | History of the comparison job. A partial unique index allows one running row |
| `accuracy_result` | reconciliation | An estimate beside the official NAV of the same plan and day, or the reason why there is none, with every revision |
| `ingestion_run` | ingestion | Job history. A partial unique index allows one running row per job |
| `ingested_file` | ingestion | Files already stored, so no price file is stored twice. NAV files are recorded with their checksum |
| `portfolio_disclosure` | holdings | What a scheme said it held on one day, with every revision |
| `portfolio_holding` | holdings | Each line of a disclosed portfolio |
| `disclosure_source` | holdings | The source of each fund house's portfolios, and their format. One source can cover several fund houses. Empty until one is connected |
| `disclosure_file` | ingestion | Uploaded portfolio files, exactly as received |
| `disclosure_issue` | ingestion | Problems found in each portfolio file |
| `rejected_price` | ingestion | Stock prices that could not be used, with the reason |
| `ingestion_pause` | ingestion | Jobs that an operator has paused |
| `rejected_nav` | ingestion | NAV rows that could not be used, with the reason and the original row |
| `admin_account` | admin | People who may use the admin pages. No visitors, and no personal data except a username |
| `admin_audit_entry` | admin | Who changed what. Rows can only be added |

**Growth:** at most about 75 price rows per stock per day. 2,000 stocks would add up to 150,000 rows a day. No old prices are deleted yet, because the retention limit depends on the licence.

## Market data

`V6__market_data_operations.sql` adds end-of-day prices, uploaded ISINs, rejected prices, the pause and the calendar years.

**Stocks**

- `security` has one row for each number that a provider uses. `listed_on` is the date of the newest list with the stock. A row with an older date than the others is no longer listed, and is not matched with holdings.
- `isin` comes from the provider, or from `security_isin` by symbol and series. `isin_source_code` names the source in the second case.
- A new symbol under the same number clears an uploaded ISIN. An older list never overwrites a newer one.

**Prices**

- `stock_price.source_time` is the provider's time of the price, and `received_at` is when FundPulse got it. Times are UTC, and `trade_date` is the date in IST.
- `stock_daily_price` is not adjusted for corporate actions. A figure that the provider gives as zero is `NULL`. Reading a day again replaces changed values, and the earlier ones are not kept.
- Each end-of-day file is one row in `ingested_file`, named `END_OF_DAY` and the date.
- **Freshness is not stored.** It is worked out on each request from the times and the trading calendar.

**What happened to a security** (`V9__security_events.sql`): `security_event` has one row for each source, ISIN and kind. `effective_on` is the first day on which the old ISIN is not valid. A partial unique index allows one successor per ISIN over all sources, so that a security never splits in two. Overlap and portfolio changes read it. The estimate does not.

**Inputs of risk metrics** (`V10__sector_and_risk_inputs.sql`): levels and rates are read only when their source has display and calculation rights. A price index does not belong in `benchmark_total_return_level`. `annual_rate` is a fraction, and a check refuses 1 or more, which catches 5.25 entered for 5.25%. The same migration adds `estimate_holding.industry`, the sector of each share from the portfolio behind an estimate. It is `NULL` for earlier estimates.

**Growth of `stock_daily_price`:** one row for each stock and trading day. 2,000 stocks would add about 500,000 rows a year.

## Fund master

```mermaid
erDiagram
    AMC ||--o{ SCHEME : offers
    FUND_CATEGORY |o--o{ SCHEME : classifies
    BENCHMARK |o--o{ SCHEME : "is compared with"
    SCHEME |o--o{ SCHEME : "merged into"
    SCHEME ||--o{ SCHEME_PLAN : "has plan and option"
    DATA_PROVIDER ||--o{ SCHEME : "is source of"
```

**Identifiers**

- `scheme_plan.scheme_code` is the AMFI code and is unique. It stands for a plan and option, not for a fund.
- `amc.code` and `fund_category.code` are assigned by FundPulse for addresses and filters, because AMFI's file has only names.
- A scheme is unique by AMC and name. A renamed scheme must be updated, not inserted again.
- ISINs are not unique in the database, because it is not confirmed that sources never repeat one.

**What the source looks like, and what the tables do about it.** Each case was seen in AMFI's [open-ended](https://portal.amfiindia.com/spages/NAVAll.txt) or [close-ended](https://portal.amfiindia.com/spages/NAVClose.txt) file.

| In the source | In the tables |
|---|---|
| One scheme has several codes with the same plan and option | Scheme, plan and option together are not unique |
| Plan or option is blank, or says "Unclaimed IDCW Less than 3 years" | `plan_type` and `option_type` stay empty. They are never guessed from the name |
| Option texts vary: "Growth", "Growth Option", "Daily IDCW" | `option_type` has the known kind, `source_option` the original words |
| A code has only a reinvestment ISIN, or none | Both ISIN columns can be empty |
| Codes last updated in 2020 are still listed | `scheme.status` is empty until a source states it |
| Some category headings have no group: "Close Ended Schemes(Growth)" | `group_name` can be empty |

**Provenance.** Every row has `provider_code` and `source_as_of`, the date of the edition it was read from. `ingestion_run_id` is empty for rows that an operator entered.

**Migrations.** `V2__fund_master.sql` adds these tables, allows a provider to have no delay, and adds AMFI as a provider without any rights. It adds no funds.

## Official NAV

`V3__official_nav.sql` adds `official_nav` and `rejected_nav`. It also renames the counters `prices_accepted` and `prices_rejected` to `records_accepted` and `records_rejected`, and adds `ingestion_run.started_by`.

**`official_nav`**

- `source_text` is the value exactly as published and is what the API returns. `nav` is the same number for calculations. A check keeps them equal, so nothing can be rounded or altered.
- `nav_date` is the day the NAV applies to, `source_published_at` is when the source says it changed its file, and `received_at` is when FundPulse got the value.
- Unique by plan, date and `revision`. When the source changes a value, a new revision becomes current and the old row stays. A partial unique index allows one current row for each plan and date, and serves both the latest NAV and the history.
- The same number with other digits, such as `31.5` and `31.5000`, is not a correction.
- Values need at most 12 digits before the point and 6 after it. Longer ones are rejected, not rounded.

**`rejected_nav`** has one row for each scheme code and reason, with the latest example, so repeated runs do not fill it. Problems that still exist belong to the latest run:

```sql
SELECT reason, record_key, source_line FROM rejected_nav
WHERE ingestion_run_id = (SELECT max(id) FROM ingestion_run WHERE job = 'OFFICIAL_NAV' AND files_stored = 1);
```

| Reason | Meaning |
|---|---|
| `MALFORMED_ROW` | Wrong number of fields, or no scheme code |
| `INVALID_DATE`, `FUTURE_DATE` | The date cannot be read or is before 1964, or has not come yet |
| `INVALID_VALUE`, `ZERO_VALUE` | Not a plain decimal number, such as `N.A.`, or zero |
| `CONFLICTING_ROWS` | Different values for the same code and date in one file. None is used |
| `UNKNOWN_SCHEME` | The scheme code is not in `scheme_plan`. The row is stored in the first run after it is added |
| `ISIN_MISMATCH` | The code is known with other ISINs, so the NAV could belong to another plan |

**Returns are not stored.** They are calculated from `official_nav` on request, so a corrected NAV takes effect at once. `V4__large_nav_changes.sql` adds only an index for finding large changes. `large_change` compares a NAV with the one before it. When that one is corrected or arrives late, the mark is set again, and `V14__large_change_after_corrections.sql` did this once for stored NAVs.

**Growth:** one row for each plan and day. 14,000 plans would add about 3.5 million rows a year.

## Disclosed holdings

`V5__portfolio_disclosures.sql` adds five tables and an index on `security.isin`. These are published portfolios of a past day, never live positions.

- **One portfolio for each scheme and day.** All plans of a scheme share it. When the fund house changes it, a new `revision` becomes current and the old one stays. `fingerprint` recognises the same portfolio, so sending it again adds nothing. Portfolios may arrive in any order.
- **Nothing is dropped silently.** A line stays in `portfolio_holding` when its ISIN is missing, not valid, or matches no stock. `source_text` has the original line, and `source_row` its place in the file.
- **Missing is `NULL`, never zero.** `weight` is a fraction of net assets, so `0.0801` is 8.01%. `weight_text` keeps what the file displays, such as `^`. Weights are not adjusted to 100%.
- `isin` holds only valid ISINs, including their check digit. `stated_isin` has the file's text.
- `industry` is in the fund house's own words. It is not a standard sector.
- **The match with a stock is not stored.** It is looked up by ISIN on each request, so a stock that becomes known later is matched at once.

```sql
-- Problems in the files. A file that is read again replaces its earlier problems.
SELECT f.file_name, i.sheet_name, i.source_row, i.reason, i.effect, i.source_text
FROM disclosure_issue i JOIN disclosure_file f ON f.id = i.file_id ORDER BY i.id;

-- Shares in current portfolios that match no stock.
SELECT DISTINCT h.isin, h.stated_isin, h.name
FROM portfolio_holding h JOIN portfolio_disclosure d ON d.id = h.disclosure_id AND d.is_current
WHERE h.asset_class = 'EQUITY' AND NOT EXISTS (SELECT 1 FROM security s WHERE s.isin = h.isin);
```

**Growth:** 500 schemes with 60 lines each would add about 30,000 rows a month.

## Indicative NAV

`V7__indicative_nav.sql`. The method is in [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md).

- `portfolio_estimate` belongs to a scheme, because all its plans have the same portfolio. It is unique by scheme, method version and price time, so a repeated run adds nothing. Rows are never changed.
- Fractions are stored, not percentages: `0.0031666667` is 0.3167%.
- `valuation_time` is the newest price time, `calculated_at` the time of the calculation. `oldest_price_at` and `newest_price_at` cover only the prices that were used.
- `disclosure_id` leads to the revision of the portfolio that was used, and through it to the original file.
- **The value in rupees is not stored.** It is worked out on request from the official NAV of `base_nav_date`. If the source corrects that NAV, the rupee value follows. Official NAVs are never changed by this module.
- Checks in the database make sure that a withheld estimate has a reason and no movement, and that a share with a problem has no contribution.
- `estimate_holding` keeps every share of the newest estimate of each day. Earlier estimates of the day keep only the shares without a usable price, as section 4.4 of the architecture plans.

- `disclosed_weight` (`V8__disclosed_weight.sql`) keeps the weight of the portfolio beside `weight`, the one that was used. It is `NULL` for estimates from before that migration. The API adds up `contribution` on every request and shows nothing if the sum does not match `movement`.

**Growth:** with 500 funds and a price every 5 minutes, about 38,000 estimates a day. Nothing is deleted yet.

## iNAV accuracy

`V12__inav_accuracy.sql`. The method is `ACC-1` in [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md).

- `closing_estimate` is separate from `portfolio_estimate`, so an estimate that readers never saw cannot appear in the tracker. It is unique by scheme, method version and day, and rows are never changed.
- `accuracy_result` belongs to a plan, because official NAVs do. It is unique by plan, day, basis, both versions and revision. A changed result is a new revision, and a partial unique index allows one current row.
- NAVs and errors are in rupees per unit. `percentage_error` and the other shares are fractions.
- The NAVs are copied into the row together with their sources, so an old revision still shows what it was worked out from.
- A check makes sure that a row has either a reason or a complete comparison.
- `represents_fund` marks the one plan that counts in figures over several funds.
- Statistics are not stored. They are worked out on request.

**Growth:** 500 funds with 2 Growth plans and 2 bases would add about 2,000 rows a day.

## Admin operations

`V13__admin_operations.sql`.

- `admin_account` holds a bcrypt hash of the password. The secret of the one-time codes is encrypted with a key that is not in the database. `last_code_step` makes a code work once, and `credentials_version` ends open sessions after a change.
- `admin_audit_entry` has a trigger that refuses `UPDATE`, `DELETE` and `TRUNCATE`. `actor` is text without a foreign key, so an entry stays true whatever happens to the account.
- `estimate_run.started_by` says whether an operator started the run, as in the other run tables.
- Two indexes put the newest rejected prices and NAVs first.

Sessions are kept in the memory of the application, not in the database.

## Market overview

`V11__estimates_by_day.sql` adds no table. The overview is calculated from the tables above.

- `portfolio_estimate_by_day` finds the estimates of all funds at one price time, and the medians of a day.
- `estimate_run_finished` finds the newest finished run without reading failed ones.
