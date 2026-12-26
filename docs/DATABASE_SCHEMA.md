# FundPulse: Database Schema

PostgreSQL, changed only through Flyway files in `backend/src/main/resources/db/migration`. The SQL there is the definition. This page explains it.

| Table | Module | Holds |
|---|---|---|
| `data_provider` | sourcing | Each source, its delay and confirmed usage rights. A real source cannot have a right without evidence, a reviewer and a date |
| `market_timetable` | calendar | Session times in IST, by the date they start to apply |
| `market_calendar_exception` | calendar | Holidays and special sessions |
| `amc` | fund | Fund houses |
| `fund_category` | fund | Categories, with the dates they apply. Rows, because SEBI changes them |
| `benchmark` | fund | Benchmark names |
| `scheme` | fund | One fund with one portfolio: AMC, category, benchmark, structure, status, launch date |
| `scheme_plan` | fund | One plan and option of a scheme, with its AMFI scheme code and ISINs |
| `official_nav` | officialnav | Published NAVs, with every correction. Never estimates |
| `security` | marketdata | Stocks as each provider names them |
| `stock_price` | marketdata | The last price of each stock in each 5-minute interval |
| `price_feed_state` | marketdata | How far each provider's prices reach |
| `ingestion_run` | ingestion | Job history. A partial unique index allows one running row per job |
| `ingested_file` | ingestion | Files already stored, so no price file is stored twice. NAV files are recorded with their checksum |
| `rejected_nav` | ingestion | NAV rows that could not be used, with the reason and the original row |

**Growth:** at most about 75 price rows per stock per day. 2,000 stocks would add up to 150,000 rows a day. No old prices are deleted yet, because the retention limit depends on the licence.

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

**Returns are not stored.** They are calculated from `official_nav` on request, so a corrected NAV takes effect at once. `V4__large_nav_changes.sql` adds only an index for finding large changes.

**Growth:** one row for each plan and day. 14,000 plans would add about 3.5 million rows a year.
