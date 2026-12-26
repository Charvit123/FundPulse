# FundPulse: Data Sources

Checked on 2026-12-24. This is not legal advice.

## Stock prices

| Source | Age of the prices | May FundPulse use it automatically? | Status |
|---|---|---|---|
| NSE website, including its quote pages and downloads | Varies | **No.** NSE's [terms of use](https://www.nseindia.in/static/nse-terms-of-use), clause 9, prohibit "any systematic or automated data collection activities (including scraping, data mining, data extraction and data harvesting)". Clause 8 restricts copying and storing without written permission | Not used |
| NSE snapshot, delayed 15 minutes ([format v1.31](https://nsearchives.nseindia.com//web/mediaattachment/2026-08/Snapshot_15_CM_v1.31.pdf)) | At least 15 minutes, a file every minute | Yes, with a subscription. List price [₹1,20,000 a year](https://nsearchives.nseindia.com//web/mediaattachment/2026-04/Download_1_min_Snapshot_15_minute_delayed_Tariff.pdf) before tax | Adapter built, never connected to NSE |
| NSE 5-minute and real-time snapshots | Up to 5 minutes, or real time | Yes, with a costlier subscription | Not built. [Similar files](https://nsearchives.nseindia.com//web/mediaattachment/2026-07/Snapshot_MDR_RT_CM_v1.33.pdf) on the same servers |
| Simulated prices | Behaves like a 15-minute delay | Yes. Companies and prices are invented | Default for local development. Refused in production |

Whether a subscription covers public fund estimates is still open (Q-1 and Q-2 in the product requirements).

## Switching to real NSE prices

1. Subscribe through NSE Data & Analytics (marketdata@nse.co.in). Get written confirmation of storage, display and derived-data rights.
2. Give NSE an SSH RSA public key and the server's static public IP address. NSE does not accept passwords, and supplies the user name.
3. Get NSE's host keys from NSE through a trusted channel and save them in a `known_hosts` file. Unknown servers are refused.
4. Set the `FUNDPULSE_NSE_*` variables in `backend/.env.example` and `FUNDPULSE_PRICE_PROVIDER=NSE_SNAPSHOT15`.
5. Record the confirmed rights. Nothing is fetched without `can_store`, and nothing is shown without `can_display`:

   ```sql
   UPDATE data_provider
   SET can_store = TRUE, can_display = TRUE, can_derive = TRUE, rights_end_on = 'YYYY-MM-DD',
       evidence_url = 'CONTRACT_REFERENCE', reviewed_by = 'NAME', reviewed_on = CURRENT_DATE
   WHERE code = 'NSE_SNAPSHOT15';
   ```

   Set only the rights the contract gives.
6. Compare the first day's prices with NSE's own figures before relying on them.

## What NSE's document leaves unclear

The adapter was written from the document and tested on invented files. Check these with the first real file:

| Point | What the code does |
|---|---|
| The sample code reads a "trailer" after each record, but no size is given | Assumes none. `FUNDPULSE_NSE_RECORD_TRAILER_BYTES` changes it. A wrong size makes the file fail |
| The time zone and exact meaning of record times | Reads them as IST. Refuses a file whose times are newer than the 15-minute delay allows |
| Whether "Close Price" means today's or the previous close | Not used, so NSE prices have no previous close or percentage change yet |
| ISIN is not in the files | Left empty. Another source is needed to match fund holdings |

Each file holds only the stocks that traded in that minute, so every missed file is read, not just the newest.

## Funds, AMCs and categories

Checked on 2026-12-26. **No fund list is loaded**, because no source gives the right to show one yet.

AMFI's [terms of use](https://www.amfiindia.com/terms-of-use) allow "personal and non-commercial use only", say "You shall not store electronically any significant portion of any part of the Site", and accept other use only when "agreed otherwise in writing". So AMFI is recorded as a provider without rights, and nothing from it can be shown.

`NAVAll.txt` and `NAVClose.txt` have these fields, separated by semicolons. Lines between the rows name the category and the AMC.

| Source | Stored as |
|---|---|
| `Scheme Code` | `scheme_plan.scheme_code` |
| `ISIN Div Payout/ ISIN Growth` | `scheme_plan.isin` |
| `ISIN Div Reinvestment` | `scheme_plan.isin_reinvestment` |
| `Scheme Name` | `scheme.name` |
| `Plan`, `Option` | `scheme_plan.source_plan` and `source_option`, and the known kinds |
| Line such as `Open Ended Schemes(Debt Scheme - Liquid Fund)` | `scheme.structure`, `fund_category.group_name` and `name` |
| Line such as `Axis Mutual Fund` | `amc.name` |
| `Net Asset Value`, `Date` | `official_nav`, see below |

The files have no benchmark, status, launch date or AMC website. Those stay empty until another source is approved. Only part of each file was read, so other texts may occur.

After written permission, an importer must be built, and the rights recorded as for NSE above with `code = 'AMFI'`.

## Official NAV

Checked on 2026-12-26. **No real NAV has been fetched by FundPulse.** The source is AMFI's `NAVAll.txt`, which AMFI links on its [download page](https://www.amfiindia.com/net-asset-value/nav-download). Its terms, quoted above, do not permit storing or showing it without written permission. The adapter is built and tested on invented files from a local server.

| Point | Finding |
|---|---|
| Content | The latest NAV of each scheme code. Dates differ between rows, and some are years old |
| Header | `Scheme Code;ISIN Div Payout/ ISIN Growth;ISIN Div Reinvestment;Scheme Name;Plan;Option;Net Asset Value;Date` |
| Values | Up to 4 decimals were seen, with a varying number of digits. Some schemes have `0.0000`, which is rejected |
| Dates | Such as `24-Dec-2026` |
| History | AMFI's page offers earlier NAVs, at most 90 days at a time. It documents no address or format, so **no backfill is built**. History grows from the day ingestion starts |
| Rate limits, publishing times, reliability | Not documented by AMFI |

**Schedule:** every 30 minutes from 20:00 to 23:30 IST, then 07:30 and 10:30. It also runs on holidays, because each row has its own date and late NAVs still arrive.

**What happens to a file**

- It is refused as a whole when the header differs, it has no rows, or it has over 20% fewer rows than the last usable one. Earlier NAVs stay.
- A temporary failure (no connection, 408, 429 or 5xx) is tried up to 4 times, with growing random waits. `Retry-After` is followed up to 1 minute. Other answers, including redirects, are final until the next scheduled run.
- Unusable rows are set aside in `rejected_nav` with the reason. The other rows are stored.
- A NAV more than 20% away from the one before it is stored and marked `large_change`. It is still shown, because it is the official value.

**Switching to real NAVs**

1. Get AMFI's written permission for automated download, storage, display and calculations.
2. Load the fund list. There is no importer yet, and a NAV of an unknown scheme code is not stored.
3. Record the rights as for NSE above, with `code = 'AMFI'`. `can_display` shows NAVs. Returns also need `can_derive`.
4. Set `FUNDPULSE_NAV_PROVIDER=AMFI`.
5. Compare the first day's values with AMFI's website.

If AMFI's file really became much shorter, start once with `FUNDPULSE_NAV_MAX_ROW_DROP_PERCENT=100`.

## Payouts and benchmarks

No source is approved for either, as of 2026-12-26. AMFI's NAV file has no payouts and no benchmark. Without them there are no returns for IDCW options and no benchmark comparison. Index levels need a licence (Gate D in `PRODUCT_REQUIREMENTS.md`).

## Trading calendar

Session times apply from 7 December 2026. Holidays for 2027 are from [NSE's circular](https://nsearchives.nseindia.com/content/circulars/CMTR78111.pdf). Muhurat trading on 29 October 2027 must be added once NSE announces its times. The 2028 list must be added in December 2027.
