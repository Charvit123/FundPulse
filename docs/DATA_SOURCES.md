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

## Trading calendar

Session times apply from 7 December 2026. Holidays for 2027 are from [NSE's circular](https://nsearchives.nseindia.com/content/circulars/CMTR78111.pdf). Muhurat trading on 29 October 2027 must be added once NSE announces its times. The 2028 list must be added in December 2027.
