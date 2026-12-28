# FundPulse: Product Requirements

| | |
|---|---|
| Status | **Accepted for development** on 2026-12-24. Charvit's instruction: "Do not wait for any approval from now onwards". No line-by-line review was recorded |
| Module | 1, Product requirements and technical architecture |
| Date | 2026-12-24 |
| Companion | `SYSTEM_ARCHITECTURE.md` |
| Governing rules | `INSTRUCTIONS.md`, which wins if this document disagrees with it |

**How to read the labels**

- **[Verified]**: read in the linked source on 2026-12-23 or 2026-12-24, in some cases through a cached copy.
- **[Assumption A-n]**: a safe default I chose. It is listed in section 11 and can be changed.
- **[Open Q-n]**: an unresolved question, listed in section 12.
- **Must / Should / Could**: MVP priority. "Could" items are built only if the rest is finished.

---

## 1. Summary

**The core of FundPulse is a live estimate.** It takes current stock prices, applies them to the stocks each mutual fund has disclosed, and estimates how the fund's NAV is moving during the trading day. This is the **indicative intraday NAV (iNAV)**. It is built first. Official NAVs, history, holdings and analytics support it on a public website that needs no account.

"Estimate" means the fund's movement *so far today*. FundPulse does not forecast future prices or NAVs.

**What the estimate needs**

| Input | Used for | Without it |
|---|---|---|
| Stock prices, current and previous close | Each stock's movement today | No estimate |
| Latest disclosed holdings and weights | How much each stock matters to the fund | No estimate |
| Previous official NAV | Turning the movement into rupees | **Percentage movement only**, such as +0.32% |

Three findings from this module shape the MVP:

1. **Permission is needed even for official NAVs.** This affects the rupee estimate and accuracy checks, but not the percentage estimate. AMFI publishes them as a free file, but its [terms of use](https://www.amfiindia.com/terms-of-use) limit the site to "personal and non-commercial use only" and bar storing a significant portion of it. [Verified]
2. **Broker APIs cannot supply iNAV prices.** [Zerodha](https://kite.trade/terms) and [Upstox](https://upstox.com/developer/api-documentation/api-usage-policy) both prohibit public display of their market data. [Verified] An exchange or authorised vendor licence is required.
3. **Whether the iNAV may be shown publicly is a legal question as well as a cost question.** SEBI restricts [sharing real-time price data with third parties](https://www.taxmann.com/post/blog/market-intermediaries-must-not-share-real-time-price-data-with-third-parties-except-for-regulatory-purposes-sebi). [Verified, secondary source]

None of these blocks local development. The MVP is therefore built completely on synthetic data, and each real data source is switched on only after its **launch gate** (section 9) is passed.

## 2. Problem, users and goals

### 2.1 Problem

A fund's NAV is published once per business day, usually at night. Holdings are published periodically in separate AMC files. A person who wants to know what a fund owns, how it compares or what is moving it today must combine many sources, and often cannot tell how old or complete the data is.

### 2.2 Users

| User | Needs | Access |
|---|---|---|
| **Researcher** (individual investor or student) | Find a fund, understand it, see how old the data is | Public, no account |
| **Comparer** (experienced self-directed user) | Compare funds, overlap, risk and holding changes | Public, no account |
| **Market follower** | See the estimated direction of equity funds during market hours | Public, no account |
| **Operator** (authorised administrator) | Run ingestion, fix mappings, watch data quality, control providers | Admin login only |

### 2.3 Goals and measures

| Goal | Measure for the MVP |
|---|---|
| Trustworthy data | 100% of displayed financial values carry a source and an "as of" date |
| Honest estimates | 100% of iNAV displays include the disclaimer, coverage, disclosure date, price time and calculation time |
| Measured accuracy | Every published estimate day is reconciled, or has a recorded reason why not |
| Useful estimate | A user can see any eligible fund's estimated movement today, and the stocks behind it, within two clicks |
| Useful research | A user can go from search to a five-fund comparison without an account |

No numeric iNAV accuracy target is promised, because nothing has been measured yet. Section 6.3 defines how the go/no-go decision will be made.

## 3. Scope

### 3.1 MVP capabilities

Items 6 and 7 are the core and are **built first**, with the parts of items 1, 3 and 5 that they need. Numbers are references, not build order. Section 10 gives the order.

| # | Capability | Priority | Depends on real data from |
|---|---|---|---|
| 1 | Fund explorer and AMC pages | Must | AMFI |
| 2 | Fund detail | Must | AMFI, AMC disclosures |
| 3 | Official NAV and NAV history | Must | AMFI |
| 4 | Historical performance | Must | AMFI; benchmark part needs an index licence |
| 5 | Dated holdings and sector allocation | Must | AMC disclosures |
| 6 | **Indicative NAV tracker and stock contribution** | **Must, first priority** | Licensed prices and AMC disclosures; AMFI only for rupee values |
| 7 | iNAV accuracy | Must, released with item 6 | Items 3 and 6 |
| 8 | Fund comparison, up to five funds | Must | Items 3 to 5 |
| 9 | Stock overlap between funds | Must | Item 5 |
| 10 | Risk analytics | Must for NAV-only metrics; Should for benchmark metrics | AMFI, index licence |
| 11 | Portfolio disclosure changes | Should | Two or more disclosures |
| 12 | Sector analytics | Should | Item 5 |
| 13 | Dashboard and market overview | Must | Whatever is enabled |
| 14 | Methodology and education pages | Must | None |
| 15 | Admin operations | Must | None |

### 3.2 First iNAV scope: domestic equity only

A scheme is eligible only when **all** of these are true:

- It is open-ended and in a domestic equity category.
- Its latest accepted disclosure is no older than 45 calendar days. [Assumption A-1]
- At least 85% of net assets is domestic listed equity. [Assumption A-2]
- Foreign assets are at most 5%, and gross derivative exposure is at most 5%. [Assumption A-2]
- No holding, plan or corporate-action problem is unresolved.

Domestic equity **index funds** act as the first validation group. Their holdings follow a published index, so errors there point mainly to prices or method. Errors in active funds also include trades made after the disclosure.

Not eligible in the MVP: debt, hybrid, arbitrage, fund of funds, international, commodity, solution-oriented and life-cycle schemes. ETFs are left out of the estimate because they have their own exchange-published indicative values and trading prices. These schemes still appear in the explorer with official data, and show "No indicative estimate for this category".

SEBI [revised scheme categories on 26 February 2026](https://www.sebi.gov.in/legal/circulars/feb-2026/categorization-and-rationalization-of-mutual-fund-schemes_99983.html) [Verified, date and title], so categories are stored as dated data, not fixed in code.

### 3.3 Out of scope

Everything that `INSTRUCTIONS.md` section 2 excludes stays excluded, and nothing in this plan reserves room for it. Also out of the MVP: watchlists, alerts, news, native mobile apps, public API keys, bulk export, star ratings, "best fund" labels, buy or sell signals, forecasts and AI commentary.

## 4. User journeys

**J1. Find and understand a fund.** The user opens *Explore Mutual Funds*, searches by name, filters by AMC and category, and opens a scheme. The page shows the official NAV with its date, performance, risk, and holdings with the disclosure date. Plan (Direct or Regular) and option (Growth or IDCW) can be switched and are always visible. *Success: the user can say which NAV date and disclosure date they are looking at.*

**J2. Follow an estimate during the day (the main journey).** The user opens the tracker. Each row shows the fund's estimated movement in percent, with coverage and price time. When an official NAV may be used, the row also shows that NAV and the rupee estimate in separate, differently labelled columns. They open a fund to see contributors and holdings without usable prices. If prices are stale, the estimate stays with a "Stale" label and its time, or is withheld. *Success: the user never mistakes the estimate for the official NAV.*

**J3. Compare funds.** The user adds up to five funds. The page aligns all metrics to one common period and warns when categories, benchmarks or plans differ. The URL can be shared. *Success: no metric is shown side by side for different periods.*

**J4. Check overlap.** The user selects two to five funds and sees common stocks, the overlap percentage for each pair and each fund's disclosure date. A warning appears when those dates differ.

**J5. See what changed in a portfolio.** The user picks two disclosure dates and sees added, removed, increased and reduced positions. The text says these are differences between two dates, not trades with known timing. Quantity change and weight change are separate, because weight also moves with price.

**J6. Judge the estimates.** The user opens *iNAV Accuracy* and sees error by fund, category and date, along with coverage, the number of days, excluded days with reasons, and a comparison with simple baselines.

**J7. Data is missing.** A source fails. The user still sees the last valid data with its age and a clear status. No value is replaced by zero, a guess or demo data.

**J8. Operator resolves a problem.** The operator logs in, sees a rejected disclosure file, reads the validation errors, maps an unknown ISIN, and re-runs that file. The action is recorded in the audit log.

## 5. Functional requirements

### 5.1 Fund explorer and AMC pages

| ID | Requirement | Priority |
|---|---|---|
| FE-1 | Search by scheme name, AMC, AMFI scheme code or ISIN | Must |
| FE-2 | Filter by AMC, category, plan, option and iNAV eligibility | Must |
| FE-3 | Sort by name, NAV date and available return periods; missing values always sort last | Must |
| FE-4 | Server-side pagination, 25 per page by default, 100 maximum | Must |
| FE-5 | Search, filters, sort and page are stored in the URL | Must |
| FE-6 | Plans and options of one scheme are grouped, not listed as unrelated funds | Must |
| FE-7 | AMC page lists its schemes and links to the official AMC site | Must |
| FE-8 | Merged, renamed or closed schemes stay reachable and are labelled | Should |

### 5.2 Official NAV

| ID | Requirement | Priority |
|---|---|---|
| ON-1 | Show the source value unchanged, with its applicable date, source and fetch time | Must |
| ON-2 | Show NAV history as a chart and an accessible table | Must |
| ON-3 | Never fill missing dates with made-up points; carry-forward used inside a calculation is documented | Must |
| ON-4 | Keep both versions when a source corrects a NAV, and mark the current one | Must |
| ON-5 | Label a NAV as late when it is older than expected for that scheme and trading day | Must |

### 5.3 Indicative NAV tracker and contribution

| ID | Requirement | Priority |
|---|---|---|
| IN-1 | Show official NAV and iNAV in separate labelled fields; never merge or substitute them | Must |
| IN-2 | Always show estimated movement in percent. Show the rupee iNAV, rupee change, base NAV and base NAV date only when the previous official NAV is available and licensed | Must |
| IN-2a | Without that base NAV, say "Percentage estimate only". Never use a guessed, old or rebuilt base | Must |
| IN-3 | Show coverage, disclosure date, oldest and newest price time, price source, calculation time and methodology version | Must |
| IN-4 | Show the mandatory disclaimer next to every iNAV, not only in the footer | Must |
| IN-5 | List missing, stale, suspended and unmapped holdings | Must |
| IN-6 | Withhold the estimate when a quality rule fails, and say why | Must |
| IN-7 | Show the largest positive and negative estimated contributors, in percentage points | Must |
| IN-8 | Freeze after the session with "Last estimate at ..."; show nothing new on holidays | Must |
| IN-9 | State the feed delay in words, for example "Prices delayed by at least 15 minutes" | Must |
| IN-10 | Chart the day's stored estimates, leaving gaps where none were produced | Should |

The exact disclaimer, from `INSTRUCTIONS.md`:

> Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or a guarantee of the NAV applicable to any purchase or redemption.

**Naming decision.** `INSTRUCTIONS.md` suggests the menu name "Live NAV Tracker", and also forbids calling delayed data live. The first feed will be delayed. This plan uses **"Indicative NAV Tracker"** in the interface until a feed that justifies "live" is licensed. [Assumption A-3]

### 5.4 Performance

| ID | Requirement | Priority |
|---|---|---|
| PF-1 | Absolute returns for 1 week, 1, 3 and 6 months, and 1 year; CAGR for 3, 5 and 10 years and since inception | Must |
| PF-2 | Periods longer than one year are annualised, and shorter ones are not | Must |
| PF-3 | Return is blank with a reason when history is insufficient | Must |
| PF-4 | Compute performance from Growth options. Show IDCW returns only when distribution data supports a total-return calculation | Must |
| PF-5 | Rolling 1- and 3-year returns with minimum, median and maximum | Should |
| PF-6 | Compare with the scheme's stated benchmark using a Total Return Index, only when licensed | Should |
| PF-7 | Show the start date, end date and formula for every figure, and state that past performance may not be sustained | Must |

### 5.5 Holdings, changes and sectors

| ID | Requirement | Priority |
|---|---|---|
| HO-1 | Show each disclosure with its "as of" date, publication or fetch date, and source link | Must |
| HO-2 | Show instrument, ISIN, type, sector, weight, and quantity and market value where disclosed | Must |
| HO-3 | Show cash, debt, derivatives, foreign and "other" lines; total weights are shown, never forced to 100% | Must |
| HO-4 | Let the user open older disclosures | Must |
| HO-5 | Compare any two disclosures of the same scheme | Should |
| HO-6 | Adjust quantity changes for splits and bonuses, or mark them "not adjusted" | Should |
| SE-1 | Show sector weights, change between disclosures and concentration | Should |
| SE-2 | Name the sector classification in use, and show unmapped weight as "Unclassified" | Must |

### 5.6 Comparison and overlap

| ID | Requirement | Priority |
|---|---|---|
| CO-1 | Compare two to five schemes and reject a sixth with a clear message | Must |
| CO-2 | Use one common end date and common periods | Must |
| CO-3 | Warn about differing category, benchmark, plan or disclosure date | Must |
| OV-1 | For each pair, overlap = sum of the smaller of the two weights for each common ISIN | Must |
| OV-2 | Show common stocks and the weight in each fund | Must |
| OV-3 | Count domestic equity only, and say so. Cash and debt never count as overlap | Must |

### 5.7 Risk

| ID | Requirement | Priority |
|---|---|---|
| RI-1 | Volatility, maximum drawdown and holding concentration | Must |
| RI-2 | Sharpe and Sortino, once a risk-free source is approved [Open Q-9] | Should |
| RI-3 | Alpha, beta and tracking error, once benchmark rights exist | Should |
| RI-4 | Show period, frequency, observation count, annualisation, benchmark and risk-free rate with each metric | Must |

### 5.8 Dashboard and market overview

| ID | Requirement | Priority |
|---|---|---|
| MO-1 | Show market session status in IST, including holidays and special sessions | Must |
| MO-2 | Show category performance from official NAV, with the scheme count and calculation method | Must |
| MO-3 | Show estimated movers only when Gate C is open, and only for schemes meeting the coverage rule | Must |
| MO-4 | Show freshness for each data domain | Must |
| MO-5 | Lists are neutral sorts on a named metric and period, never "best" or "recommended" | Must |

The **dashboard** is a short entry page: session status, freshness, top-level summaries and links. **Market overview** holds the full category and mover tables. Both use the same API data.

### 5.9 iNAV accuracy

| ID | Requirement | Priority |
|---|---|---|
| AC-1 | Match an estimate with the official NAV of the **same scheme plan and same date** only | Must |
| AC-2 | Record signed, absolute and percentage error, coverage and methodology version | Must |
| AC-3 | Show median, mean and 95th percentile absolute error, with the number of observations | Must |
| AC-4 | Show days excluded from accuracy, with reasons | Must |
| AC-5 | Compare with two baselines: "no change", and benchmark return where licensed | Should |
| AC-6 | Changing the method never rewrites old results; versions are reported separately | Must |

Built in Module 17 as `ACC-1`, on invented data. The benchmark baseline of AC-5 is missing, because index levels are not licensed.

### 5.10 Admin operations

| ID | Requirement | Priority |
|---|---|---|
| AD-1 | Login for authorised operators, with no public sign-up | Must |
| AD-2 | See job runs, counts, errors and next run; start a permitted job manually | Must |
| AD-3 | Review rejected data, resolve mappings and reprocess | Must |
| AD-4 | Upload an official AMC disclosure file for ingestion. This is public fund data only | Must |
| AD-5 | Enable or disable a provider or iNAV publication immediately | Must |
| AD-6 | Record each provider's rights, evidence link and review date | Must |
| AD-7 | Append-only audit log of every admin change | Must |

Built in Module 18, except for these parts: missing fund names and ISINs are entered on the server and not on a page (AD-3), disclosure files are uploaded by command (AD-4), and the release of iNAV is changed in the database (AD-5). A source is stopped at once by pausing its jobs and removing its rights.

### 5.11 Acceptance rules for every public page

1. Loading, empty, partial, stale, error and unavailable states are designed and tested.
2. Each value shows units, "as of" date or time, and source.
3. The page works by keyboard and from a 360 px wide screen upward.
4. Simulated prices show a permanent "Simulated stock prices" banner on every page. Lists and comparisons of invented funds say "Demo data, not real funds".

## 6. Data and calculation requirements

### 6.1 Facts the product must respect

| Fact | Consequence |
|---|---|
| The [AMFI NAV file](https://portal.amfiindia.com/spages/NAVAll.txt) has scheme code, two ISIN fields, scheme name, plan, option, NAV and date, separated by semicolons [Verified] | The parser must check the header. Many older examples online omit the plan and option columns |
| NAV publication time depends on the scheme: one [SID](https://portal.amfiindia.com/spages/14666.pdf) says by 11 PM each business day, [another](https://www.sebi.gov.in/sebi_data/mutualfundfile/jun-2026/1781686645928.pdf) says by 10 AM the next business day [Verified] | Ingestion needs evening and next-morning passes, and lateness is judged per scheme |
| AMCs disclose portfolios periodically. The long-standing monthly rule is 10 days after month-end; I could not confirm the wording in the 2026 rules [Open Q-4] | A monthly portfolio can be up to about 41 days old before its replacement appears |
| Since 7 December 2026 continuous cash trading ends at 3:30 PM and the [closing auction](https://newsonair.gov.in/sebi-revises-timings-and-operational-framework-of-closing-auction-session/) runs from 3:30 to 3:40 PM; it covers [F&O stocks in phase 1](https://support.zerodha.com/category/trading-and-markets/trading-faqs/general/articles/closing-auction-session) [Verified] | Session times are dated configuration. The last intraday price can differ from the official close |

### 6.2 iNAV method for the MVP (proposal, version `EQ-1`)

Built on 2026-12-26. [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md) has the rules that apply, including what this proposal left open.

The full specification belongs in `FINANCIAL_CALCULATIONS.md` and must be written and hand-checked before the engine is built. The proposed approach is:

1. **Start** with the latest eligible disclosed holdings.
2. **Update the weights.** Disclosed weights are from month-end, so each one is moved forward to the previous close with corporate-action-adjusted prices, then all are rescaled:
   `w_i = w0_i × (P_i,prev / P_i,disclosure) ÷ Σ_j [w0_j × (P_j,prev / P_j,disclosure)]`. Cash-like lines use a price ratio of 1.
3. **Find each stock's return today** against its adjusted previous close.
4. **Handle missing prices openly.** The equity part of the fund is assumed to move like the average of its priced holdings:
   `R = W_equity × ( Σ_priced w_i × r_i ÷ Σ_priced w_i )`. This is an explicit proxy, never a silent zero.
5. **Assume zero intraday return** for cash-like lines, and disclose it.
6. **Percentage estimate:** `R`. Steps 1 to 5 use only prices and holdings, so this needs no official NAV.
   **Rupee estimate:** `iNAV = previous official NAV × (1 + R)`, only when that NAV is available and licensed.
7. **Coverage** = priced equity weight ÷ total equity weight.

**Worked example (synthetic).** Base NAV is 100.0000. Stock A is 40% and up 1.00%, stock B is 30% and down 0.50%, stock C is 20% with no price, and cash is 10%.

- Priced sum = 0.40% − 0.15% = 0.25%
- Average of priced holdings = 0.25% ÷ 70% = 0.357143%
- R = 90% × 0.357143% = 0.321429%, so iNAV = **100.3214**
- Without the base NAV, the same result would be shown only as **+0.32%**
- Coverage = 70 ÷ 90 = **77.78%**, so either form would be **withheld** under the rule below

| Coverage | Behaviour [Assumption A-4] |
|---|---|
| 95% or more | Show |
| 85% to below 95% | Show with "Partial coverage" |
| Below 85% | Withhold and explain |

**Known gaps in `EQ-1`:** trades since disclosure, expenses, dividend accrual, derivatives, fund flows, and fair-value adjustments. An IDCW payout also lowers the NAV on its record date, so rupee estimates for IDCW plans are withheld on known distribution dates. If the previous official NAV is missing, only the percentage is shown.

### 6.3 Validation before public release

1. **Hand-checked tests** for every rule above.
2. **End-of-day validation.** Run `EQ-1` with licensed closing prices and compare with official NAVs. This needs no intraday feed, so it tests the idea before the larger spend. It does need official NAVs, so the right to use them for testing must be confirmed too (Q-5).
3. **Shadow run.** Compute intraday estimates without showing them for at least 60 trading days. [Assumption A-5]
4. **Decision.** Release only if the median absolute error beats the "no change" baseline, no unexplained error pattern remains, and Charvit approves the published results.

### 6.4 Data rules

- Financial values are decimals from source to screen. No binary floating point is used for NAV or money.
- Times are stored in UTC and shown in IST with the zone label.
- Missing is different from zero everywhere: database, API and interface.
- Every record can be traced to a provider, a fetched file or response, and an ingestion run.

## 7. Non-functional requirements

These are initial targets [Assumption A-6], to be checked by measurement before launch.

| ID | Area | Requirement |
|---|---|---|
| NF-1 | Speed | API p95 under 500 ms for standard reads and under 1.5 s for comparison and overlap, at 50 requests per second |
| NF-2 | Page load | Largest Contentful Paint under 2.5 s at the 75th percentile on mobile |
| NF-3 | Calculation | One iNAV cycle for all eligible schemes finishes in under 60 s |
| NF-4 | Availability | 99.5% monthly for public pages, measured in market hours and overall |
| NF-5 | Recovery | Lose at most 24 hours of data; restore within 8 hours; test restore before launch |
| NF-6 | Accessibility | WCAG 2.2 AA. Gains and losses never rely on colour alone. Charts have table alternatives |
| NF-7 | Browsers | Current and previous major versions of Chrome, Edge, Firefox and Safari |
| NF-8 | Security | No secrets in source or browser code; admin protected as in the architecture; no known critical vulnerabilities at release |
| NF-9 | Privacy | No accounts or profiling. No analytics cookies in the MVP. IP addresses are kept only in security logs |
| NF-10 | Traceability | Any published estimate can be explained from its stored inputs and method version, within licence retention limits |
| NF-11 | Maintainability | Module boundaries are checked by automated tests; calculation code has at least 90% branch coverage |
| NF-12 | Language | English, with Indian number formats such as ₹12,34,567.89 and dates such as 24 Dec 2026 |

## 8. Compliance requirements

This is product planning, not legal advice. Qualified Indian review is required before launch.

| Topic | What was found | Product response |
|---|---|---|
| Research Analyst rules | The [regulations](https://www.sebi.gov.in/sebi_data/attachdocs/oct-2026/1792127227860.pdf) cover people who provide research services "for consideration", including reports and buy, sell or hold views. They do not mention rankings [Verified] | No recommendations, ratings, targets or "best" labels. Counsel confirms whether analytics or rankings trigger registration [Open Q-3] |
| Performance claims | SEBI's [January 2025 clarification](https://apmiindia.org/storagebox/images/Circulars/DetailsClarifications%20on%20provisions%20related%20to%20Association%20of%20Persons.pdf) restricts regulated entities from associating with people who give unregistered advice or make performance claims about securities [Verified] | Show dated, reproducible history only. Ask counsel whether this affects exchange or vendor contracts |
| Price data | The [2024 circular](https://apmiindia.org/storagebox/images/Circulars/Norms%20for%20sharing%20of%20real%20time%20price%20data%20to%20third%20parties.pdf) restricts real-time sharing, and a [May 2026 circular](https://taxguru.in/sebi/sebi-sets-conditions-educational-real-time-market-data.html) sets a [30-day lag](https://rhnvrm.github.io/stock-market-circulars/circulars/sebi/2026/sebi-2026-05-08-f960395efda8fe26-norms-for-sharing-and-usage-of-price-data-for-educational-purposes/) for education and awareness use [Verified, secondary for 2026] | Do not rely on an "education" label for intraday data. Use a commercial licence and obtain a written view [Open Q-2] |
| Index data | [Nifty Indices terms](https://niftyindices.com/terms-of-use) limit the site to personal, non-commercial use and bar automated collection [Verified] | Benchmark features stay off until licensed |
| Cyber security and privacy | CERT-In log and incident rules and the DPDP Act may apply to the operator [Open Q-8] | Architecture allows 180-day logs held in India; collect almost no personal data |

## 9. Launch gates

Development and automated tests need none of these. Each gate controls **real data in a public environment**.

| Gate | Unlocks | Evidence needed |
|---|---|---|
| **A. Official NAV** | Explorer, NAV, performance, NAV-only risk | Written AMFI permission, or an equivalent licensed source |
| **B. Disclosures** | Holdings, overlap, changes, sectors, and the weights used by the estimate | A rights check for each AMC source, and an approved sector classification |
| **C. Indicative NAV** | Percentage estimate, contributors and movers. Rupee iNAV and published accuracy also need Gate A | Gate B, a price licence covering derived public display, legal view, and section 6.3 passed |
| **D. Benchmarks** | Benchmark returns, alpha, beta, tracking error | Index data licence |
| **E. Public launch** | Any public site | Legal review, security check, restore test, Charvit's approval |

**The first launch target is B, C and E**, which allows percentage estimates with their contributing stocks. Gate A adds rupee values. If C is delayed for long, launching research pages with A, B and E is a fallback that Charvit would have to choose. Closed features are hidden from navigation, not shown empty.

### Published price-data costs, for planning

| Option | List price, before tax | Notes |
|---|---|---|
| NSE end of day | [₹1,00,000](https://nsearchives.nseindia.com//web/mediaattachment/2026-04/Download_End_of_the_Day_Data_Tariff_20260424120810.pdf) | Fits step 2 of validation |
| NSE 1-minute snapshot, delayed 15 minutes | [₹1,20,000](https://nsearchives.nseindia.com//web/mediaattachment/2026-04/Download_1_min_Snapshot_15_minute_delayed_Tariff.pdf) | **Starting choice.** Lowest cost, and Charvit accepted delayed data on 2026-12-24. Not live |
| NSE 5-minute snapshot | [₹4,20,000](https://nsearchives.nseindia.com//web/mediaattachment/2026-03/NSE_Pricing_file_-_Domestic_clients_20260309171343.pdf) | Closest affordable match to "live", and a possible upgrade. 3.5 times the delayed price |
| NSE real-time website snapshot | [₹29,20,000](https://nsearchives.nseindia.com//web/mediaattachment/2026-03/NSE_Pricing_file_-_Domestic_clients_20260309171343.pdf) | True real time, about 7 times the 5-minute price |

Prices are per year and per medium in NSE's April 2026 price file; a website and a mobile app are separate media. **They do not establish that derived mutual fund estimates are covered.** NSE's [non-display policy](https://nsearchives.nseindia.com/web/sites/default/files/inline-files/Non_Display_Policy.pdf) says redistributing derived data externally needs a separate agreement and fees. [Verified] Get a written quote. [Open Q-1]

The engine works the same with any of these feeds, so it starts with delayed data and can be upgraded later. Buying any feed still needs Charvit's go-ahead. Development uses a synthetic price feed that changes through a simulated trading day.

## 10. Release plan

| Stage | Contents | Data |
|---|---|---|
| **M1. Live estimate (core)** | Minimum scheme and stock data, holdings, stock prices, estimate engine, tracker, contributing stocks, admin basics | Synthetic locally; Gates B and C for public |
| **M2. Official NAV and accuracy** | NAV ingestion and history, rupee iNAV, reconciliation, accuracy | Synthetic locally; Gate A for public |
| **M3. Research** | Full explorer, performance, risk, comparison, overlap, changes, sectors | Synthetic locally; Gates A, B and D as listed |
| **M4. Launch readiness** | Hardening, monitoring, restore test, legal content | Gate E |

M1 is built first, but its **public** release also needs the accuracy check in section 6.3, which uses the reconciliation work from M2. This is a dependency order. It does not start any module.

## 11. Assumptions

| ID | Assumption | Change it when |
|---|---|---|
| A-1 | A disclosure older than 45 days is too old for an estimate | Q-4 is answered or validation shows a better limit |
| A-2 | Eligibility needs at least 85% domestic equity, at most 5% foreign and at most 5% gross derivatives | Validation shows error by exposure |
| A-3 | The interface says "Indicative NAV Tracker" instead of "Live NAV Tracker" | Charvit prefers otherwise, and the feed is genuinely real time |
| A-4 | Coverage bands are 95% and 85% | Validation supports other values |
| A-5 | The shadow run lasts 60 trading days | Not shortened without Charvit's approval |
| A-6 | Section 7 targets suit an early public site | Load tests or usage show otherwise |
| A-7 | iNAV refreshes every 5 minutes, whatever faster feed is bought | A user need justifies more |
| A-8 | FundPulse may become commercial, so personal-use terms are treated as insufficient | Charvit confirms a permanently non-commercial project, and the source agrees in writing |
| A-9 | The MVP is a responsive website only | A mobile app would need separate data fees and approval |

## 12. Open questions

| ID | Question | Who can answer | Blocks |
|---|---|---|---|
| Q-1 | Which licence covers public display of iNAV derived from prices for non-ETF funds, and at what price? | NSE Data & Analytics, BSE or an authorised vendor | Gate C |
| Q-2 | May a commercial site publish estimates derived from delayed or real-time prices under SEBI's price-data circulars? | Securities counsel | Gate C |
| Q-3 | Do analytics, sorted lists or estimates trigger SEBI registration? | Securities counsel | Gate E |
| Q-4 | What are the exact portfolio disclosure deadlines and formats under the SEBI (Mutual Funds) Regulations, 2026 and the March 2026 Master Circular? | Read the SEBI text in the data-source module | iNAV age rule |
| Q-5 | Will AMFI permit storage, display and commercial use of NAV data? | AMFI, in writing | Gate A, and accuracy testing |
| Q-6 | What does each AMC allow for its portfolio files, and how varied are the formats? | AMC terms and sample files | Gate B |
| Q-7 | Which source of sector classification and corporate actions can be licensed? | Exchange or vendor | Gates B and C |
| Q-8 | Which CERT-In and DPDP duties apply to the operator? | Counsel | Gate E |
| Q-9 | Which risk-free rate series and rights should be used? Fund houses use TREPS or MIBOR. No usage rights are confirmed, see `DATA_SOURCES.md` | Data-source research | RI-2 |
| Q-10 | Which benchmark TRI licence is affordable? | NSE Indices, BSE index provider | Gate D |

**Recommended first step on these:** ask NSE about Q-1 first, because the core estimate depends on it. Q-5 to AMFI comes second. Neither blocks coding.

## 13. What was accepted

Charvit's go-ahead of 2026-12-24 is taken to cover:

- The live price-based estimate as the core, built first.
- Percentage movement without an official NAV, and rupee values only with one.
- The MVP list in section 3.1 and the domestic-equity rule in section 3.2.
- Building on synthetic data, with real sources behind the gates in section 9.
- `EQ-1` as the method to specify and test, not yet as a validated method.
- The name "Indicative NAV Tracker".
- The assumptions in section 11.

It does **not** cover any purchase, licence, deployment or contact with an outside organisation.
