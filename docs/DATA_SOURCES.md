# FundPulse: Data Sources

Checked on 2026-12-24, and again on 2026-12-27 where a section says so. This is not legal advice.

## Is there data that needs no permission?

Checked on 2026-12-27. **Prices delayed by 15 minutes are not free of permission.** No rule was found that says so, and both exchanges sell exactly this data:

| Source | What it says |
|---|---|
| NSE | Its [price list](https://nsearchives.nseindia.com//web/mediaattachment/2026-04/Download_1_min_Snapshot_15_minute_delayed_Tariff.pdf) for data delayed by 15 minutes starts at ₹1,20,000. Its [data policy](https://www.nseindia.in/static/market-data/nse-data-policy) counts delayed, end-of-day and historical data as market data. Its [policy for non-display use](https://nsearchives.nseindia.com/web/sites/default/files/inline-files/Non_Display_Policy.pdf) covers automated calculations and derived data. None of them mentions estimates of a NAV |
| BSE | Its [price sheet of October 2024](https://mock.bseindia.com/downloads1/Information_Products_Pricing_Sheet.pdf) asks ₹75,000 for delayed equity prices on an open website or app |
| SEBI | The 2024 circular restricts sharing real-time prices. The [2026 circular](https://www.jainam.in/wp-content/uploads/2026/05/Usage-of-price-data-for-educational-purposes.pdf) sets a 30-day lag for education. Neither says that prices delayed by 15 minutes need no licence |

A site with a licence may often show delayed prices without charging its visitors. That may be where the idea comes from, but this is a guess.

**Own use is different from a public site.** Some services allow use on your own computer without a further licence:

| Service | On your own computer | On a public site | In FundPulse |
|---|---|---|---|
| [BharatStock](https://bharatstockapi.com/terms), free plan: fund list, NAVs, portfolios, end-of-day prices | Yes: "personal, evaluation, internal, or non-commercial use" | No. Paid plans, from ₹500 a month, allow showing fund data with attribution. Exchange prices still need the exchange's licence | **Fund list, NAVs and portfolios are connected**, see below |
| [Upstox](https://upstox.com/developer/api-documentation/api-usage-policy/): prices during the day | Yes, with an own Upstox account | No, also not for free | **Prices, splits and dividends are connected**, see below. Charvit approved this exception to the rule against broker integrations on 2026-12-27: prices only, never an account, holdings or orders |
| AMFI's files, and services or repositories that pass them on, such as mfapi.in | AMFI: personal, non-commercial use, and no significant part may be stored | Only with written permission | Not used without permission |
| Alpha Vantage, Twelve Data, Finnhub, Marketstack (free plans), Yahoo | Personal use | No | Not used. Their terms rule out the public site |
| indianapi.in | Its terms allow any purpose, but do not say where the data comes from or what the exchanges allow | Unclear | Not relied on |

**Showing only the NAV estimate does not remove the need for a licence.** NSE's [policy for non-display use](https://nsearchives.nseindia.com/web/sites/default/files/inline-files/Non_Display_Policy.pdf), points 2.4 and 3.5, asks for a separate agreement and fee when values calculated from its data are shared outside. What sellers of data say about a public site, checked on 2026-12-27:

| Seller | Terms |
|---|---|
| [Global Datafeeds](https://globaldatafeeds.in/global-datafeeds-apis/global-datafeeds-apis/pricing-sales/who-can-purchase/) | Its API is for individuals and personal use. Commercial use needs a signed agreement with the exchanges |
| [TrueData](https://www.truedata.in/market-data-apis) | Showing data needs written approval from TrueData and the exchanges. API price on request |
| [EODHD](https://eodhd.com/commercial-pricing) | $499 a month for internal use only. The $2,499 plan comes with an agreement. Its page does not say whether it covers NSE |

## BharatStock on your own computer

Built on 2026-12-27 from its [reference](https://bharatstockapi.com/reference). The first real data was loaded on 2026-12-28. The NAVs of four plans were compared with another public source and were the same. **The portfolios have not been compared with the fund houses.**

**Switching it on** (Windows):

1. Create a free key at https://bharatstockapi.com. Do not share it or save it in the repository.
2. Optional: `$env:FUNDPULSE_FUND_DATA_FUNDS = "..."` with at most 10 exact fund names, separated by commas. Without it, five large funds are followed.
3. In the folder `backend`, run `.\start-with-bharatstock.ps1`. It starts the database, asks for the key without showing it, and starts the backend. Windows encrypts the key for your account and the script saves it in `.fundpulse` in your user folder, outside the project, so it is asked for only once. Programs that run under your account could still read it. `-NewKey` asks again, and `-ForgetKey` deletes the saved key. Do not type the key into a command, because PowerShell saves commands in a file. On another system, set `FUNDPULSE_FUND_DATA_PROVIDER=BHARATSTOCK` and `FUNDPULSE_BHARATSTOCK_API_KEY` without leaving the key in the history of the shell.
4. The first run begins after about 20 seconds. Its result is under Jobs on the admin pages and in the log.
5. Compare the first NAVs and portfolios with the fund house's website.

| Point | How it works |
|---|---|
| Limit | 40 requests a day for a key, counted from 05:30 IST. When it is reached, the run ends and a later one goes on. A run asks only for what should exist by now and is not stored, so a restart costs nothing extra |
| Schedule | Soon after each start, then every 6 hours |
| Fund list | Name, fund house, category, scheme codes, ISINs. Read again after 30 days. Only Growth plans are followed, because each plan costs one request a day |
| NAVs | What the free plan includes, about one year. Later runs read the last 10 days again to notice corrections. The API sends numbers, so zeros at the end of a published NAV are lost: 31.4500 arrives as 31.45 |
| Portfolios | The latest month, from the 11th of the next month. The API gives the first day of the month, and FundPulse stores the last day, on which the portfolio was held. The answers are kept as received |
| Attribution | "Data via BharatStock API", shown beside the data |
| Servers | `staging` and `prod` refuse to start with this source. If its data is copied there, it stays hidden. `private_use_only` in `data_provider` records this |

**Not connected:** its end-of-day prices, which do not move during the day.

**Before any public use:** a paid plan is not enough by itself to be sure. BharatStock gives no warranty that the rights of the original owners are cleared. Its website says that NAVs come from the fund houses, while the description of its Python package says that they are AMFI's. Ask for this in writing.

## Upstox on your own computer

Built on 2026-12-27 from its [documentation](https://upstox.com/developer/api-documentation). **It has only been tested on invented data from a local server. No real request has been made**, because that needs a token.

**Switching it on** (PowerShell, in the window that starts the backend, after the steps for BharatStock):

1. Open https://account.upstox.com/developer/apps#analytics with your own Upstox account, choose the Analytics tab and Generate Token. The [Analytics Token](https://upstox.com/developer/api-documentation/analytics-token/) is free, can only read, and is valid for one year. Do not share it or save it in the repository.
2. Set `$env:FUNDPULSE_PRICE_PROVIDER = "UPSTOX"` and `$env:FUNDPULSE_UPSTOX_TOKEN = "..."`.
3. Start the backend with the profile `local`. BharatStock must fill the portfolios first, because Upstox is asked only about shares that these funds hold. A first run that says "No portfolio of a fund is stored yet" is normal.
4. Estimates appear on trading days from about 09:20 IST, marked "Estimate, accuracy not checked". Compare some prices with another source before relying on them.

| Point | How it works |
|---|---|
| Rights | The [usage policy](https://upstox.com/developer/api-documentation/api-usage-policy/) allows private use without an exchange licence, and storing. It forbids showing the data to others. It does not mention corporate actions separately |
| What is read | The [list of stocks](https://upstox.com/developer/api-documentation/instruments/), quotes, daily candles and corporate actions. No address for an account, holdings, funds or orders is in the code |
| Prices | Every 5 minutes in market hours, rounded to paise. A share without a trade today has no price |
| Previous close | From the quote (`prev_close_price`) |
| Corporate actions | Once a day, one request for each share. Upstox does not promise that its list is complete, so a missing event would distort an estimate. A share whose events cannot be read is left out that day |
| Daily prices | One request for each share. They are adjusted for splits and bonus issues, according to Upstox's staff |
| Limits | 500 requests a minute and 2,000 in 30 minutes. FundPulse waits at least 0.15 seconds between two |
| Servers | `staging` and `prod` refuse to start with this source |

## Stock prices

**No price provider for a public site has been chosen or paid for**, as of 2026-12-27. On your own computer, Upstox can supply prices, see above. NSE's delayed feed is the candidate that the code supports, because Charvit asked for NSE prices and accepts a delay. FundPulse runs on simulated prices until then.

| Source | Age of the prices | May FundPulse use it automatically? | Status |
|---|---|---|---|
| NSE website, including its quote pages and downloads | Varies | **No.** NSE's [terms of use](https://www.nseindia.in/static/nse-terms-of-use), clause 9, prohibit "any systematic or automated data collection activities (including scraping, data mining, data extraction and data harvesting)". Clause 8 restricts copying and storing without written permission | Not used |
| NSE snapshot, delayed 15 minutes ([format v1.31](https://nsearchives.nseindia.com//web/mediaattachment/2026-08/Snapshot_15_CM_v1.31.pdf)) | At least 15 minutes, a file every minute | Yes, with a subscription. List price [₹1,20,000](https://nsearchives.nseindia.com//web/mediaattachment/2026-04/Download_1_min_Snapshot_15_minute_delayed_Tariff.pdf) before tax. The document does not say for which period, probably a year | Adapter built, never connected to NSE |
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

Checked on 2026-12-26. **A public site has no fund list**, because no source gives the right to show one yet. On your own computer, BharatStock can fill it, see above.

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

Checked on 2026-12-26. **No real NAV has been fetched by FundPulse.** For a public site, the source is AMFI's `NAVAll.txt`, which AMFI links on its [download page](https://www.amfiindia.com/net-asset-value/nav-download). Its terms, quoted above, do not permit storing or showing it without written permission. The adapter is built and tested on invented files from a local server.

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

Checked on 2026-12-26. **No fund house is covered on a public site, and no real portfolio file has been downloaded, read or stored.** No fund house had been approved before this module, and none of the four whose terms were read allows this use without written permission.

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

**No source is approved for a public site**, as of 2026-12-27. On your own computer they come from Upstox, see above. The estimate needs the ex-dates of splits, bonus issues, rights issues, demergers and dividends, and a statement for which days the list is complete. Without them, estimates from real prices are withheld. An operator can enter them from a source that permits it, see [OPERATIONS.md](OPERATIONS.md#estimates). Ask for this data together with the price feed.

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
