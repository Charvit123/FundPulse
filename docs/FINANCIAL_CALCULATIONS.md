# FundPulse: Financial Calculations

How each published figure is calculated. Code must follow this page, and a change that alters a published figure needs a new version.

| Method | Version | Status |
|---|---|---|
| Change of a stock price | | Built. See the end of this page |
| Historical performance | `PERF-1` | Built on 2026-12-26. Not reviewed by a finance professional |
| Indicative NAV | `EQ-1` | Proposed in [PRODUCT_REQUIREMENTS.md](PRODUCT_REQUIREMENTS.md) section 6.2. Not built |
| Risk metrics | | Not defined |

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

**Large changes.** A period that contains a NAV more than 20% away from the one before it is still calculated, but marked. The cause can be a market fall, missing days, or a changed unit value, which would make the return wrong.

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

# Change of a stock price

`(last price - previous close) / previous close × 100`, rounded half to even to 4 decimals.

- The previous close is the one that the provider sends with the price. Otherwise it is the official close of the trading day before, from the end-of-day file.
- If that day has no close for the stock, there is no change. An older close is never used, because the result would cover several days.
- The end-of-day close is not adjusted for corporate actions. If the price is more than 20% away from it, no change is given, because 20% is the widest daily price band and a split or bonus issue would look the same. **Smaller corporate actions, such as a dividend or a 1:10 bonus issue, are not recognised**, so the change is wrong on that day. The estimate must not use this figure before corporate actions are available.
- Shares with futures and options have no fixed band. A real move of over 20% is then also shown without a change.
