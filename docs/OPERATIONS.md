# FundPulse: Operations

Server, releases, backups, monitoring and logs are in [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md). This page is about accounts, jobs and data.

How to set up, watch and repair FundPulse. The admin pages at `/admin` are the normal way. The commands on this page do the same for scripts, and what the pages do not offer. All addresses are in [API_DOCUMENTATION.md](API_DOCUMENTATION.md#operator-endpoints).

## Admin accounts

There is no sign-up, no reset page and no first password. Accounts are made only by a command on the server, by someone who has its settings and its database. An account has one of two roles:

| Role | Can |
|---|---|
| `VIEWER` | See everything under `/admin` |
| `OPERATOR` | Also start and pause jobs, read files again and record rights |

### First setup

1. Create two random values and keep them in the secret manager: `FUNDPULSE_ADMIN_CODE_KEY`, needed for one-time codes, and only if scripts need it, `FUNDPULSE_ADMIN_TOKEN`. In both cases `openssl rand -hex 32` gives a good value. Restart the application with them.
2. Create a secret for the authenticator app of the new person. It is 32 letters and digits:

   ```
   openssl rand 20 | base32
   ```

   ```powershell
   $b = [byte[]]::new(20); [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
   $bits = -join ($b | ForEach-Object { [Convert]::ToString($_, 2).PadLeft(8, '0') })
   -join (0..31 | ForEach-Object { 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'[[Convert]::ToInt32($bits.Substring($_ * 5, 5), 2)] })
   ```

   Enter it in the app by hand as a time-based code with 6 digits and 30 seconds. Do not send it by mail or chat.
3. Run the command below with the same database settings as the application. It makes the account, or replaces its role, password and codes, and then ends. It does not open the application to anyone. The password has 14 to 72 characters, and in the `local` profile 8 to 72.

   ```
   # bash. read -s keeps the values out of the history of the shell
   read -rsp 'Password: ' FUNDPULSE_ADMIN_ACCOUNT_PASSWORD; echo
   read -rsp 'Secret of the codes: ' FUNDPULSE_ADMIN_ACCOUNT_CODE_SECRET; echo
   export FUNDPULSE_ADMIN_ACCOUNT_PASSWORD FUNDPULSE_ADMIN_ACCOUNT_CODE_SECRET
   export FUNDPULSE_ADMIN_ACCOUNT_ACTION=SAVE FUNDPULSE_ADMIN_ACCOUNT_USERNAME=NAME FUNDPULSE_ADMIN_ACCOUNT_ROLE=OPERATOR
   java -jar fundpulse-backend.jar --spring.profiles.active=prod,admin-account
   unset FUNDPULSE_ADMIN_ACCOUNT_PASSWORD FUNDPULSE_ADMIN_ACCOUNT_CODE_SECRET
   ```

   ```powershell
   # PowerShell, for local development from the backend folder. One-time codes are switched off in the local profile
   $env:FUNDPULSE_ADMIN_ACCOUNT_ACTION = 'SAVE'
   $env:FUNDPULSE_ADMIN_ACCOUNT_USERNAME = 'NAME'
   $env:FUNDPULSE_ADMIN_ACCOUNT_ROLE = 'OPERATOR'
   $env:FUNDPULSE_ADMIN_ACCOUNT_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Password' -AsSecureString)).Password
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,admin-account"
   Remove-Item Env:FUNDPULSE_ADMIN_ACCOUNT_PASSWORD
   ```

   It says `The account NAME is ready`. A mistake is named by its variable, never with the value.
4. Open `/admin` and sign in.

**On a server set up with [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md),** step 3 is `deploy/admin-account.sh save NAME OPERATOR`, and `deploy/admin-account.sh disable NAME` closes an account. `/admin` and `/api/v1/admin` open only from the addresses in `FUNDPULSE_ADMIN_ALLOW`. The allow-list is needed for another reason too: anyone who can reach the sign-in and knows a username can lock that account again and again. The admin pages and the API must be on the same address, because the cookie is not sent to another one.

### How a session behaves

It ends after 30 minutes without a request, after 8 hours, at sign-out, when the application restarts, and as soon as the account is changed or disabled. Five wrong attempts lock an account for 15 minutes. The sign-in never says which value was wrong or whether it is locked: the audit log does, with `REFUSED` and `LOCKED`. Each one-time code works once.

### Recovery

| Situation | What to do |
|---|---|
| Lost password or phone | Run the command with `SAVE` again, with a new password and a new secret |
| Someone leaves, or an account may be stolen | Run it with `FUNDPULSE_ADMIN_ACCOUNT_ACTION=DISABLE` and the username. Open sessions end at once. Then read the audit log for that person |
| Account is locked | Wait 15 minutes, or run the command with `SAVE`. If nobody made those attempts, someone else can reach the sign-in: check the allow-list |
| Codes are refused although the password is right | Compare the clocks of the phone and the server. 30 seconds of difference are accepted |
| `FUNDPULSE_ADMIN_TOKEN` leaked | Set a new value and restart. In the audit log, its actions have the name `token` |
| `FUNDPULSE_ADMIN_CODE_KEY` leaked or lost | Set a new value, restart, and run `SAVE` with a new secret for every account. Until then nobody can sign in |
| No account works | The command needs only the server and the database, so it always helps |
| Restored an old database backup | Accounts are also from that day. Disable those that were disabled since, before the application is reachable |

### Audit log

It has every sign-in, refusal, start, pause, upload, change of rights and change of an account, with who, when, what and the outcome. A run has two entries with the same `requestId`, which is also in the server log. If an entry cannot be written, the action does not happen. The database refuses to change, delete or empty it, but the owner of the table could remove that protection. For stronger evidence, run the application with a database user that does not own the table, and copy the entries elsewhere. It keeps no IP addresses, which the log of the proxy has. Never write a secret into the reason of a pause.

Changes made directly with SQL on this page are not in the audit log.

## Admin pages

| Page | Shows | Operators can |
|---|---|---|
| Overview | What needs attention, freshness and coverage of prices, NAVs, portfolios and estimates, and figures of the application | |
| Jobs | Schedule, next check, last run and past runs with their messages | Run now, run again, run for chosen days, pause and resume |
| Rejected data | Prices, NAV rows and portfolio problems that could not be used | Read a stored portfolio file again |
| Data sources | Rights, evidence, and whether each setting is there | Record rights |
| Audit log | Who did what | |

- **Starting a job twice is safe.** Only one run of a job is active, over all instances. Stored data is not added again. A run that lasts longer than 8 seconds goes on in the background, and the page follows it.
- **Reading a portfolio file again** is for a cause that is now repaired, such as a missing fund name. It is refused when a later file has already replaced a portfolio of that file, because an old file must not replace a newer one.
- **Changing the source** is not possible on the page. Set `FUNDPULSE_PRICE_PROVIDER`, `FUNDPULSE_NAV_PROVIDER` or `FUNDPULSE_FUND_DATA_PROVIDER` and restart. The page only says whether a credential is there, never its value.
- **Next check and the figures under Application** belong to the one server that answers, and start again when it restarts.
- **Estimates from closing prices** keep no list of runs. The audit log has the outcome when an operator started them.
- The `ISIN` list and portfolio files are uploaded with the commands below. There is no upload page.

### When a job is stuck

| Situation | What to do |
|---|---|
| A run stays `RUNNING` after a crash | Nothing. Its lease ends after at most 10 minutes, and the next run takes over |
| "The scheduled work ended with an unexpected error" | Search the server log for the job's time. The schedule tries again at its next time |
| `BUSY` | Four runs that operators started are active. Wait for one to end |
| A credential of a source changed | Set the new value, restart, look at Data sources, then use Run now |

## Stock prices by command

Unless written in full, every address below starts with `/api/v1/admin/stock-prices` and needs the header `Authorization: Bearer <FUNDPULSE_ADMIN_TOKEN>`. Examples use `$ADMIN` for `http://localhost:8080/api/v1/admin/stock-prices` and `$AUTH` for the header.

## What runs by itself

| Job | When | What it does |
|---|---|---|
| `STOCK_PRICES` | Every 5 minutes in market hours, plus the provider's delay and 30 minutes | Reads every price file of the day that is not stored yet |
| `DAILY_STOCK_PRICES` | 17:15, 19:15, 21:15 and 07:45 IST, and 90 seconds after each start | Reads the end-of-day prices of the last 7 trading days that are not stored yet |
| `FUND_DATA` | About 20 seconds after each start, then every 6 hours. Only on your own computer | Reads the fund list, NAVs and portfolios that should exist by now and are not stored. See [DATA_SOURCES.md](DATA_SOURCES.md#bharatstock-on-your-own-computer) |
| Estimates from official closes | 17:45, 19:45, 21:45 and 08:15 IST | For the accuracy check, after the end-of-day prices. Never after the next session has opened |
| Comparison with official NAVs | Every 30 minutes from 20:15 to 23:45, 08:45 and 11:05 IST | Looks at the last 10 trading days |

NSE does not say when its end-of-day file is ready, so these times are a guess to be corrected with the first real files.

## Daily check

`curl -H "$AUTH" $ADMIN/health`. An empty `problems` list means that everything is in order.

| Problem | What to do |
|---|---|
| `NO_PROVIDER` | Set `FUNDPULSE_PRICE_PROVIDER` |
| `STORE_RIGHT_NOT_CONFIRMED`, `DISPLAY_RIGHT_NOT_CONFIRMED` | Record the contract's rights under Data sources, see [DATA_SOURCES.md](DATA_SOURCES.md) |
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

## New ISINs, mergers and delistings

Overlap and portfolio changes follow a security to another ISIN only when an operator has entered the event. The source needs a row in `data_provider` with confirmed `can_display` and `can_derive`. `evidence` is the address or number of the circular.

```sql
INSERT INTO security_event (source_code, isin, kind, effective_on, successor_isin, evidence)
VALUES ('SOURCE', 'INE000X01006', 'ISIN_CHANGED', '2026-11-12', 'INE000X01014', 'ADDRESS_OF_THE_CIRCULAR');
```

`kind` is `ISIN_CHANGED`, `MERGED` or `DELISTED`. A delisting has no `successor_isin`. Do not enter demergers. These rows do not replace `corporate_action`, which the estimate needs for the same split.

## Benchmark levels and the risk-free rate

Alpha, beta, tracking error, Sharpe and Sortino appear once these rows exist, without a release or restart. The source needs a row in `data_provider` with confirmed `can_display` and `can_derive`. There is no importer, because no source and file format is chosen.

```sql
-- Total Return Index only, never the price index
INSERT INTO benchmark_total_return_level (benchmark_id, level_date, level, provider_code)
VALUES (1, '2026-12-24', 12345.670000, 'SOURCE');

-- 0.0525 is 5.25% a year
INSERT INTO risk_free_series (code, name, provider_code, in_use) VALUES ('CODE', 'Name shown to readers', 'SOURCE', TRUE);
INSERT INTO risk_free_rate (series_code, rate_date, annual_rate) VALUES ('CODE', '2026-12-24', 0.0525);
```

The levels and rates above are invented. Levels are needed on every day with a NAV that ends a week, and a rate at least every 10 days. Setting `in_use` to `FALSE` hides Sharpe, Sortino and alpha again. Only one series can be in use.

## Holidays

Add each year when the exchange publishes its list, normally in December. The last line confirms that the year is complete:

```sql
INSERT INTO market_calendar_exception (trade_date, description) VALUES ('2028-01-26', 'Republic Day');
INSERT INTO market_calendar_year VALUES (2028, 'ADDRESS_OF_THE_CIRCULAR');
```

A special session on a holiday or weekend also has times: `open_time`, `close_time` and `end_time`, in IST.

## Estimates

Under Jobs, operators can start both estimate jobs. The release, categories and corporate actions are controlled in the database.

It looks for new prices every minute, and calculates every approved fund once for each new price time. It does nothing outside a session, on a holiday, when the holidays of the year are not known, or when the prices are stale. Only one run can be active, over all instances of the application. If the application stops during a run, the next one takes over after at most 5 minutes.

**On your own computer,** the profile `local` shows estimates from real data without the approval and release below, for every category that its source lists as an equity scheme. They are marked "accuracy not checked". `FUNDPULSE_SHOW_UNVERIFIED_ESTIMATES=false` switches this off, and `staging` and `prod` refuse to start with it. With Upstox, corporate actions are read by themselves, see [DATA_SOURCES.md](DATA_SOURCES.md#upstox-on-your-own-computer).

**To get estimates from real data on a server,** all of this is needed:

1. A price source and a portfolio source with confirmed `can_display` and `can_derive`, see [DATA_SOURCES.md](DATA_SOURCES.md).
2. ISINs of the stocks, and end-of-day prices for the previous close.
3. Corporate actions, and the days for which the list is complete. Extend `complete_to` every day before the market opens. Never extend it without having looked:

   ```sql
   INSERT INTO corporate_action VALUES ('SOURCE', 'INE000X01014', '2027-01-15', 'SPLIT', '1:5');
   INSERT INTO corporate_action_coverage VALUES ('SOURCE', '2026-12-31', '2027-01-15')
   ON CONFLICT (source_code) DO UPDATE SET complete_to = EXCLUDED.complete_to;
   ```

4. Approved categories. Only for domestic equity:

   ```sql
   INSERT INTO estimate_category VALUES ('CATEGORY_CODE', 'EQ-1', 'YOUR_NAME', CURRENT_DATE);
   ```

5. The release, after the accuracy check in section 6.3 of the product requirements. [Accuracy](#accuracy) below shows the results so far. Until then estimates are stored but not shown:

   ```sql
   UPDATE estimate_method SET released_on = CURRENT_DATE, released_by = 'YOUR_NAME', evidence_url = 'ADDRESS_OF_THE_RESULTS'
   WHERE version = 'EQ-1';
   ```

**To hide estimates at once:** set the three release columns to `NULL`, or remove the category's row. Copies in caches end after 30 seconds, and on the dashboard and the Market Overview page after 60, because the application also keeps their answer for 30 seconds (`fundpulse.market-overview.keep-for`). The accuracy figures over all funds end after 90, because the application keeps them for 30 seconds (`fundpulse.accuracy.keep-for`). Estimates that contain simulated data are not affected by the release. To stop calculating, start the application with `--fundpulse.indicative-nav.enabled=false`.

**What happened:**

```sql
SELECT * FROM estimate_run ORDER BY id DESC LIMIT 20;
-- Why funds had no estimate in the last run
SELECT s.name, e.withheld_reason, e.coverage FROM portfolio_estimate e JOIN scheme s ON s.id = e.scheme_id
WHERE e.status = 'WITHHELD' AND e.estimate_run_id = (SELECT max(id) FROM estimate_run);
```

A run is `PARTIAL` when some funds failed. The log has the cause, and the next run tries them again.

## Accuracy

Estimates are compared with official NAVs by the method `ACC-1` in [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md). Nothing has to be set up apart from the estimates and the official NAVs. Both sources need `can_derive`.

```
# Compare now, or again from an earlier day after a NAV was corrected
curl -X POST -H "$AUTH" "http://localhost:8080/api/v1/admin/reconciliation-runs?from=2026-12-07"
# Results before the release, with the measurable part of the release check
curl -H "$AUTH" "http://localhost:8080/api/v1/admin/estimation-accuracy?basis=OFFICIAL_CLOSE"
```

**Before a release,** look at both bases, at the groups, at the excluded days and their reasons, and at single days with large errors. `enoughDays` and `medianBeatsNoChange` must be `true`, and `meta.demo` must be `false`: results from invented data are no evidence. The rest of section 6.3 is a decision for people.

**After an outage:** estimates cannot be made up for past days. Those days stay excluded with `NO_ESTIMATE` or `ESTIMATE_NOT_NEAR_CLOSE`. A NAV that arrives more than 10 trading days late needs a run with `from`.

```sql
SELECT * FROM reconciliation_run ORDER BY id DESC LIMIT 20;
-- Every revision of one plan and day
SELECT revision, is_current, reconciled_at, exclusion_reason, indicative_nav, official_nav, percentage_error
FROM accuracy_result r JOIN scheme_plan p ON p.id = r.scheme_plan_id
WHERE p.scheme_code = 'CODE' AND trade_date = '2026-12-24' AND estimate_basis = 'LAST_INTRADAY' ORDER BY revision;
```

To stop the comparison, start the application with `--fundpulse.reconciliation.enabled=false`. Estimates from official closes stop together with the other estimates.
