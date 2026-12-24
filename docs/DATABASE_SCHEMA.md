# FundPulse: Database Schema

PostgreSQL, changed only through Flyway files in `backend/src/main/resources/db/migration`. The SQL there is the definition. This page explains it.

| Table | Module | Holds |
|---|---|---|
| `data_provider` | sourcing | Each source, its delay and confirmed usage rights. A real source cannot have a right without evidence, a reviewer and a date |
| `market_timetable` | calendar | Session times in IST, by the date they start to apply |
| `market_calendar_exception` | calendar | Holidays and special sessions |
| `security` | marketdata | Stocks as each provider names them |
| `stock_price` | marketdata | The last price of each stock in each 5-minute interval |
| `price_feed_state` | marketdata | How far each provider's prices reach |
| `ingestion_run` | ingestion | Job history. A partial unique index allows one running row per job |
| `ingested_file` | ingestion | Files already stored, so none is stored twice |

**Growth:** at most about 75 price rows per stock per day. 2,000 stocks would add up to 150,000 rows a day. No old prices are deleted yet, because the retention limit depends on the licence.
