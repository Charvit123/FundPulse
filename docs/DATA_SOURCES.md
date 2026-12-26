# FundPulse: Data Sources

Checked on 2026-12-24. This is not legal advice.

## Stock prices

**No price provider has been chosen or paid for**, as of 2026-12-26. NSE's delayed feed is the candidate that the code supports, because Charvit asked for NSE prices and accepts a delay. FundPulse runs on simulated prices until then.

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
| Whether "Close Price" in the minute files means today's or the previous close | Not used. The previous close comes from the end-of-day file of the session before |
| Whether the end-of-day file is in rupees or paise | Refuses prices without a decimal point |
| Whether the previous close is adjusted on the day of a split, bonus issue or dividend | Assumes that it is not, see [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md) |
| When the end-of-day file is ready, and how long old folders stay | Several attempts each evening and one in the morning, for the last 7 trading days |
| Limits on connections and requests | None stated. One connection for each job, and at least 0.2 seconds between requests |
| ISIN is not in the files | Uploaded by an operator from another source |

Each file holds only the stocks that traded in that minute, so every missed file is read, not just the newest.

### End-of-day prices

Checked on 2026-12-26. The same subscription document describes a daily file, `/CM30/BHAVCOPY/<MonthDDYYYY>/CMBhavcopy_DDMMYYYY.txt`: one line of 101 bytes for each stock that traded, without a header.

| Field | Bytes | Stored as |
|---|---|---|
| Symbol, series | 10, 2 | Finds the stock |
| High, low, open | 10 each | `high_price`, `low_price`, `open_price`. Empty when zero |
| Close | 10 | `close_price` |
| Previous close | 10 | `previous_close` |
| Quantity | 12 | `volume` |
| Value | 25 | Not stored |

This gives official closes and price history without another purchase, from the day the subscription starts. **History from before that needs NSE's historical data product and its own rights.** The fee table for the delayed snapshot does not mention storage or derived data, so ask about both, and whether the end-of-day file is part of the price. NSE lists separate end-of-day data for the cash market at [₹1,00,000 a year](https://nsearchives.nseindia.com//web/mediaattachment/2026-04/Download_End_of_the_Day_Data_Tariff_20260424120810.pdf).

### ISINs

NSE's price files identify stocks by a number, symbol and series. Fund holdings use ISINs. The link is a list that an operator uploads, see [OPERATIONS.md](OPERATIONS.md#isins). **No source for it is approved yet.** Ask NSE to include a list of symbols and ISINs in the contract. NSE's website has files with ISINs, but its terms, quoted above, restrict copying and storing them.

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

## Portfolio disclosures

Checked on 2026-12-26. **No fund house is covered, and no real portfolio file has been downloaded, read or stored.** No fund house had been approved before this module, and none of the four whose terms were read allows this use without written permission.

| Fund house | What its terms say |
|---|---|
| PPFAS | [Rules](https://amc.ppfas.com/other-links/rules-and-regulations.php) 7(d) forbid "aggregating, copying or duplicating in any manner any of the content". Rule 12 requires written consent to copy, reuse or display it |
| DSP | [The same two rules](https://www.dspim.com/media/pages/mandatory-disclosures/ebb9d71df6-1720430636/rules-and-regulations-for-access-or-usage.pdf) |
| Tata | [Terms](https://www.tatamutualfund.com/terms-use): downloads for "non-commercial and/or personal use only". Public use needs written permission |
| Aditya Birla Sun Life | [Terms](https://mutualfund.adityabirlacapital.com/terms-of-use): prior permission to use or reproduce material |

Other fund houses were not checked. Fund houses must publish monthly portfolios under SEBI's rules ([HDFC's notice](https://www.hdfcfund.com/information/notice-fortnightly-monthly-portfolios) refers to them), but that does not give FundPulse the right to republish them. The current deadline is still not confirmed (Q-4).

**Format.** SEBI's [2023 formats](https://www.sebi.gov.in/sebi_data/commondocs/may-2023/Formats%20for%20Master%20Circular%20for%20Mutual%20Funds%20as%20on%20March%2031,%202023_p.pdf), section 3.C, list the name, quantity, market value in lakh, percentage of NAV and rating, under headings for each kind of asset. The adapter `MONTHLY_SPREADSHEET` follows that and the usual layout. **It has only been tested on invented files**, so the first real file of each fund house must be compared line by line.

| Part of the file | How it is read |
|---|---|
| File | `.xls` or `.xlsx`, up to 10 MB, one sheet for each scheme. Hidden sheets are skipped and reported |
| Scheme | A title must be exactly the name in `scheme.name`, apart from capitals and spaces. Similar names are never guessed |
| Date | Written with the month's name, or a real date cell. `05/06/2026` as text is refused, because it is ambiguous |
| Columns | Found by the words in one heading row. An ISIN column is required |
| Kind of asset | From the section heading. An unknown heading gives "not classified" |
| Market value | Stored only when the heading says lakh or crore |
| Weight | `8.01%`, `8.01` and `0.0801` are understood. Signs such as `^` are kept as text |
| End | The grand total. Lines with figures after it are reported |

A portfolio is refused when its scheme or date is unclear, its weights add up to less than 98% or more than 102%, or one file has two different versions of it. Other portfolios in the file are still stored. Every problem is in `disclosure_issue`.

**Industry.** NSE Indices publishes an [industry classification](https://www.nseindia.in/static/products-services/industry-classification), but the page does not state terms of use. FundPulse therefore shows only the fund house's own industry names, which can differ between fund houses (Q-7).

**Adding a fund house**

1. Get its written permission to store and display its portfolios, and to calculate with them.
2. Add its schemes with the names used in the file. There is no fund list importer yet.
3. Record the source and its rights in `data_provider`, as for NSE above, with a code of its own such as `EXAMPLE_PORTFOLIOS`. Totals and weights by type also need `can_derive`.
4. Connect it: `INSERT INTO disclosure_source SELECT 'EXAMPLE_PORTFOLIOS', id, 'MONTHLY_SPREADSHEET' FROM amc WHERE code = 'example';`
5. Download the file by hand and upload it as described in `API_DOCUMENTATION.md`. Nothing is downloaded automatically.
6. Compare the first file with the page, and look at its issues.

**Matching with stocks** needs `security.isin`. NSE's price files have no ISIN, so with that feed every share is unmatched until an operator uploads ISINs from a permitted source.

## Corporate actions

No source is approved, as of 2026-12-26. The estimate needs the ex-dates of splits, bonus issues, rights issues, demergers and dividends, and a statement for which days the list is complete. Without them, estimates from real prices are withheld. An operator can enter them from a source that permits it, see [OPERATIONS.md](OPERATIONS.md#estimates). Ask for this data together with the price feed.

## New ISINs, mergers and delistings

No source is approved, as of 2026-12-26. A face value split gives a share a new ISIN, for example [Tata Investment Corporation in October 2025](https://rhnvrm.github.io/stock-market-circulars/circulars/nse/2025/nse-2025-10-06-91ce377ca605c739-change-in-isin-tata-investment-corporation-limited-tatainvest) (a copy of an NSE circular on another site). NSE and the depositories publish such changes, but no terms that allow storing and deriving from them were confirmed. Until then `security_event` stays empty, and overlap and portfolio changes treat two ISINs as two securities. Ask for this data together with the price feed.

## Payouts and benchmarks

No source is approved for either, as of 2026-12-26. AMFI's NAV file has no payouts and no benchmark. Without them there are no returns for IDCW options and no benchmark comparison. Index levels need a licence (Gate D in `PRODUCT_REQUIREMENTS.md`).

Alpha, beta and tracking error need the daily closing levels of the **Total Return Index** of each stated benchmark, for at least one year, with the right to store them and to show figures derived from them. Until then `benchmark_total_return_level` stays empty and these metrics have no value.

## Risk-free rate

No source is approved, as of 2026-12-26, so there are no Sharpe ratio, Sortino ratio and alpha. Requirement question Q-9 stays open.

| Found | Source |
|---|---|
| HSBC's published method calls TREPS the more fitting rate. Another line in it names the overnight MIBOR | [HSBC AMC](https://www.assetmanagement.hsbc.co.in/assets/documents/mutual-funds/en/cdfe1b08-9bd4-4a8d-91a9-651ff4a089a2/mathematical-parameters-calculation-methodology.pdf) |
| Axis uses the weighted average TREP rate of the last working day | [Axis MF](https://www.axismf.com/1/5/1423/1484/4575/Calculation_Methodology_aef9927378.pdf) |
| Overnight MIBOR is administered by FBIL and calculated by CCIL. The page read gives no usage terms | [Arthapedia](https://ies.gov.in/arthapedia/concept/fbil-overnight-mibor) |

**Not confirmed for any of them:** the right to store the rate, and to show figures derived from it. RBI's terms for its published rates were not established either. **Recommended:** ask CCIL or FBIL about one of these series, with daily history of at least three years. One series must serve all funds, or their ratios cannot be compared.

## Fund size and expense ratio

No source is approved for either, as of 2026-12-26, and no table holds them. AMFI's NAV file has neither. Fund houses publish both, under the same terms as their portfolio files, so the same written permission would have to cover them. Until then, the comparison lists them as not compared.

## Trading calendar

Session times apply from 7 December 2026. Holidays for 2027 are from [NSE's circular](https://nsearchives.nseindia.com/content/circulars/CMTR78111.pdf). Muhurat trading on 29 October 2027 must be added once NSE announces its times. The 2028 list must be added in December 2027, and [OPERATIONS.md](OPERATIONS.md#holidays) says how. The operator's health page warns 45 days before the known holidays end. Dates before 7 December 2026 are not covered, so prices from before that day cannot be fetched.
