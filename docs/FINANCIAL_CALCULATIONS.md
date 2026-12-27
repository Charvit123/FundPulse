# FundPulse: Financial Calculations

How each published figure is calculated. Code must follow this page, and a change that alters a published figure needs a new version.

| Method | Version | Status |
|---|---|---|
| Change of a stock price | | Built. See the end of this page |
| Historical performance | `PERF-1` | Built on 2026-12-26. Not reviewed by a finance professional |
| Concentration, industries, overlap and portfolio changes | `PORT-2` | Built on 2026-12-26. Not reviewed by a finance professional |
| Indicative NAV | `EQ-1` | Built on 2026-12-26. Not reviewed by a finance professional, accuracy not measured on real data, not released for real data |
| Accuracy of the indicative NAV | `ACC-1` | Built on 2026-12-26. Not reviewed by a finance professional. Has run on invented data only |
| Risk metrics | `RISK-1` | Built on 2026-12-26. Not reviewed by a finance professional. Metrics that need a benchmark or a risk-free rate have no approved data |
| Sector analytics | `SECT-1` | Built on 2026-12-26. Not reviewed by a finance professional |

No earlier approved methodology for returns existed. `PERF-1` follows requirements PF-1 to PF-7. Rules those leave open were decided here, and section 9 lists them.

# Historical performance, `PERF-1`

## 1. Input

- Only official NAVs, as published. Never an estimate.
- The current value of each day. When a source corrects a NAV, returns use the corrected value from then on.
- Only sources with both the right to display and the right to derive figures.
- **Observation frequency:** one NAV for each day on which one was published. Missing days are never filled in, interpolated or treated as zero.

## 2. Formulas

`S` is the NAV at the start, `E` the NAV at the end, and `d` the calendar days between their two NAV dates.

| Figure | Formula | Used for |
|---|---|---|
| Absolute return | `E / S - 1` | Every period |
| CAGR, return per year | `(E / S) ^ (365 / d) - 1` | Only periods longer than one year |
| Daily return | `E / S - 1`, where `S` is the NAV before `E` | Each NAV |
| Rolling return | The absolute return for 1-year windows, CAGR for 3 and 5 years | Each NAV as the end |

A return over one year or less is never annualised.

## 3. Period boundaries

| Period | Should start |
|---|---|
| 1D | 1 day before the end |
| 1W | 7 days before |
| 1M, 3M, 6M | The same day of the month, that many months earlier |
| 1Y, 3Y, 5Y, 10Y | The same date, that many years earlier |
| Since the first NAV | The first NAV that FundPulse has. This can be much later than the fund's launch, so it is not called "since inception" |

- If the earlier month is shorter, its last day is used. One month before 31 December is 30 November.
- **End date, one fund:** its latest NAV. A closed fund ends at its own last NAV, and the date is shown.
- **End date, several funds:** the latest day that every up-to-date fund has reached. A fund that is more than 5 days behind the newest one does not count for this.

## 4. Missing NAVs

If a boundary day has no NAV, the latest one before it is used, from at most **5 calendar days** earlier. The dates and NAVs that were used are always shown, and `d` counts the real days between them. If there is none, no return is shown, with one of these reasons:

| Code | Meaning |
|---|---|
| `NOT_ENOUGH_HISTORY` | The first NAV is later than the start of the period |
| `NO_NAV_NEAR_START` | No NAV within 5 days before the start |
| `NO_NAV_NEAR_END` | No NAV within 5 days before the common end date |
| `NO_NAV` | No NAV was received, or it may not be shown |
| `NOT_PERMITTED` | The source has not allowed calculations |
| `PAYOUT_DATA_MISSING` | IDCW option, see section 6 |
| `OPTION_NOT_SUPPORTED` | Bonus option, or an option that the source does not name |

**Large changes.** A period that contains a NAV more than 20% away from the one before it is still calculated, but marked. The cause can be a market fall, missing days, or a changed unit value, which would make the return wrong. When a NAV is corrected or arrives late, the next one is compared again.

## 5. Rolling returns

One period ends on each day with a NAV, if the history reaches back far enough. Its start follows sections 3 and 4. Periods without a NAV near their start are skipped and counted. The summary gives the minimum, the median, the maximum and the number of periods. With an even number, the median is halfway between the two middle values.

The periods overlap, so their number is not a number of independent results.

## 6. IDCW and total return

- **Growth option:** nothing is paid out, so the NAV return is the total return after the fund's expenses. Exit loads and taxes are not included.
- **IDCW option:** each payout lowers the NAV, so a return from the NAV alone would be too low. Returns are not shown, because no source of payouts is approved.
- **Bonus and unknown options:** not shown.

If payout data becomes available, the planned method is to reinvest each payout `D` at the ex-payout NAV `N` of its date: units grow by `1 + D / N`, and the total return is `(E / S) x product of (1 + D / N) - 1`. **This is not built.** It also needs a rule for tax deducted before payout.

## 7. Benchmark

**Not available.** No index data is licensed (Gate D). The API and the pages say so, and show the name of the stated benchmark when a source gives it.

When data exists, the comparison must use the Total Return Index of the stated benchmark, which SEBI requires of mutual funds in its [circular of 4 January 2018](https://www.sebi.gov.in/sebi_data/attachdocs/jan-2018/1515066187290.pdf), with the same two dates as the fund. An index level is needed on both dates.

## Comparing funds

The across-funds list gives a warning when results are not like-for-like: different categories, Direct mixed with Regular plans, or NAVs from different days. It leaves out "1D" and "since the first NAV", because the second starts on a different day for each fund. It is sorted by name, never by return.

The comparison of two to five funds uses the same returns with one end date, the latest day that every up-to-date fund has reached. An unknown category, benchmark, plan or option never counts as "different". It gives a warning of its own, that it could not be checked.

**Growth of 100:** each NAV `N` as `N / S × 100`, where `S` is the fund's NAV at the common start, found with the rule of section 3. It is rounded once, half to even to 4 decimals. "Longest shared" starts on the first day on which every up-to-date fund had a NAV. A fund that started on the end date itself does not shorten it. NAVs of 3 and 10 give 100.0000 and 333.3333 (`GrowthOf100Test`). A gap in the NAVs is a gap in the line, and nothing is filled in.

The comparison also shows standard deviation and maximum drawdown, as defined in [`RISK-1`](#risk-metrics-risk-1). They count whole weeks, so they can end up to six days before the returns.

## 8. Precision and worked examples

Division uses `BigDecimal` with 16 digits. `BigDecimal` has no fractional powers, so CAGR uses one double-precision power, which tests compare with 50-digit results. Rounding happens once, at the end: 4 decimals of a percentage, half to even. Pages show 2 decimals, rounded half away from zero from those 4.

All values are invented. Each example is a unit test in `ReturnMathTest`, `PeriodReturnTest` or `RollingReturnsTest`.

| Case | By hand | Result |
|---|---|---|
| Absolute return, 100.00 to 112.50 | 112.5 / 100 = 1.125 | +12.5000% |
| Absolute return, 50 to 45 | 45 / 50 = 0.9 | -10.0000% |
| CAGR, 100 to 133.1 in 1095 days | 1.331 = 1.1 x 1.1 x 1.1, over 3 x 365 days | +10.0000% |
| CAGR, 100 to 72.9 in 1095 days | 0.729 = 0.9 x 0.9 x 0.9 | -10.0000% |
| CAGR, 100 to 133.1 in 1096 days | One leap day more: 1.331 ^ (365 / 1096) | +9.9904% |
| 3 years to 24 December 2026, 20 to 24 | 24 December 2023 was a Sunday, so the start is Friday 22 December. 1098 days, 1.2 ^ (365 / 1098) | +20.0000% in all, +6.2482% per year |
| 1-year rolling returns of +10%, -20%, +25% and +5% | Sorted: -20, 5, 10, 25. (5 + 10) / 2 | Median +7.5000% |

## 9. Decisions and limits

| Decision | Reason and alternative |
|---|---|
| Years of 365 days, counting real days | Correct when a boundary moves to an earlier day. Using exactly 3 years gives slightly different figures, so other websites can differ in the second decimal |
| At most 5 days back | Covers a weekend with holidays. A longer reach would change the period without saying so |
| The day before, never after | The value an investor could have known on that day |
| 1-year returns are absolute | Requirement PF-2. For 365 days, both formulas give the same result |
| Calendar months, not trading days | The trading calendar starts on 7 December 2026, so it cannot be used for history |

- "1D" means the change from the previous published NAV. If a trading day's NAV is missing, it covers more than one trading day. The dates show it.
- A changed face value or unit split is not adjusted, only marked by the 20% rule. Smaller ones are not noticed.
- Whether publishing returns needs a registration, or a certain format, is not settled. SEBI's [circular of 15 March 2017](https://www.sebi.gov.in/sebi_data/attachdocs/1489580582241.pdf) has rules for performance advertisements by mutual funds. It needs qualified review before launch.

## 10. Median of a category

Used by the dashboard and the Market Overview page.

- One plan of each fund: Direct, Growth. Funds that have ended, funds without a known category and funds without such a plan are left out.
- All funds share one end date, as defined under [Comparing funds](#comparing-funds). One fund that is up to 5 days behind moves the date back for all.
- The median of the funds that have a return over the period, per year for periods over one year. With an even number it is the average of the middle two. The number of funds is always given.
- Funds count the same. An average by fund size is not possible, because no source of fund sizes is approved.
- Funds that have closed or merged are missing, so the median of long periods can look better than what all investors of that time received.

| Returns | Median |
|---|---|
| 8%, 12%, 10% | **10%** |
| 8%, 12%, 10%, 11% | (10 + 11) / 2 = **10.5%** |

# Portfolio figures, `PORT-2`

Used by the fund comparison and Stock Overlap, on the latest disclosed portfolio of each fund, and by the changes between two portfolios of one fund. They compare public funds and say nothing about what a person has invested.

`PORT-2` replaced `PORT-1` on 2026-12-26. It follows recorded ISIN changes and mergers, and adds sector overlap, the 5 largest and portfolio changes. Without recorded events, every figure of `PORT-1` is the same.

## 1. Rules

Weights are percent of net assets on the portfolio's own day, as disclosed. They are never adjusted to 100% or moved to today's prices.

| Figure | Rule |
|---|---|
| Position | Lines with the same ISIN added up. Lines without an ISIN are never joined by name. Cash and derivatives are not positions, and neither is a total of zero or less |
| Largest holding | The largest position |
| 5 and 10 largest together | The sum of the five or ten largest positions, or of all when there are fewer |
| Industry | Sum of the weights of Indian and foreign shares with the same industry name in the file, apart from letter case and spaces. Between funds, rows are joined by the same rule only |
| Overlap of two funds | For each ISIN of an Indian share that both hold, the smaller of its two weights, added up: Σ min(weight in A, weight in B) |
| In common, per fund | The weight in that fund of the shares that count in the overlap |
| Sector overlap | The same sum over industry names, for Indian and foreign shares. Lines without an industry are never matched |

- **A missing weight is never zero.** Lines without one are left out and counted. A common share with a missing weight is counted beside the overlap.
- Overlap needs an ISIN. The weight of Indian shares without a valid one is shown, because the true overlap can be higher by up to that much.
- Two equal portfolios overlap by the weight of their shares, not by 100%, because cash and debt do not count.
- If one of the portfolios has no Indian shares with an ISIN, there is no percentage. It is not 0%.
- Portfolios of different days are compared with a warning.
- Sector overlap has no percentage when a portfolio names no industries. Between fund houses it can be too low, because the same business can have two names.
- Overlap has no "good" or "too high" value here.

## 2. Worked examples

| Case | By hand | Result |
|---|---|---|
| Shares A, B, C with 8, 5 and 3%, against B, A, D with 7, 2 and 9% | A: min(8, 2) = 2. B: min(5, 7) = 5 | **7%** |
| The same portfolio twice, 60% and 30% in shares, 10% cash | 60 + 30 | **90%** |
| One share in two lines of 3% and 4%, against 10% | min(3 + 4, 10) | **7%** |

These are tests in `OverlapCalculatorTest`. Concentration and industries are tested in `PortfolioFiguresTest`.

**Decided here:** cash and derivatives are left out of the largest holdings, because "TREPS" as the largest holding says nothing about concentration. The Herfindahl index is not calculated, because it needs all weights and says little to most readers. Industries are the fund houses' own words, because no sector classification with confirmed usage terms was found.

## 3. Changes between two portfolios

Two disclosed portfolios of one fund, by default the latest and the one before it. Lines with the same ISIN are added up and followed by ISIN, and a line with a weight of zero still counts as listed. **These are differences between two dated files, not trades.** A weight also changes when prices move, or when money enters or leaves the fund.

| Change | Rule |
|---|---|
| New, no longer listed | A position is only in the later, or only in the earlier file. Also when its weight is not known |
| Higher, lower weight | Later weight minus earlier weight, in percentage points of net assets |
| Same weight | The difference is below 0.01 points |
| Weight not given | It is in both files, and at least one weight is not known. There is no difference |

- A new position has no earlier weight. It is not shown as 0%, and there is no difference.
- The quantity is compared separately (more, fewer, same) and is **not adjusted for splits or bonus issues**. It is not compared when an event of section 4 applies.
- Cash and derivatives are only in the changes by asset type. Lines without a valid ISIN are listed apart, because joining them by name would be a guess.
- Sectors are the fund house's own words. A renamed sector looks like one that left and one that is new.

| Case | By hand | Result |
|---|---|---|
| 8% on 31 October, 9.5% on 30 November | 9.5 − 8 | **+1.50 points** |
| 5% and 5.005% | 0.005 is below 0.01 | **Same weight** |
| Not listed, then 4.2% | No earlier weight | **New**, without a difference |

These are tests in `PortfolioChangesTest`.

## 4. Renamed, merged, delisted and unmapped securities

| Situation | Treatment |
|---|---|
| New name, same ISIN | Followed by ISIN. The earlier name is shown when it is clearly different |
| New ISIN, for example after a split | Followed only with an `ISIN_CHANGED` row in `security_event` |
| Merged into another company | With a `MERGED` row, the weight counts for the other company's share |
| Delisted | With a `DELISTED` row, the position stays and gets a note |
| Demerger | Not followed. The new company is a new position |
| No valid ISIN | Never matched. The weight or the lines are shown |

- **No source of these events is approved, so the table is empty** and two ISINs are two securities. See [DATA_SOURCES.md](DATA_SOURCES.md#new-isins-mergers-and-delistings).
- An event counts from its day. For an overlap, that is the later day of the pair's two portfolios, so a third fund never changes the figure of a pair.
- When exactly one new and one no longer listed Indian share have the same company code (the first nine characters of the ISIN), a note says that they are possibly the same company. They are not joined, and no source confirms it.

**Limits:** a split without a recorded event looks like one share that left and one that is new, and lowers the overlap of two funds whose portfolios are from before and after it. Portfolios are weeks old, and changes between the two days are not visible.

# Indicative NAV, `EQ-1`

An estimate of how far a domestic equity fund has moved since the previous close. It is not an official NAV, and it does not replicate one. The approach is the proposal in [PRODUCT_REQUIREMENTS.md](PRODUCT_REQUIREMENTS.md) section 6.2, which Charvit's go-ahead of 24 December 2026 covers. What the proposal left open was decided on 26 December 2026 and is marked **(decided here)**. No finance professional has reviewed it, and its accuracy has not been measured on real data. [`ACC-1`](#accuracy-of-the-indicative-nav-acc-1) says how that is done.

The code is `EquityMethod`. It uses no clock and no database, so the same input always gives the same result.

## 1. Which funds

All of these must be true. Otherwise there is no estimate, and the reason is stored and shown.

| Rule | Otherwise |
|---|---|
| An operator has approved the fund's category for this method | No estimate is made |
| The fund is known to be open-ended | `NOT_OPEN_ENDED` |
| It has not closed or merged | `FUND_ENDED` |
| A portfolio from before today, whose source allows calculations | `NO_PORTFOLIO` |
| The portfolio is at most 45 days old | `PORTFOLIO_TOO_OLD` |
| At least 85% is in Indian shares | `TOO_LITTLE_EQUITY` |
| At most 5% is in foreign shares | `TOO_MUCH_FOREIGN_EQUITY` |
| At most 5% is in derivatives. Long and short positions add up, and a short position in a share counts | `TOO_MANY_DERIVATIVES` |
| At most 5% has an unknown type or is "other" **(decided here)** | `TOO_MUCH_UNCLASSIFIED` |

Debt, hybrid, international and other funds are not covered. Each needs its own method. Do not approve their categories for `EQ-1`.

## 2. Times

- **Valuation time:** the newest price time of the feed, not the time of the calculation. With a feed that is 15 minutes behind, an estimate made at 11:15 is for 11:00.
- It must lie in today's session, from the opening to the end of the closing auction. A price from before the opening is not used, even when it arrives after it.
- **Reference NAV:** the official NAV of exactly the previous trading day. An older NAV is never used, because the movement in between would be missing.
- A price counts only if it is from today's session and at most 30 minutes older than the newest price of the feed.

## 3. Formulas

`w0` is a disclosed weight, `D` the portfolio's day, `C` the previous close and `P` the latest price.

1. **Weights at the previous close.** `w = w0 × C / close on D`, for every share with a usable price. Cash keeps its weight. A share without a usable price is assumed to have grown like the average of the others **(decided here)**. Then every weight is divided by the sum of all lines.
   If no closes of `D` are stored at all, the disclosed weights are used, and the estimate says so: `weightBasis` is `DISCLOSED` instead of `UPDATED` **(decided here)**. The trading calendar starts on 7 December 2026, so this is the case for earlier portfolios.
2. **Return of a share:** `r = P / C - 1`.
3. **Contribution:** `w × r`.
4. **Coverage:** weight of the shares with a usable price / weight of all shares. It is rounded down, so it never seems to reach a limit that it missed.
5. **Movement:** `R = sum of the contributions / coverage`. This assumes that the shares without a usable price moved like the average of the others. The part that is assumed is stored and shown.
6. **Cash and everything else** is assumed not to move today. Its weight is shown.
7. **Value in rupees:** `official NAV of the previous trading day × (1 + R)`, only for Growth options, and only when the NAV's source allows calculations.

| Coverage | Result |
|---|---|
| 95% or more | `COMPLETE`. It is still an estimate |
| 85% to below 95% | `PARTIAL` |
| Below 85% | `WITHHELD`, with `LOW_COVERAGE` |

**Rounding:** calculations use 34 digits. Fractions are stored with 10 decimals, the API gives percentages and rupee values with 4, both rounded half to even, and the site shows 2.

## 4. Shares that cannot be used

They are never treated as unchanged. Each one is stored with its weight and the reason, and lowers the coverage.

| Code | Meaning |
|---|---|
| `NO_WEIGHT` | The portfolio gives no weight. It is listed, but cannot be part of the coverage |
| `NO_ISIN`, `NOT_LISTED`, `AMBIGUOUS_ISIN` | It cannot be matched with one stock |
| `CORPORATE_ACTION` | See section 5 |
| `NO_PRICE`, `STALE_PRICE` | None, or not recent enough. A suspended stock ends up here, because the price source has no usable mark for it |
| `NO_PREVIOUS_CLOSE`, `NO_DISCLOSURE_CLOSE` | A price that is needed for the comparison is missing |
| `LARGE_MOVE` | More than 20% from the previous close, which is more likely a split or an error. A real move of this size is left out too |

## 5. Corporate actions

A split or dividend changes a price without changing what the fund owns. Closes are stored unadjusted, so the affected share is left out **(decided here)**:

- **Dividend:** on its ex-date.
- **Split, bonus issue, rights issue, demerger or other:** on its ex-date, and when the weights use the close of `D`, from then until the next portfolio.

For real prices, a source must also confirm that its list is complete for the days that are compared. Without that, "no split is known" could mean "nobody looked", so every estimate is withheld with `CORPORATE_ACTIONS_UNKNOWN`. **No such source is approved for a public site.** On one's own computer, Upstox's list is taken as complete once it was read that day, although Upstox does not promise this. A share whose events cannot be read is treated as if it had one today. Simulated prices have no corporate actions and are exempt.

## 6. When there is only a percentage

| Code | Meaning |
|---|---|
| `NO_NAV_OF_PREVIOUS_DAY` | The official NAV of the previous trading day is not there |
| `NAV_NOT_PERMITTED` | Its source does not allow calculations |
| `PAYOUT_DATA_MISSING` | An IDCW option can pay out on any day, and there is no data on it |
| `OPTION_NOT_SUPPORTED` | A bonus option, or an option that is not known |

## 7. Release

Section 6.3 of the requirements asks for a comparison with official NAVs before anything is published. [`ACC-1`](#accuracy-of-the-indicative-nav-acc-1) makes that comparison. Until `EQ-1` is released, estimates from real data are calculated and stored but answered with `NOT_RELEASED`. Estimates that contain invented data are shown, always marked as demo data. [OPERATIONS.md](OPERATIONS.md#estimates) says how to release and how to hide.

## 8. Worked examples

The first four are also tests in `EquityMethodTest`, and the last one is in `IndicativeNavIntegrationTest`.

| Case | Calculation | Result |
|---|---|---|
| 50% up 1%, 40% down 0.5%, 5% without a price, 5% cash | Contributions 0.50% - 0.20% = 0.30%. Coverage 90 / 95. 0.30% × 95 / 90 | **+0.3167%**, of which 0.0167 is assumed. Coverage 94.7368%, partial |
| The requirements' example: 40% up 1%, 30% down 0.5%, 20% without a price, 10% cash | Coverage 70 / 90 | 77.7777%, **withheld** |
| 50% that rose from 100 to 120 since the portfolio and is up 5% today, 40% that fell from 200 to 180 and is down 5%, 10% cash | Weights 60, 36 and 10, in all 106. (60 × 5% - 36 × 5%) / 106 | **+1.1321%** |
| 98% up 2%, 4% cash, -3% payables | The lines add up to 99%. 98 / 99 × 2% | **+1.9798%** |
| Official NAV 50.1234 and the movement of the first case | 50.1234 × 1.0031666667 | **50.2821** est. |

## 9. Limits

- Purchases and sales since the portfolio's day are unknown. This is probably the largest error, and it grows with the age of the portfolio.
- Expenses, accrued income, flows of money in and out, foreign shares, derivatives, REITs and the fund's own valuation rules are not part of it.
- Weights that could not be updated are wrong by as much as the shares moved apart since the portfolio's day.
- The official NAV uses closing prices from the closing auction. An intraday estimate can differ from it even when nothing else is wrong. The accuracy check therefore also has an estimate from official closes, see `ACC-1`.
- No error figure from real data exists yet. Nothing may claim that the estimate is accurate.

## 10. Contribution of each share

Added on 26 December 2026. It splits the movement `R` of section 3 into parts and changes no figure of the estimate, so the version stays `EQ-1`. The split itself was **decided here**, like the tolerance. The code is `Contributions`.

| Part | Formula |
|---|---|
| Return of a share | `r = P / C - 1`, since the previous close |
| Disclosed weight | `w0`, as in the portfolio. Shown, but not used directly |
| Weight used | `w`, from step 1 of section 3 |
| Contribution of a share | `c = w × r`, in percentage points of the fund |
| Positive and negative | Sums of the contributions above and below zero |
| Assumed | `sum of c / coverage - sum of c`. It belongs to the shares without a usable price, together. No single one of them gets a figure |
| Cash and other assets | 0, because they are assumed not to move |
| **Total** | Positive + negative + assumed |

The assumed part is also the weight of the shares without a usable price × the average return of the priced ones, `sum of c / sum of their w`.

**Order:** from the largest rise to the largest fall. Shares with the same contribution keep the order of the portfolio. A share that did not move is in neither top list.

**Reconciliation.** The total must equal `R` within

`(number of priced shares + 1) × 0.0000000001`

as a fraction. For 60 shares that is 0.00000061 percentage points, far below anything shown. The reason is rounding only: each stored contribution, the coverage and `R` have 10 decimals. An error of half a unit in each contribution, divided by a coverage of at least 85%, is at most 0.59 units per share, and the coverage, `R` and the assumed part add at most 1.3 more. The parts are added up again from the stored shares on every request. **If they do not match, no contribution is shown**, the answer is `NOT_RECONCILED`, and the server logs an error.

**When there are none:** a withheld or unavailable estimate has no contributions, because they would add up to a figure that was withheld on purpose. The shares without a usable price are still listed for a withheld one.

**Rounding:** the API gives contributions with 8 decimals of a percentage point, which is everything that is stored. The site shows 3, so adding the displayed figures by hand can differ by some thousandths.

| Case | Calculation | Result |
|---|---|---|
| 50% up 1%, 40% down 0.5%, 5% without a price, 5% cash | +0.50 and -0.20. Assumed 0.30 × 95 / 90 - 0.30 | +0.5000 - 0.2000 + 0.0167 = **+0.3167** |
| The third example of section 8, with weights 60, 36 and 10 of 106 | 60 / 106 × 5% and -36 / 106 × 5% | +2.8302 - 1.6981 = **+1.1321** |
| 50% up 2%, 45% down 2.2222%, 5% without a price | +1.00 - 1.00. The average is 0, so nothing is assumed | **0.0000** |

These are tests in `ContributionsTest`, together with 500 generated portfolios of up to 120 shares that must all reconcile.

**Limits**

- The weights are those of a dated portfolio. A contribution says what a share would have done to that portfolio. It does not show that the fund still holds the share, or that the manager bought or sold anything.
- Everything in section 9 applies here too.
- One company can have several lines in a portfolio. They stay separate.

Contributions added up by sector are defined in [`SECT-1`](#sector-analytics-sect-1).

## 11. All funds together

Used by the dashboard and the Market Overview page. These figures only summarise estimates. They are estimates too, and never official.

| Figure | Definition |
|---|---|
| Which estimates | The newest finished calculation, for funds of approved categories. One price time for all funds, never a mix of two. A run in progress is not used |
| Median movement | The middle fund, each fund counting once whatever its size or number of plans. With an even number, the average of the middle two. Withheld estimates are left out, never counted as zero |
| Up, down, unchanged | By the movement as displayed, with two decimals. +0.004% is unchanged |
| Direction | "Mostly" from 60% of the funds with an estimate. Otherwise mixed. The limit is a wording choice, not a statistical test |
| Movers | Sorted by estimated movement. Unchanged funds are in neither list. Only estimates that meet the coverage rule exist, so no others can appear |
| Course of the day | The median at each stored price time. The number of funds can differ between two times |
| Sector movement | Sum of the contributions of its shares with a usable price ÷ sum of their weights, over all funds, each counting the same. No value when less than 85% of its weight has a usable price |
| Sector weight | Average over all included funds, with 0 for a fund that holds none of it |

A fund is included in the sectors only when at least 95% of its shares, by weight, have a sector. Names are those of the fund houses, and are joined only when they differ in nothing but letter case and spaces.

| Case | Calculation | Result |
|---|---|---|
| Median of +0.3167% and -0.3250% | (0.316667 - 0.325) / 2 | **-0.0042%** |
| Banks up 1%, in one fund with 50% and in another with 10% | (0.50 + 0.10) / (50 + 10) × 100, average weight (50 + 10) / 2 | **+1.0000%**, weight **30%** |
| Software down 0.5%, with 40% and 85% | (-0.20 - 0.425) / (40 + 85) × 100 | **-0.5000%** |

These are tests in `MarketOverviewIntegrationTest`, `OverviewFiguresTest` and `SectorMovementsTest`.

**Limits:** the median covers the funds that FundPulse knows and can estimate, not the whole market. The movement of a sector is that of the shares these funds disclosed, not of a sector index. Everything in section 9 applies.

# Accuracy of the indicative NAV, `ACC-1`

How stored estimates are compared with the official NAVs that are published later. The rules follow requirements AC-1 to AC-6. What those leave open was decided on 26 December 2026. No finance professional has reviewed it, and it has run on invented data only, so **there is no result about the real accuracy of `EQ-1`**.

The code is `Reconciler`, `NavComparison` and `AccuracyStatistics`. They use no clock and no database.

## 1. Which estimate is compared with which NAV

| Value | Rule |
|---|---|
| Official NAV | The current NAV of the **same plan** whose NAV date is **exactly the trading day `T`** |
| Base NAV | The current official NAV of exactly the trading day before `T`. The estimate starts from it |
| Estimate | One stored estimate of the fund for day `T`, chosen by one of the two rules below |

| Basis | The estimate | What it answers |
|---|---|---|
| `LAST_INTRADAY` | The very last one stored for the session, also when it was withheld | How close was the last figure that readers could see? |
| `OFFICIAL_CLOSE` | `EQ-1` repeated with the official closing prices of `T`. Readers never see it as an estimate | How much of the error remains when the time of the prices is not the cause? |

- **The choice is fixed before the result is known.** An earlier or closer estimate of the day never replaces the last one. When the last one cannot be used, the day is excluded.
- The two bases are never mixed in one figure.
- An `OFFICIAL_CLOSE` estimate is calculated only until the next session opens, and the first one stays. Later portfolios, prices and corrections therefore cannot improve it afterwards. Past days are never filled in.

## 2. Market close and valuation

- Session times come from `market_timetable`, by date. From 7 December 2026, continuous trading runs from 09:15 to 15:30 IST and the closing auction ends at 15:40. Earlier days are not in the table, so they cannot be compared.
- The last estimate must contain prices from the last **15 minutes before the end of continuous trading**, so from 15:15 or later. The time that counts is the source's price time, not the time of the calculation. A delayed feed is therefore judged by the age of its prices.
- A day is looked at from one hour after its session has ended.
- The official NAV is dated by the fund house. FundPulse compares by that date and not by the time of publication.
- A holiday or a weekend has no session, and so no comparison.

## 3. Formulas

`B` is the base NAV, `R` the estimated movement as a fraction, and `N` the official NAV of the day.

| Figure | Formula | Unit |
|---|---|---|
| Indicative NAV `I` | `B × (1 + R)`, rounded to 4 decimals as it was shown | Rupees per unit |
| Signed error | `I - N`. Above zero means that the estimate was too high | Rupees per unit |
| **Absolute error** | `abs(I - N)` | Rupees per unit |
| **Percentage error** | `(I - N) / N` | Percent of the official NAV |
| Error of "no change" | `(B - N) / N` | Percent of the official NAV |
| Official change | `N / B - 1` | Percent |

Arithmetic uses 34 significant digits. Stored fractions have 10 decimals, rounded half to even. The API gives percentages with 4 decimals. Coverage is rounded down.

"No change" is the forecast that the NAV stays at the base. An estimate that cannot beat it has no value, so the two are always shown together, also when "no change" wins. The other baseline of AC-5, the benchmark, needs licensed index levels and is not available.

## 4. Days without a comparison

Checked in this order. The first one that applies is stored.

| Reason | When |
|---|---|
| `NO_ESTIMATE` | Nothing was stored for the day |
| `ESTIMATE_NOT_NEAR_CLOSE` | The last estimate has no prices from 15:15 or later |
| `ESTIMATE_WITHHELD` | The last estimate was withheld. The reason of `EQ-1` is kept, such as low coverage or an old portfolio |
| `SOURCE_NOT_PERMITTED` | The right to derive figures is missing for the NAVs, prices or portfolio |
| `NO_BASE_NAV` | No official NAV of exactly the trading day before |
| `NO_OFFICIAL_NAV` | No official NAV of the day |
| `LARGE_NAV_CHANGE` | The official NAV is more than 20% away from the base. That points to a data error or a changed unit |

- **The size of the error is never a reason.**
- A missing official NAV is overdue from 11:00 IST on the next day. Before that, the day is simply not finished and is not counted. If the NAV arrives later, the comparison replaces the exclusion.
- An incomplete estimate counts. Its coverage is stored with it, and section 6 reports complete and partial coverage separately. Below 85% `EQ-1` withholds the estimate, so the day is excluded.
- A fund takes part from the day of its first stored estimate, so a day without one is missing only after that. A fund that has ended gets no new results and keeps its old ones.
- Growth plans only. IDCW payouts lower the NAV and no payout data is available.

## 5. Records and versions

- Each result has the two NAVs, the estimate's price time, coverage, portfolio date, sources and both versions: that of the estimate (`EQ-1`) and that of the comparison (`ACC-1`).
- When a NAV is corrected, the result is worked out again as a new **revision**. The earlier one stays in the database and is no longer shown. A run without changes stores nothing.
- A comparison never turns back into an excluded day because a source has become unavailable. Only `LARGE_NAV_CHANGE` can replace one.
- **Versions are never combined.** A change to a rule on this page that alters a result needs `ACC-2`, and a change to the estimate needs `EQ-2`. Old results stay as they are.
- Results with invented data and results with only real data are never combined either. Real ones stay hidden until `EQ-1` is released.

## 6. Figures over several days

| Figure | Definition |
|---|---|
| Median error | Middle of the percentage errors without their sign |
| Mean error | Their average |
| 95th percentile | Nearest rank: the value at position `ceil(0.95 × n)` in ascending order |
| Largest error | The last in that order |
| Average signed error | Average with the sign, so that a constant bias is visible |
| Closer than "no change" | Share of comparisons whose error was strictly smaller. A tie does not count |

- **By fund:** all days of the period for one plan.
- **By date:** the median over the funds on one day. It describes that day and is no statement about accuracy.
- **Over all funds:** every fund counts through one plan only, Direct before Regular, because all plans have the same portfolio.
- **By condition:** complete or partial coverage, and a portfolio up to 15, 16 to 30, or more than 30 days old.
- **At least 20 trading days are needed** for any figure in the table above, in each group separately. With fewer, only the number of days is given. Several funds on one day count as one day, because they move together. Twenty is the smallest number at which the 95th percentile is not simply the largest value. It is a minimum for showing a figure, not proof of accuracy. The release needs 60 days.
- The number of comparisons, days, funds and excluded days is always given with the figures.

## 7. Worked examples

These are tests in `ReconcilerTest`, `AccuracyStatisticsTest` and `AccuracyIntegrationTest`. All values are invented.

| Base | Movement | Official | Indicative | Error in ₹ | Percentage error | "No change" |
|---|---|---|---|---|---|---|
| 100 | +0.50% | 100.40 | 100.5000 | +0.1000 | +0.0996% | -0.3984% |
| 50.1234 | +0.31666667% | 50.3000 | 50.2821 | -0.0179 | -0.0356% | -0.3511% |
| 20 | +1.00% | 19.90 | 20.2000 | +0.3000 | +1.5075% | +0.5025%, closer than the estimate |
| 10 | -2.00% | 9.80 | 9.8000 | 0.0000 | 0.0000% | +2.0408% |

**Which estimate counts.** A fund has estimates with prices to 10:45 and 15:40 IST. The one of 15:40 counts. If it is missing, the day is `ESTIMATE_NOT_NEAR_CLOSE`, even though the one of 10:45 exists. Prices to 15:15:00 are enough, and prices to 15:14:59 are not.

**Twenty days** with errors of 0.01%, -0.02%, 0.03% and so on to -0.20%, while "no change" is always wrong by 0.105%:

- Median: between the 10th and 11th, (0.10 + 0.11) / 2 = 0.105%. Mean: 210 / 20 = 10.5 hundredths, 0.105%.
- 95th percentile: `ceil(0.95 × 20)` = 19th value, 0.19%. Largest: 0.20%.
- Average signed error: ten pairs that each leave -0.01%, divided by 20, -0.005%.
- Closer than "no change": 10 of 20, 50%.

With 19 of these days there are no figures, also when 100 funds have them.

## 8. What this comparison cannot show

- **The two values come from different valuations.** The fund house values what the fund really holds on that day, at closing prices from the auction. It includes expenses, accrued income, money flowing in and out, and fair values for shares without a usable price. The estimate scales the last disclosed portfolio by price changes. The official NAV is therefore not the "correct answer" to the same question, and an error is the sum of all these differences. It does not say which one caused it.
- **The moment differs.** The last estimate can have prices from 15:15 to the end of the session, and those of a delayed feed can be older than the auction. `OFFICIAL_CLOSE` removes most of this difference, and none of the others.
- Funds move together. Results of many funds over few days are weak evidence.
- Calm days make every method look good. A small error in the past does not limit the error on a day with large movements.
- The base is the NAV as it stands when the comparison is made. After a correction it can differ from the one that readers saw.
- Closing prices that are corrected after the next session has opened do not change an `OFFICIAL_CLOSE` estimate.
- Days on which `EQ-1` withheld its estimate are often the difficult ones, so the figures describe only the days with an estimate. That is why excluded days are always counted beside them.
- Nothing is known about IDCW options, other categories, or funds without estimates.

# Risk metrics, `RISK-1`

Built on 2026-12-26. No approved method for risk metrics existed, so everything not prescribed by requirements RI-1 to RI-4 was **decided here**. Not reviewed by a finance professional. The code is `RiskCalculator`, `RiskMath` and `Falls`.

**What can be shown today:** standard deviation and maximum drawdown need only official NAVs. No source is approved for index levels or for a risk-free rate, so **Sharpe, Sortino, alpha, beta and tracking error are built and tested, but have no value for any fund**. Nothing is assumed in their place.

## 1. Input of each metric

| Metric | Series | Benchmark | Risk-free rate | Shortest period |
|---|---|---|---|---|
| Standard deviation | Weekly NAV returns | No | No | 1 year |
| Maximum drawdown | Every NAV in the period | No | No | 1 year |
| Sharpe ratio | Weekly NAV returns | No | Yes | 3 years |
| Sortino ratio | Weekly NAV returns | No | Yes | 3 years |
| Beta | Weekly NAV and benchmark returns | Yes | No | 1 year |
| Alpha | Weekly NAV and benchmark returns | Yes | Yes | 3 years |
| Tracking error | Weekly NAV and benchmark returns | Yes | No | 1 year |

- **NAV:** as in `PERF-1`: official, as published, current values, from a source with the right to display and derive.
- **Options:** only Growth. An IDCW NAV falls by each payout, which would look like a loss, and there is no payout data.
- **Benchmark:** the Total Return Index of the scheme's stated benchmark, on exactly the dates of the NAVs used. A price index leaves out dividends and would make every fund look better.
- **Risk-free rate:** one series for all funds, as a simple yearly rate `y`. For a week of `d` days, `rf = y × d / 365`. The latest rate on or before the start of the week is used, if it is at most 10 days old.

## 2. Weeks and periods

- The value of a week is its last NAV from Monday to Friday. Weekend NAVs, which liquid funds publish, belong to no week.
- Only whole weeks count. Every period ends on the last Friday on or before the end date, and the same end applies to all funds in one answer.

| Period | Weekly returns | Days |
|---|---|---|
| 1 year | 52 | 364 |
| 3 years | 156 | 1,092 |
| 5 years | 260 | 1,820 |

**Why weekly:** daily returns need to know which past days were trading days, and the calendar starts on 7 December 2026. Monthly returns give only 12 values for one year. Fund houses differ here. [HSBC's method](https://www.assetmanagement.hsbc.co.in/assets/documents/mutual-funds/en/cdfe1b08-9bd4-4a8d-91a9-651ff4a089a2/mathematical-parameters-calculation-methodology.pdf), for example, takes monthly returns over three years, and daily differences for tracking error. FundPulse's figures therefore **need not equal those in factsheets**.

## 3. Missing data

- Nothing is filled in. A week without a NAV removes two returns: the one into it and the one out of it.
- At least 90% of the weekly returns of the period must exist, together with every other series that the metric needs.
- The first NAV must be on or before the Friday on which the period starts.
- Otherwise there is no value, and one reason:

| Reason | Meaning |
|---|---|
| `BENCHMARK_UNKNOWN` | No source states the scheme's benchmark |
| `BENCHMARK_DATA_MISSING` | There are no Total Return Index levels for it |
| `RISK_FREE_RATE_MISSING` | No series is in use |
| `PERIOD_TOO_SHORT` | Sharpe, Sortino and alpha for one year |
| `NOT_ENOUGH_HISTORY` | The NAVs start later than the period |
| `TOO_MANY_GAPS` | Less than 90% of the weekly returns |
| `NOT_DEFINED` | It would divide by zero |

## 4. Formulas

`r` is the weekly return of the fund, `b` of the benchmark, `rf` the rate for that week, `n` the number of weeks. `sd` is the standard deviation of a sample, which divides by `n - 1`, and `cov` and `var` do the same.

| Metric | Formula | Unit |
|---|---|---|
| Standard deviation | `sd(r) × √52` | % per year |
| Sharpe ratio | `mean(r - rf) × 52 / (sd(r - rf) × √52)` | Ratio |
| Sortino ratio | `mean(r - rf) × 52 / (√(Σ min(r - rf, 0)² / n) × √52)` | Ratio |
| Beta | `cov(r, b) / var(b)` | Ratio |
| Alpha (Jensen) | `(mean(r - rf) - beta × mean(b - rf)) × 52` | Points per year |
| Tracking error | `sd(r - b) × √52` | % per year |
| Maximum drawdown | Smallest `N / highest N so far - 1` | %, zero or below |

- **Annualised** with 52 weeks: averages × 52, deviations × √52. This assumes that one week says nothing about the next, which is only roughly true. Maximum drawdown and beta are not annualised.
- Sortino divides by all weeks, not only by the weeks below the rate.
- **Maximum drawdown** runs from the last day at the peak to the first day at the low. Recovery is the first day back at the peak, within the period. A peak from before the period does not count.
- `BigDecimal` with 16 digits throughout. The result is rounded once, half to even, to 4 decimals.

**Three years for Sharpe, Sortino and alpha:** they contain an average return, and over one year that is mostly chance.

## 5. Worked examples

| Case | By hand | Result |
|---|---|---|
| Weekly returns 1, -1, 3, 1% | Average 1. `√(8 / 3)` = 1.6330, × 7.2111 | Standard deviation **11.7757%** |
| The same, rate 0 | 52 / 11.7757 | Sharpe **4.4159** |
| The same, rate 0.5% a week | 26 / 11.7757 | Sharpe **2.2079** |
| The same, rate 0 | `√(1 / 4)` = 0.5, × 7.2111 = 3.6056. 52 / 3.6056 | Sortino **14.4222** |
| Fund 2, -2, 4, -4% against 1, -1, 2, -2%, rate 0 | Always twice the benchmark | Beta **2**, alpha **0** |
| The same | The differences are 1, -1, 2, -2. `√(10 / 3)` = 1.8257, × 7.2111 | Tracking error **13.1656%** |
| The same, rate 0.1% a week | (0 - 0.1) - 2 × (0 - 0.1) = 0.1, × 52 | Alpha **5.2 points** |
| Fund always 1 point above the benchmark, rate 0 | 1 × 52 | Beta **1**, alpha **52 points**, tracking error **0** |
| NAVs 100, 90, 120, 102, 90, 108, 120, 125 | 90 / 120 - 1 | Maximum drawdown **-25%**, back at the peak on the seventh day |

The examples have four weeks to be checkable by hand. The product never shows a figure from so few. They are tests in `RiskMathTest` and `FallsTest`. `RiskCalculatorTest` covers weeks, gaps, periods and reasons.

## 6. Limits

- These figures describe the past. They do not limit what can be lost, and they are no rating or recommendation.
- With 52 weeks, a standard deviation is uncertain by about a tenth of its own value (`1 / √(2 × 51)`). Small differences between funds mean nothing.
- Days after the last Friday are not included yet.
- The stated benchmark is the current one. The scheme may have had another one in earlier years.
- Sharpe says little for liquid funds, whose NAV hardly varies.
- Figures with a NAV more than 20% away from the one before it are marked, not removed.
- Funds of different categories, plans or benchmarks appear together only with a warning. Lists are sorted by name, never by a metric.

# Sector analytics, `SECT-1`

Built on 2026-12-26, **decided here** and not reviewed by a finance professional. Weights and changes are those of `PORT-2`, so all pages show the same figures. The code is `SectorProfile` and `IndustryContributions`.

**A sector is the industry name in the fund house's own file.** No common classification with confirmed usage terms was found. Two houses can use two names for one business, or one narrow and one broad name.

| Figure | Rule | Shown only when |
|---|---|---|
| Sector weight | Sum of the Indian and foreign shares with the same name, apart from case and spaces, in % of net assets | A portfolio is disclosed |
| Shares without a sector | Their weight, as a row of its own | |
| Change | Later minus earlier weight, in points. A name in only one of the portfolios is "new" or "no longer listed", without a difference | There is an earlier portfolio |
| Concentration | Number of named sectors, the largest, and the three largest together | At least 95% of the shares by weight have a sector (`INDUSTRIES_INCOMPLETE`, or `NO_SHARES`) |
| Spread between funds | Largest minus smallest weight of a sector | Every disclosed portfolio in the comparison names it, and there are at least two |
| Estimated contribution | Sum of the contributions of its priced shares, section 10 of `EQ-1` | The estimate is shown, and at least 95% of its shares by weight have a sector |
| Average price change of a sector | Contribution / weight of its priced shares | At least 85% of the sector's weight has a usable price |

- A sector that a fund does not name is **never 0%**. The same shares may be under another name.
- **Reconciliation of the contribution:** all sectors + shares without a sector + the assumed part = the estimated movement. The assumed part of the shares without a price is given to no sector. A sector without any price has no contribution, which is not zero.
- The estimate covers only Indian shares, while sector weights include foreign ones.

| Case | By hand | Result |
|---|---|---|
| Banks 20 and 10%, Software 25% and 5% foreign, Steel 15%, Power 10%, cash 15% | 30 + 30 + 15 | 4 sectors, largest **30%**, three largest **75%** |
| Banks 76%, 4% without a sector | 76 / 80 = 95% | Concentration is shown |
| Banks 75%, 5% without a sector | 75 / 80 = 93.75% | **No concentration** |
| Banks 30% of the fund adding 0.30 and 20% adding -0.10 points | 0.20 / 50% | Contribution **+0.20 points**, average change **+0.40%** |
| Steel 16% of the fund, only 8% has a price | 50% priced | Contribution of the priced half, **no average** |

These are tests in `SectorProfileTest` and `IndustryContributionsTest`.

**Limits:** a house with narrow names looks less concentrated than one with broad names. A renamed sector looks like one that left and one that is new. Weights change with prices, so a change does not show a trade.

# Change of a stock price

`(last price - previous close) / previous close × 100`, rounded half to even to 4 decimals.

- The previous close is the one that the provider sends with the price. Otherwise it is the official close of the trading day before, from the end-of-day file.
- If that day has no close for the stock, there is no change. An older close is never used, because the result would cover several days.
- The end-of-day close is not adjusted for corporate actions. If the price is more than 20% away from it, no change is given, because 20% is the widest daily price band and a split or bonus issue would look the same. **Smaller corporate actions, such as a dividend or a 1:10 bonus issue, are not recognised**, so the change is wrong on that day. The estimate uses its own rules for this, in section 5 of `EQ-1`.
- Shares with futures and options have no fixed band. A real move of over 20% is then also shown without a change.
