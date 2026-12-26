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
| `security` | marketdata | Stocks as each provider names them |
| `stock_price` | marketdata | The last price of each stock in each 5-minute interval |
| `price_feed_state` | marketdata | How far each provider's prices reach |
| `ingestion_run` | ingestion | Job history. A partial unique index allows one running row per job |
| `ingested_file` | ingestion | Files already stored, so none is stored twice |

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
