# FundPulse: UI and UX Specification

| | |
|---|---|
| Status | **Approved by Charvit on 2026-12-25** ("looks good"). The shell and shared components are built (Module 4). The pages are not |
| Module | 3, UX, navigation and design system |
| Date | 2026-12-24 |
| Builds on | `PRODUCT_REQUIREMENTS.md` (requirement IDs such as IN-4, gates A to E) and `SYSTEM_ARCHITECTURE.md` section 11 |
| Mockups | [`docs/design/`](design/). All funds, stocks and values in them are invented |

Choices made in this module are marked **[UX-n]** and listed in section 15. The mockups show layout and hierarchy. Where a mockup and this text differ, the text wins.

**Revision 2, 2026-12-25.** Charvit found the first version too ordinary and asked for an impressive, attractive design. The look, header, estimate treatment and main charts changed. Page scope, data rules, states and wording did not.

**Revision 3, 2026-12-25.** Charvit rejected the solid blue look and asked for good colours, more elegance and light animations. From three looks, Charvit liked the dark and the green ones, then asked for one light and one dark theme that match. The visual design is now one green and gold family in two themes. Page scope, data rules, states and wording did not change.

---

## 1. What the interface must achieve

1. **The estimate comes first.** The estimated movement of a fund today, and the stocks behind it, are at most two clicks from any page.
2. **Nobody mistakes an estimate for the official NAV.** Section 2 defines how.
3. **Every figure has a date.** A reader never has to guess how old something is.
4. **Missing is said in words.** It is never shown as zero, a blank or a guess.
5. **Neutral wording.** Lists are sorted by a named metric. Nothing is called best, top pick or recommended.

There is no public login, registration, personal dashboard, portfolio, saved list or transaction button anywhere in this design.

## 2. Official NAV versus estimate

This is the most important rule in the design, so it uses several signals at once. Any one of them can fail (colour blindness, a screenshot, a screen reader) and the others still work.

| Signal | Official NAV | Estimate (iNAV) |
|---|---|---|
| Label | "Official NAV" | "Estimate", "Estimated movement" or "Indicative NAV" |
| Text on the value | None | `est.` after every fund value, including tooltips. Tables of parts, such as stock contributions, say "Estimated" in their heading |
| Surface | Plain card | **A deep green gradient card**, identical in the light and dark themes. In tables, the estimate columns have a green tint |
| Label shape | Outlined pill | Gold filled pill |
| Precision | As published, usually 4 decimals | 2 decimals, so it does not look more exact than it is **[UX-1]** |
| Headline figure | Rupee NAV | Percentage movement. The rupee value is secondary |
| Date or time | NAV date | Price time and calculation time |
| Mandatory disclaimer | Not needed | Always visible in the same panel or directly above the table |
| Chart | Grey or green line on a plain card | Gold line on the green card |

**Rules**

- The two values never share a column, a chart line or a component. `OfficialNavValue` and `IndicativeNavValue` are separate components, and neither accepts the other's data.
- If the official NAV is missing, its place says "Not available". The estimate never moves into it.
- The disclaimer uses the exact wording from `INSTRUCTIONS.md`. It is never a tooltip, never collapsed and never only in the footer.
- The word "live" is not used while prices are delayed. "Estimated" and the price time are used instead.

**After the official NAV is published.** In the evening, the latest official NAV can have the *same* date as the estimate. Showing both as current would suggest two answers for one day. So **[UX-2]**:

| Time | Official NAV shows | Estimate shows |
|---|---|---|
| Before the first estimate | Previous day | "First estimate expected about 09:30 IST, because prices are delayed" |
| Market hours | Previous day | Current estimate |
| After close, NAV not yet published | Previous day | "Final estimate" for the day, frozen |
| NAV for the same day published | Today, as the main figure | Moves to a line below: "The final estimate was +0.61% est. The official change was +0.58%." with a link to accuracy |
| Holiday or weekend | Latest NAV | "Market closed. The next estimate is expected on ..." and nothing new |

All expected times come from the server, because session times change.

The rule in one sentence: **a green card with a gold label is an estimate; a plain card with an outlined label was published.** The card also shows quality. It turns grey when an estimate is stale, and becomes an empty dashed outline when an estimate is withheld.

![Fund estimate](design/fund.png)

## 3. Keeping dates and freshness visible

Freshness appears at three levels, so it stays visible wherever the reader is.

| Level | Where | Content |
|---|---|---|
| **Site** | Header, sticky on every page | Market session, and "Prices to 11:05 IST, delayed by at least 15 min" |
| **Section** | Under each panel or table title | Date or period, source, and calculation time |
| **Value** | Beside the value | NAV date, portfolio date, coverage, and a status badge when something needs attention |

- **Portfolio disclosure date** appears on every holding table, every estimate, every overlap column and every sector view, as "Portfolio disclosed as of 30 Nov 2026 (24 days old)". From day 36 to 45 the age is highlighted. After 45 days the estimate is withheld.
- **Relative ages** ("48 min ago") are only used together with the absolute time.
- When dates differ between funds on one screen, a notice says so above the results.

### 3.1 Status badges

The server decides the status. The interface only displays it. A badge always has an icon and a word.

| API status | Badge | Colour | Meaning shown to the user |
|---|---|---|---|
| `CURRENT` | Up to date | Grey | Within its normal schedule. Shown only in freshness tables |
| `DELAYED` | Delayed | Grey | Normal for this feed. Not a warning |
| `PARTIAL` | Partial coverage | Amber | Some stocks have no usable price |
| `STALE` | Stale | Amber | Updates have stopped. The green card turns grey. The value keeps its sign and loses its arrow |
| `WITHHELD` | Withheld | Black outline | A quality rule failed. No number is shown, and the card is an empty dashed outline |
| `UNAVAILABLE` | Not available, or Not licensed | Grey | Never received or not permitted |

"Final estimate" is a session label rather than a status, outlined in white on the card. If several apply, one badge shows in this order: Withheld, Not available, Stale, Partial, Final, Delayed. The delay is still stated in words, so a Partial badge never hides it.

![States](design/states.png)

### 3.2 Demo data

While the prices are simulated, an amber label reading "Simulated stock prices" stays at the top of every page. It cannot be dismissed. A list or comparison of invented funds is marked "Demo data, not real funds" itself, because real funds can be loaded while prices are simulated. The price source also reads "Simulated prices". Demo is separate from the statuses above: simulated data can also be stale or partial.

## 4. Application shell and navigation

```
AppShell
├── SkipLink                "Skip to main content"
├── Header (sticky)
│   ├── Brand               links to Dashboard
│   ├── PrimaryNav          header menus, or bottom bar
│   ├── GlobalSearch
│   └── ThemeSwitch         light or dark
├── StatusStrip             demo label when demo is true, market session, price time, delay
├── Main
│   ├── PageHeader          breadcrumb, title, purpose, actions
│   └── page content
└── Footer                  Methodology, Data sources, Disclaimer, Privacy, attributions
```

### 4.1 Menu

The 11 items from `INSTRUCTIONS.md` are kept and grouped, because a flat list of 11 is slow to scan **[UX-3]**. The header shows Dashboard and four menus: Estimates, Funds, Compare and Market. This leaves the full page width for data. Menus open on click, Enter or hover, and close with Escape. The footer lists every page, so nothing is reachable only through a menu.

| Group | Item | Route |
|---|---|---|
| | Dashboard | `/` |
| Estimates | Indicative NAV Tracker | `/inav` |
| | iNAV Accuracy | `/accuracy` |
| Funds | Explore Mutual Funds | `/funds` |
| | Historical Performance | `/performance` |
| | Fund Holdings | `/holdings` |
| | Risk & Analytics | `/risk` |
| Compare | Fund Comparison | `/compare` |
| | Stock Overlap | `/overlap` |
| Market | Market Overview | `/market` |
| | Sector Analysis | `/sectors` |

"Live NAV Tracker" in the module request is named **Indicative NAV Tracker**, following the accepted decision A-3.

A feature whose launch gate is closed is left out of the menu. Its direct URL explains in one sentence that it is not available yet. AMC pages are reached from search, the explorer and fund pages. Admin pages have their own layout, are not linked from public pages and are outside this module.

### 4.2 Theme switch

- One button in the header switches between light and dark. Its icon shows the theme it switches to, and it has a text label for screen readers.
- The first visit follows the device setting. A choice is kept in the browser only, and is not linked to a person.
- Switching keeps the page, filters, sorting and scroll position. The change fades over 0.45 seconds.

### 4.3 Global search

- An accessible combobox. It starts after 2 characters and waits 250 ms between keystrokes.
- Results are grouped as Funds and AMCs, up to 8. Each fund shows AMC and category, so similar names can be told apart. An exact scheme code or ISIN match comes first.
- Arrow keys, Enter and Escape work. "See all results" opens the explorer with `?q=`.
- Plans and options of one scheme appear once. The link opens Direct Growth where it exists, and the fund page can switch.

### 4.4 How area pages and fund pages relate

Performance, Holdings and Risk each exist twice: as a menu page and as a fund tab. To prevent duplicates **[UX-4]**:

- **The menu page answers "across funds".** It is a filterable table.
- **The fund tab answers "for this fund".** It holds the charts and details.

A row in the menu page opens the matching fund tab.

## 5. Pages

Each page lists its component hierarchy, then its key interactions. Shared components are defined in section 9.

### 5.1 Dashboard `/`

Answers: what is moving today, and how current is the data?

```
DashboardPage
├── EstimateHero                Gate C, on the green estimate card
│   ├── headline                "Most equity funds are estimated to be up today"
│   ├── MedianEstimate          movement of the median fund, with est.
│   ├── IntradayEstimateChart   the median fund through the day
│   └── EstimateDisclaimer
├── DirectionGauge              Gate C: funds up and down, and how many have no estimate
├── MoverList                   largest estimated rises, up to 3
├── MoverList                   largest estimated falls, up to 3
├── CategoryReturns             Gate A: one bar per category, median plan
├── SectorsToday                Gates B and C: up to 6 sectors
└── DataAges                    prices, NAV, portfolios and benchmarks, as large ages
```

- **The headline** is written from the data, with fixed templates: mostly up, mostly down, mixed, waiting for the first estimate, final for the day, and closed. It never explains why or gives advice.
- **The chart** shows the median movement at each stored calculation. Hover, touch or arrow keys show the time and value.
- **The gauge** splits the funds that have an estimate into up and down, with both counts in words. Unchanged funds get their own count when there are any.
- Only funds that meet the coverage rule can appear as movers. Zero movement appears in neither list.
- Category returns use the median of Direct Growth plans and show the number of funds.
- The sector summary shows the estimated movement of the sectors with the highest combined weight.
- Data ages are large because they are part of the message: "Fund portfolios are 24 days old". The exact date is directly below.
- Freshness shows public status only. Provider errors and job details stay in admin.
- If Gate C is closed, the hero is left out and category returns lead the page. Other closed panels are left out and the next one moves up.

![Dashboard](design/dashboard.png)

**As built in Module 16, different from the plan above:**

- The page keeps a short title, because the headline depends on the data and can be missing.
- Panels without data are not left out silently. One card, "Not available yet", names them and says why. As long as there is no fund data at all, links to the sections follow.
- A warning about old or missing prices comes before the figures. Other notices come after them.
- Every panel with estimates shows their time and date, because they stay visible after the session.
- The headline says "were" with the date or time when the estimates are from an earlier day, a closed session or old prices.
- Category bars show the 6 categories with the most funds, so that a high return does not decide which ones appear. They are then sorted by return.
- Sectors use the names of the fund houses. The 6 with the largest average weight are shown, with that weight.
- The small line of a mover is not shown on phones.

### 5.2 Explore Mutual Funds `/funds`

```
FundExplorerPage
├── PageHeader
├── FilterBar
│   ├── SearchField             name, AMC, scheme code, ISIN
│   ├── MultiSelect             category, AMC
│   ├── Select                  plan, option
│   ├── Toggle                  has an estimate
│   └── ActiveFilters           removable chips, "Clear all"
├── ResultSummary               "248 schemes. Sorted by name."
├── FundTable
│   └── FundRow                 name, AMC, category, official NAV and date, 1Y, 3Y, 5Y, estimate available
├── SelectionBar                appears after the first tick, "Compare" and "Check overlap"
└── Pagination                  25, 50 or 100 per page
```

- **Defaults:** Direct plan, Growth option, sorted by name A to Z.
- **Sorting:** name, NAV date, 1M, 6M, 1Y, 3Y and 5Y return. The active column shows direction. Missing values are last in both directions.
- **Returns** use the same end date rules as the performance page, and the header says "per year" for 3Y and 5Y.
- **Filters apply at once** on desktop. On a phone they open as a full-screen sheet with "Show 42 schemes".
- **Everything is in the URL:** `/funds?q=&category=&amc=&plan=direct&option=growth&sort=name&page=1`. Browser Back restores the previous list and scroll position. Changing a filter returns to page 1.
- **Selection** holds up to five funds. The sixth tick is refused with "You can compare up to 5 funds. Remove one first." Selection is kept in the URL only and is not saved anywhere **[UX-5]**.
- Merged, renamed or closed schemes have a text label and stay searchable.

**AMC pages.** `/amcs` is an alphabetical list with scheme counts. `/amcs/:amcId` shows the AMC name, a link to its official site, and the same `FundTable` with AMC fixed.

### 5.3 Fund detail `/funds/:schemeCode`

```
FundPage
├── FundHeader                  breadcrumb, name, category, scheme code
│   ├── PlanSwitch, OptionSwitch
│   └── actions                 Compare, Check overlap
├── FundTabs                    Overview, Indicative NAV, Performance, Holdings, Risk
└── tab content
```

**Overview tab**

```
OverviewTab
├── OfficialNavValue | IndicativeNavValue     side by side, estimate only if eligible
├── PerformanceSnapshot                       1Y, 3Y, 5Y, with dates
├── TopHoldings                               10 largest, portfolio date
├── SectorBars                                5 largest and "Others"
├── RiskSnapshot                              volatility, maximum fall
└── FundFacts                                 benchmark, expense ratio, AUM, each with its date
```

- Each tab is a real URL, so it can be shared and opened directly.
- Plan and option are always visible in the header. Switching changes the scheme code in the URL and keeps the current tab. An unavailable combination is disabled with a reason.
- For funds without an estimate, the estimate card is replaced by one line: "No indicative estimate for this category", with a link to the reason. The tab stays, so the layout does not change between funds.
- Facts without a reliable source are left out.

**Indicative NAV tab**

```
EstimateTab
├── OfficialNavValue | IndicativeNavValue
├── EstimateDisclaimer
├── EstimateFacts               coverage, portfolio date, price times, calculated, source, method
├── IntradayEstimateChart       on the estimate card, stored estimates only, gaps left open
├── SectorRing                  portfolio by sector, 5 largest and "Others and cash"
├── ContributionList            section 6.3
└── UnpricedHoldings            missing, stale, suspended, unmapped, each with weight and reason
```

### 5.4 Indicative NAV Tracker `/inav`

```
TrackerPage
├── PageHeader                  title and purpose; calculation time, next expected, Pause updates
├── EstimateDisclaimer          directly above the table
├── FilterBar                   search, category, AMC, plan for the NAV shown, status
├── StatusCounts                "10 funds: 6 delayed, 2 partial, 2 withheld"
├── EstimateTable
│   └── EstimateRow
└── SourceLine                  price source, method, neutral-order note
```

![Tracker](design/tracker.png)

| Column | Content |
|---|---|
| Fund | Name, AMC, category |
| Official NAV | Value and NAV date |
| Estimated movement | Percentage with sign, arrow and `est.` |
| Indicative NAV | Rupee estimate, or "Percentage only" |
| Coverage | Share of equity with a usable price |
| Portfolio | Disclosure date |
| Status | Badge |

- **The two estimate columns share a green tint**, and the green card directly above the table holds the label, times and disclaimer.
- **Bars** in the movement column share one scale, so rows can be compared without reading each number.
- **One row per scheme**, because every plan shares the same estimated percentage. The plan filter changes only the rupee columns, and defaults to Direct Growth.
- **Default order** is estimated movement, high to low, and the header says so. Withheld funds are always last, whatever the direction.
- **A withheld row** replaces both estimate cells with the reason, in words.
- **Opening a row** goes to the fund's Indicative NAV tab. There is no separate detail panel to maintain.
- **Updates:** the page asks for new data every 60 seconds while visible. New estimates normally arrive every 5 minutes. Changed values are replaced quietly, without flashing.
- **Rows do not move under the reader.** While the pointer or keyboard focus is inside the table, the order is held and "New order available. Update" is offered. "Pause updates" stops all automatic changes. Screen readers hear only "Estimates updated, prices to 11:10 IST".
- **Price delay** is on the page header and site header. Oldest and newest price times are on the fund's tab.

**As built on 2026-12-26, different from the plan above:**

- The tracker is sorted by fund name, not by movement. The list comes in pages, and sorting one page by movement would look like a ranking of all funds. With a fixed order, rows do not move either.
- Search by name, the status filter, the counts by status and the bars are left out. Filters are category, AMC and plan.
- The column is called "Official NAV used", because it is the NAV of the previous trading day that the estimate starts from, and not always the latest one.
- The fund's section has no sector ring, because no sector classification is licensed.
- "Pause updates" is on the tracker and on the fund's section.

### 5.5 Historical Performance

**Across funds, `/performance`:** `FilterBar`, then a table of 1W, 1M, 3M, 6M, 1Y, 3Y, 5Y, 10Y and since inception. The common end date is stated above it. One category is selected by default to avoid mixing unlike funds.

**For one fund, `/funds/:schemeCode/performance`:**

```
PerformanceTab
├── PeriodSwitch                1M, 6M, 1Y, 3Y, 5Y, 10Y, Max
├── NavHistoryChart             official NAV, or growth of 100
├── ReturnsTable                each period with start date, end date, formula
├── RollingReturns              1Y or 3Y window; minimum, median, maximum
└── PerformanceNotes            "Past performance may not be sustained", method link
```

- The chart shows **NAV in rupees** by default. Adding a benchmark switches it to **growth of 100**, because a fund NAV and an index have different units. Two vertical axes are never used.
- The benchmark option appears only when Gate D is open. Its name always includes "TRI".
- Hover, touch or arrow keys show the date and the published NAV. "View as table" gives the same data.
- A fund younger than the period shows "Started 12 Mar 2025" instead of a return.
- For IDCW options without distribution data, returns are replaced by "Returns are not shown for this option because payout data is incomplete", with a link to the Growth option.
- Estimates never appear on this page.

### 5.6 Fund Holdings

**Across funds, `/holdings`:** a table of funds with portfolio date, age, number of holdings, weight of the 10 largest, equity share and cash share.

**For one fund, `/funds/:schemeCode/holdings`:**

```
HoldingsTab
├── DisclosureBar               date selector, age, published date, link to source file
├── ViewSwitch                  Holdings, Sectors, Changes
├── AllocationBar               equity, cash, debt, derivatives, foreign, other
└── one of
    ├── HoldingsTable           instrument, ISIN, type, sector, weight, quantity, market value
    ├── SectorTable             section 5.9
    └── ChangesTable            two dates; added, removed, increased, reduced
```

- The total weight is shown as disclosed, for example "Total 99.7%", and is never adjusted to 100%.
- Older portfolios carry the notice "You are viewing the portfolio of 31 Aug 2026. The latest is 30 Nov 2026."
- **Changes** says at the top: "Differences between two disclosures. They do not show when, or at what price, anything was traded." Quantity change and weight change are separate columns. Quantities not adjusted for splits or bonuses are marked "Not adjusted".
- The view and date are in the URL: `?view=changes&from=2026-10-31&to=2026-11-30`.

**Changes, as built in Module 14:** the switch has "Holdings" and "Changes between dates". Sectors stay below the holdings and have their own table in the changes. The number of each kind of change is a button that filters the table. New and no longer listed securities have no difference instead of one from zero. The bars use the first two series colours, not those of gains and losses, because a higher weight is neither. One sentence says that quantities are not adjusted, instead of a mark in each row.

### 5.7 Fund Comparison `/compare?schemes=`

```
ComparePage
├── FundPicker                  2 to 5 funds, add, remove
├── ComparabilityNotice         differing category, benchmark, plan or portfolio date
├── GrowthChart                 growth of 100 from the common start date
├── ComparisonTable             row groups: Basics, Returns, Risk, Portfolio, Estimate today
└── OverlapLink                 opens the same funds in Stock Overlap
```

- Funds are columns and metrics are rows. The first column and header stay in place while scrolling.
- One end date and one start date apply to all funds, and are printed above the results.
- Each fund keeps its colour and position when another is removed.
- **No cell is highlighted as the winner**, and there is no overall score **[UX-6]**.
- With no funds, the page shows the picker and one sentence. With one fund it asks for one more.
- An unknown scheme code in a shared link is reported by name, and the other funds still load.
- "Estimate today" is a separate row group with its own disclaimer.

![Comparison](design/compare.png)

**As built in Module 13, different from the plan above:**

- The row group "Risk" was added in Module 15, with standard deviation and maximum drawdown. "Estimate today" is left out, because Module 13 did not ask for it. A note on the page says what is not compared and why.
- Overlap is shown on the page itself, for each pair with the shares they have in common. "See every shared stock" opens the same funds in Stock Overlap.
- The largest holdings are lists side by side, and industries are a table with one row for each name. Names of different fund houses are joined only when they are equal, with a notice.
- An empty place in the address (`?schemes=A,,C`) keeps the colour and position of the others after a fund is removed.
- Colours follow the fund, also in the bars of holdings and industries. The figures beside them are always given as text.
- On phones, each figure is a block that lists the funds, instead of a table that scrolls sideways.

### 5.8 Stock Overlap `/overlap?schemes=`

```
OverlapPage
├── FundPicker
├── DateNotice                  only if portfolio dates differ
├── PairList                    every pair, highest first, up to 10
├── SharedWeightChart           the selected pair
└── CommonStocksTable           stock, held by, weight in each fund
```

![Overlap](design/overlap.png)

- **The pair list** answers "which of these are alike". Every pair shows its percentage and a bar on a fixed scale from 0 to 100%.
- **The chart** shows the selected pair as two columns. A coloured band joins each stock held by both, with its weight on each side. The largest shared weight is at the top.
- The page opens with the highest pair selected. The selected pair is stored in the URL.
- **The stock table** follows below for all selected funds. It is also the accessible form of the chart.
- When more than 12 stocks are shared, the smallest are combined as "8 more shared stocks".
- No Venn diagram is used. It would show the number of shared stocks, while the metric is shared weight **[UX-7]**.
- High overlap is described, never judged. The page does not say "too much".

**As built in Module 14, different from the plan above:**

- Sector overlap of the selected pair, a table of concentration with the date of each portfolio, and the sectors of all funds were added, because Module 14 asked for them.
- The stock table is also the heatmap. A stronger shade is a larger weight, on one scale for all funds, and every cell has its number. "Not held" and "Held, weight not given" are words, never 0%.
- The band chart is a list with one row for each stock, so that screen readers read the weights and long names wrap on phones.
- Bands and fund names keep their own colours. The page can hold five fund colours and five band colours, so every band has its name beside it.

### 5.9 Sector Analysis

```
SectorsPage  /sectors                     SectorPage  /sectors/:sectorId
├── ClassificationNote                    ├── SectorSummary
├── SectorTable                           ├── FundsBySectorWeight
│   average weight, change,               └── EstimatedContribution   Gate C
│   funds holding it, estimated movement
└── UnclassifiedNote
```

- The classification in use is named. Weight that cannot be mapped is shown as "Unclassified", never dropped.
- Averages state how they are calculated and across how many funds.
- Sector weights are bars sorted by size, with "Others" last. A ring is used only inside one fund, with at most 6 parts, and every part has its name and number beside it.
- Change compares two disclosures and shows both dates.

**As built in Module 15, different from the plan above:**

- `/sectors` compares two to five chosen funds, like the comparison. There are no averages over all funds and no `/sectors/:sectorId`, because without a common classification the names of different houses cannot be added up.
- The page says that names are the fund houses' own, instead of naming a classification. "Shares without a sector" takes the place of "Unclassified".
- Each fund has a Sectors tab: a ring with its list, concentration, the estimated contribution by sector on the green field used for estimates, and a table of both dates. The ring draws itself once, and not with reduced motion.
- "Not named" and "Not listed" are words, never 0%. The spread appears only when every fund names the sector.

### 5.10 Risk & Analytics

**Across funds, `/risk`:** one category and one period at a time. Columns are volatility, maximum fall, and, when permitted, Sharpe, Sortino, beta, alpha and tracking error.

**For one fund, `/funds/:schemeCode/risk`:**

```
RiskTab
├── PeriodSwitch                1Y, 3Y, 5Y
├── MetricCard (each)           value, one-sentence meaning, period, frequency, observations
├── DrawdownChart               fall from the previous peak, always zero or below
├── ConcentrationTable          weight of the 5 and 10 largest holdings, largest sector
└── AssumptionsPanel            annualisation, risk-free rate, benchmark, as-of dates
```

- Every metric has a plain meaning beside it, such as "Maximum fall: the largest drop from a peak to a later low in this period."
- Metrics that need a benchmark or risk-free rate are hidden until approved, with one line saying why.
- Too few observations gives "Needs at least 1 year of NAV history", not a number.
- No risk score, risk colour scale or suitability wording is used.

**As built in Module 15, different from the plan above:**

- Concentration is on the Sectors tab and the largest holdings in the comparison, not on the Risk tab.
- Metrics without data are not empty cards. One list under the cards, "Not shown for this period", gives the reason for each.
- Missing history says "NAV history too short" in tables.
- The table over all funds is sorted by name and cannot be sorted by a metric, so that it does not read as a ranking.
- On phones the open tab scrolls into view.

### 5.11 iNAV Accuracy `/accuracy`

```
AccuracyPage
├── PlainSummary                "On half of the 1,240 days checked, the estimate was within 0.09 points." (example)
├── FilterBar                   period, category, fund, method version
├── ErrorSummary                median, mean, 95th percentile, days, compared with "no change"
├── ErrorOverTimeChart
├── EstimateVersusOfficial      scatter, with a line for a perfect match
├── AccuracyTable               by fund: days, median, 95th percentile, average coverage
└── ExcludedDays                count for each reason
```

- The page opens with a sentence a non-specialist can read. Statistical terms follow.
- The number of days and the number of excluded days appear next to every summary.
- The "no change" comparison is always shown, including when it beats the estimate.
- Method versions are never combined. Synthetic results are never described as evidence of accuracy.
- With too little data the page says "Not enough days yet" and shows the count.
- Estimates appear here too, so the disclaimer does as well.
- `/accuracy?scheme=` is the link target from a fund page.

![Accuracy](design/accuracy.png)

**As built in Module 17:**

- Errors are in percent of the official NAV, not in points, because that is what `ACC-1` defines.
- Over all funds the headline says "In half of all comparisons". "On half of the days" is only for one fund.
- The scatter and the table of every day are on the view of one fund. Over all funds there would be thousands of dots, so that view has the error on each day, the table by fund, and a table by coverage and age of the portfolio.
- The chart also has the line of "no change".
- A second choice compares the estimate from official closing prices.
- A fund is chosen from the table or from its estimate page, not from a filter. The method version appears as a filter once there are two.

### 5.12 Market Overview `/market`

```
MarketPage
├── SessionPanel                today's session, next session, holidays
├── CategoryTable               full version of the dashboard panel
├── EstimatedMovers             full lists with category filter
└── SectorMovement              estimated, by sector
```

The dashboard shows short lists and this page shows complete ones. They use the same components and data.

**As built in Module 16, different from the plan above:**

- It also has the headline with the median line, the gauge, market indices, data ages and notices.
- Movers are the largest 10 in each direction, not all funds. The Indicative NAV Tracker lists every fund. The category is in the address.
- Estimates come first, and past returns have their own section with an "official NAV" badge. No table has both.
- Index levels are closing levels of the benchmarks that funds name, never levels from during the day. The section says "Index levels are not licensed" today.

### 5.13 Admin pages `/admin`

Built in Module 18 with the shared components and both themes. They have their own plain header without the market strip, are not linked from public pages, and ask search engines not to list them. The sign-in appears in place of the page that was asked for. Viewers see the same pages without buttons.

- The overview starts with what needs attention, in words that say what to do. Shares are rounded down, so 100% means complete.
- A button that starts work answers with what happened, including when nothing was started.
- A pause needs a reason. Recording rights needs the evidence and a confirmation, because it can open real data to visitors.
- Pages read again by themselves only while a job is running, so that an open page does not keep a session alive.

### 5.14 Reference pages

`/methodology` lists topics (estimate, coverage, returns, risk, overlap, accuracy). Each topic has: plain summary, formula, worked example with synthetic values, and limits. `/data-sources` lists each source with its schedule, delay, attribution and latest date. `/disclaimer` and `/privacy` hold legal text, which needs qualified review. Unknown URLs show a not-found page with search.

## 6. Charts and data displays

### 6.1 General rules

- **Library:** Lightweight Charts for time series, with its attribution notice. HTML and SVG for everything else.
- **One vertical axis.** The unit is printed on the axis.
- **Gaps stay open.** Missing points are never joined by a line. A gap in the day's estimates is shaded and explained.
- **Lines** are 2.5 to 3.5 px. A chart with one series has a soft fill below the line, and the estimate line has a faint glow. Charts with several series have no fill. Grid lines are thin and horizontal.
- **Series are labelled directly** at the line end, as well as in the legend when there are two or more.
- **Every chart has a title, a one-line description and "View as table".** The table is real HTML with the same values.
- Hover and touch show a crosshair with exact values. Arrow keys move the crosshair when the chart has focus.
- Tooltips use the original decimal text from the API, never a value read back from pixels.

### 6.2 Chart for each question

| Question | Display |
|---|---|
| How did it move today? | Line, percentage, zero line always visible |
| How has NAV grown? | Line, rupees or growth of 100 |
| How are all funds moving? | Gauge of up and down, and the median line |
| Which stocks moved the estimate? | Contribution list with bars left and right of zero |
| How do categories compare? | One bar per category, median plan |
| What does the fund own? | Ring by sector, and sorted bars by stock |
| How alike are these funds? | Pair list, and bands joining shared stocks |
| How far did it fall? | Line below zero |
| How good are the estimates? | Error over time, and a scatter against official change |

### 6.3 Stock contribution

**`ContributionList`** has one row per stock: name, weight, the stock's movement today, a small line of the day, a bar from a shared zero line, and the contribution. It is sorted from the largest rise to the largest fall and opens with the 8 largest contributions. "Show all" adds:

1. All other priced stocks.
2. **Assumed for stocks without a price**, with a hatched bar.
3. Cash and equivalents, assumed unchanged.
4. The total, which equals the estimated movement.

Row 2 matters. Method `EQ-1` assumes that unpriced equity moves like the priced average. Without this row the stocks would not add up to the estimate, and the assumption would be hidden **[UX-8]**. The mockup shows only the first 8 rows.

Values are percentage points with 3 decimals. Each stock shows its weight and its movement today. The weight is the one used in the calculation, moved forward from the disclosure date; opening the row also shows the disclosed weight and its date. "Show all holdings" expands the list.

**As built in Module 12:**

- The list opens with the 5 largest rises and the 5 largest falls, side by side on a desktop. The other priced shares, the assumed part, cash and the total are always visible, not only after "Show all", so the list always adds up.
- Disclosed weight, weight used, previous close, price and its time are in a table below the list, which can be sorted. They are not hidden behind a click.
- The small line of the day for each stock is left out, because only the newest estimate of a day keeps its shares.
- On the grey card for old prices, rises are `#8FE3B9` and falls `#FFC9BF`. The colours of the light theme could not be read there.

## 7. Responsive behaviour

| | Phone, 360 to 760 px | Tablet, 761 to 1080 px | Desktop, 1081 px and up |
|---|---|---|---|
| Navigation | Bottom bar: Dashboard, Tracker, Explore, Compare, Menu | Same bottom bar | Header menus |
| Search | Button opens a full-screen search | Same | Field in header |
| Page margin | 16 px | 24 px | At least 24 px, content up to 1376 px wide. |
| Official NAV and estimate | Stacked, official first | Side by side | Side by side |
| Tracker | One card per fund, estimates first | Same, with more facts in a row | Full table |
| Other fund lists | Cards | Table, fewer columns | Full table |
| Filters | Full-screen sheet | Wrapping row | One row |
| Comparison | One block per metric, listing each fund | Table with sticky first column | Table |
| Overlap | Pair list, then chart | Pair list, then chart | Side by side |
| Charts | 220 px high, fewer axis labels | 260 px | 280 px |

![Phone](design/phones.png)

- **Nothing important is dropped on a phone.** Estimates keep the disclaimer, coverage, portfolio date, price time and calculation time. The header shows the session, and the page header shows price time and delay.
- On phones and tablets each tracker row becomes a card. The estimates come first, then official NAV, coverage, portfolio date and status. All stay visible.
- Tabs scroll sideways with a fade at the edge, and the active tab is always scrolled into view.
- Touch targets are at least 44 × 44 px on phones, and at least 24 × 24 px elsewhere.
- Pages work at 200% text size, and at 400% zoom without sideways scrolling. Wide data tables scroll inside their own region.

## 8. States

States apply to each **panel**, not the whole page. One failed request never blanks the rest.

| State | Behaviour | Example wording |
|---|---|---|
| **Loading, first time** | Grey placeholders in the final layout, after 200 ms. No spinner and no fake numbers | Screen reader: "Loading fund list" |
| **Refreshing** | Old values stay with their old time until new ones arrive | None |
| **Empty, filters** | Name the active filters and offer to clear them | "No funds match these filters" |
| **Empty, not started** | Say what to do | "Add two funds to compare them" |
| **No data exists** | Say why | "This fund has disclosed one portfolio, so there is nothing to compare yet" |
| **Error** | Keep any earlier data, marked stale. Otherwise show a message, retry and reference number | "This section could not be loaded" |
| **Offline** | Notice at the top. Data on screen stays with its time | "You are offline. Showing data from 11:20 IST" |
| **Rate limited (429)** | Wait for `Retry-After`, then retry once | "Too many requests. Trying again in 20 seconds" |
| **Stale** | Grey card, white value, amber badge, last time, reason | "New prices are not arriving" |
| **Partial** | Value shown, amber badge, what is missing | "2 stocks have no usable price" |
| **Withheld** | No value. The failing rule and its limit | "Only 78.1% of the fund's equity has a usable price. At least 85% is needed" |
| **Unavailable** | One plain sentence, no retry button | "Benchmark data is not licensed yet" |
| **Not eligible** | One line in place of the estimate | "No indicative estimate for this category" |
| **Not found** | Search field and link to the explorer | "We could not find scheme 123456" |

**Missing values in tables** are words, never blank, zero or a bare dash: "Not available", "Not held", "Not calculated", "Not enough history".

**Withheld reasons** have fixed texts: coverage below the limit, portfolio too old, corporate action unresolved, holding could not be mapped, payout date (rupee value only), prices not received, and publication paused.

## 9. Component library

| Component | Purpose | Rules it enforces |
|---|---|---|
| `IndicativeNavValue` | Percentage, rupee value, status, times, coverage, portfolio date, disclaimer | Cannot be rendered without the required fields. In tables, the page's `EstimateDisclaimer` is required |
| `OfficialNavValue` | NAV with date and source | Shows the source text unchanged |
| `EstimateDisclaimer` | Exact mandatory text | No close button, no collapsed form |
| `StatusBadge` | Icon and word for a status | Accepts only known statuses |
| `DataStamp` | "As of", source and age | Absolute time always present |
| `ChangeValue` | Signed percentage with arrow and colour | Zero has no arrow and no colour |
| `MissingValue` | Reason in words | Requires a reason |
| `DataTable` | Sorting, sticky header, card layout on phones | Numbers right-aligned, missing values last |
| `FilterBar`, `ActiveFilters` | Filters stored in the URL | |
| `FundPicker` | Search and select 2 to 5 funds | Refuses a sixth with a message |
| `ChartFrame` | Title, description, table switch, attribution, states | A chart cannot be used without a table |
| `EstimateCard` | The green surface | The only component that may use the `estimate` surface. Needs an `EstimateDisclaimer` in the same view |
| `DirectionGauge`, `SectorRing`, `ContributionList`, `SharedWeightChart` | Signature graphics | Number always printed or reachable by keyboard, table view required |
| `ThemeSwitch` | Light or dark | Changes tokens only, never layout or content |
| `BarRow` | Weights and changes | Number always printed |
| `MetricCard` | Metric, meaning, period and assumptions | Requires period and observation count |
| `Notice` | Information or warning in the page | |
| `PanelState` | Loading, empty, error, unavailable | Used by every panel |
| `Button`, `Select`, `MultiSelect`, `Tabs`, `Drawer`, `Pagination`, `Skeleton` | Basics | Native elements first |

`IndicativeNavValue` in full:

```
IndicativeNavValue
├── "Estimate" label + StatusBadge
├── ChangeValue + "est."            or the withheld reason
├── rupee estimate + base NAV date  or "Percentage only"
├── price time, delay, calculation time
├── coverage, portfolio date
└── EstimateDisclaimer
```

## 10. Visual design

**The idea: one calm green and gold family, in a light and a dark theme that are clearly the same product.** Elegant serif headings, soft rounded cards, generous space and light movement. The estimate card is the richest element on every page, so it draws the eye first.

### 10.1 One design, two themes

This is a firm rule, from Charvit's request that the themes stay "in sync" with matching colours **[UX-9]**.

- **The same in both:** layout, spacing, fonts, components, icons, animations, wording, the estimate card, the gold label and line, and the fund initials.
- **Different:** page, card and divider backgrounds, text colours, and the brightness of the other colours. Their hue and meaning never change. Green stays green, gold stays gold.
- A component never checks which theme is active. It uses role names such as `card` or `gain`, and the theme supplies the value.
- Every new screen is reviewed in both themes side by side.

**Shared by both themes**

| Token | Value | Use |
|---|---|---|
| `estimate` | `#0F4A3C` to `#0A2F28`, lighter `#1E6B55` at the top right | **Estimate cards only** |
| `estimate-ink`, `estimate-muted` | `#F5F3E9`, `#B9CCC1` | Text on the estimate card |
| `gold` | `#E3BE6A` | Estimate label and estimate line |
| `estimate-gain`, `estimate-loss` | `#8FE3B9`, `#FFA596` | Changes on the estimate card |
| `estimate-stale` | `#4D5663` to `#3B434F` | Card of a stale estimate |

**Matched pairs**

| Token | Light | Dark | Use |
|---|---|---|---|
| `page` | `#F4F6F2` | `#0A1310` | Page background |
| `card` | `#FFFFFF` | `#111D19` | Cards, tables |
| `line` | `#E6EBE4` | `#20302A` | Dividers |
| `control` | `#7F8D85` | `#6B7F75` | Input borders |
| `ink` | `#14261F` | `#EEF3EE` | Text |
| `muted` | `#4E5E56` | `#9DB0A6` | Secondary text |
| `chip` | `#EDF1EB` | `#1A2A24` | Quiet badges, hovered rows |
| `action` | `#0F4A3C`, white text | `#6CC7A4`, `#06201A` text | Main button, active menu item |
| `gain` | `#13734F` | `#7FE0B5` | Rises |
| `loss` | `#B23A3A` | `#F47A70` | Falls |
| `warning` | `#6A4700` on `#F6E7C1` | `#F3D58A` on `#3A2F14` | Partial, stale, notices, demo |
| `series-1` green | `#0F6B52` | `#3DAE86` | First compared fund |
| `series-2` gold | `#B8851C` | `#E8C67A` | Second compared fund |
| `series-3` blue | `#3C6FB6` | `#82ABE6` | Third compared fund |
| `series-4` purple | `#571F91` | `#A24BE0` | Fourth compared fund |
| `series-5` red-brown | `#7D2417` | `#C8502C` | Fifth compared fund |

Purple and red-brown were chosen in Module 13. Every pair of the five stays apart with red-green colour blindness and has at least 3:1 contrast on the card. With the rare blue-yellow colour blindness some pairs are close, so **a name beside every colour is required**. Red-brown is not `loss`, and is never used for text.

**Sector ring and overlap bands, in fixed order:** light `#0F5A47`, `#C9A24B`, `#4C9A7D`, `#8A5A3C`, `#7E9BB0`; dark `#3FA583`, `#DDB65C`, `#A9E6D0`, `#BE8763`, `#8FB0C8`. "Others" is grey. Light gold and light blue have less than 3:1 contrast on white, so **a name and number beside every part are required**.

**Red and green are hard to tell apart for some readers.** The light pair gave a borderline result in the colour-blindness check, and the dark pair passed. A sign is therefore always present, with an arrow on estimates, and bars also use direction.

Very soft green and gold light sits behind the top of the page. It never sits behind small text strongly enough to break the contrast rule.

### 10.2 Typography

**Source Serif 4** for headings and main figures, **Figtree** for everything else. Both are under the SIL Open Font Licence, have a ₹ symbol, and are used in both themes. Equal-width digits are switched on with `tabular-nums`. The product serves the fonts itself, so no visitor data goes to a font service **[UX-10]**.

| Style | Size / line height | Font and weight |
|---|---|---|
| Page headline | 28 to 42 px / 1.12 | Serif 600 |
| Main figure | 40 to 58 px / 1.1 | Serif 600 |
| Card title | 20 / 24 | Serif 600 |
| Metric value | 28 / 36 | Sans 750 |
| Movement in a table | 18 / 22 | Sans 750 |
| Body and table | 15 / 22 | Sans 500 |
| Fund name | 15 / 22 | Sans 650 |
| Disclaimer | 13 or 14 / 20 | Sans 500 |
| Notes, badges, table header | 13 / 19 | Sans 500 or 650 |

Sizes are set in `rem`. Chart labels are 12.5 px. No other text is smaller than 13 px on a desktop.

### 10.3 Spacing, shape and motion

- **Spacing scale:** 4, 8, 12, 18, 24, 36, 48 px. Cards are 18 px apart, in a 12-column grid.
- **Corners:** 18 px for cards, 12 to 16 px for tiles and menus, fully round for buttons, filters and badges.
- **Depth:** the light theme uses a very soft shadow. The dark theme uses a thin border instead.
- **Focus ring:** 3 px, 2 px away from the element, never removed.
- **Icons:** Lucide, 20 px, always with a word or a hidden label.

**Motion is light and has a purpose [UX-13].**

| Movement | When | Time |
|---|---|---|
| Cards fade in and rise 18 px, one after another | Page opens | 0.7 s |
| Chart lines draw from left to right | Page opens | 1.7 s |
| Bars and tiles grow, table rows appear in turn | Page opens | 0.5 to 0.9 s |
| Slow pulse on the latest estimate point | While the estimate is current | 2.6 s loop |
| Background light drifts | Always | 22 to 28 s |
| Cards lift 3 px | Pointer over a card, not over a table | 0.35 s |
| Fade between themes | Theme switch | 0.45 s |

- Text and numbers can be read before a chart has finished drawing.
- Entrance animation plays when a page opens, never when data refreshes. Updated values change without movement or flashing.
- The pulse stops when an estimate is stale, final or withheld, so it never suggests that old data is moving.
- "Pause updates" also stops the pulse. `prefers-reduced-motion` removes every animation.

### 10.4 Number and date formats

| Value | Format | Example |
|---|---|---|
| Official NAV | As published | ₹148.2164 |
| Rupee estimate | 2 decimals and `est.` | ₹148.57 est. |
| Percentage change | Sign, 2 decimals | +0.24%, −0.18%, 0.00% |
| Contribution | Sign, 3 decimals, "points" in the header | +0.114 |
| Weight and coverage | 1 decimal | 92.0% |
| Large amounts | Indian grouping, or crore | ₹12,34,567.89, ₹4,215 crore |
| Date | Day, short month, year | 24 Dec 2026 |
| Time | 24-hour with zone | 11:05 IST |
| Return over a year | "per year" in the label | 14.21% per year |

A value that rounds to zero is shown as zero, without sign, arrow or colour. The minus sign is `−`, not a hyphen. Coverage is **rounded down**, so 84.96% never appears as 85.0% next to a "withheld" message.

## 11. Accessibility

Target: WCAG 2.2 AA.

- Everything works by keyboard, in reading order. Dialogs and drawers hold focus and return it when closed.
- One `h1` per page, and landmarks for header, navigation, main and footer.
- Tables use real header cells, a caption, and `aria-sort` on the sorted column.
- A change is read as "up 0.24 percent, estimate". The status and time belong to the same description.
- Automatic updates can be paused, and are announced once per update, politely.
- Meaning never depends on colour, hover or position alone.
- Charts have a text summary and a table.

## 12. Writing style

- Short, plain sentences. "Portfolio disclosed as of", not "AUM constituents dated".
- Terms such as coverage or tracking error have a short explanation on the page and a link to the method.
- Say what happened and what it means. "New prices are not arriving", not "Feed error 503".
- Never describe data or funds as: live, real-time, accurate, guaranteed, best, top pick, safe, or something to buy or sell.

## 13. Key journeys checked against the design

| Journey | Path | Clicks |
|---|---|---|
| J1 Understand a fund | Search, fund page | 1 after typing |
| J2 Follow an estimate | Tracker, fund's Indicative NAV tab | 2 |
| J3 Compare funds | Explorer, tick funds, Compare | One for each fund, then 1 |
| J4 Check overlap | From comparison, Stock Overlap | 1 |
| J5 See portfolio changes | Fund, Holdings, Changes | 2 |
| J6 Judge the estimates | "See the record" on the estimate | 1 |
| J7 Data is missing | Covered by section 8 | |

J8 is the operator journey and belongs to the admin module.

## 14. What the API must provide

These needs came out of the design. They are input for the API module, not a contract.

| Need | Used by |
|---|---|
| Market session: state, open and close, next session, reason for closure | Header, dashboard, tracker |
| Enabled features | Menu, closed pages |
| Expected time of the first and next estimate | Tracker, fund page |
| The date an estimate is **for**, separate from the base NAV date | Rule UX-2 |
| Reason codes with values, such as actual and required coverage | Withheld and partial states |
| Contribution rows including "other priced", "assumed for unpriced" and "cash" | Contribution table |
| Weight used and weight disclosed | Contribution table |
| Unpriced holdings with reason and weight | Fund estimate |
| Reasons for gaps in the day's estimates | Intraday chart |
| Scheme-level list with a chosen plan for rupee values | Tracker |
| Status counts for the filtered list | Tracker |
| Median movement at each calculation time, and counts of up, down and unchanged | Dashboard headline, chart and gauge |
| Median plan return by category, with the number of funds | Category bars |
| Coverage limits, so the interface does not hard-code 85% and 95% | Messages |
| Common start and end dates | Comparison, performance |

The current backend provides stock prices and their feed status only (`/api/v1/market-data`). Everything else is still to be designed and built.

## 15. Decisions

| ID | Decision | Alternative and why not |
|---|---|---|
| UX-1 | Rupee estimates have 2 decimals | 4 decimals matches the official NAV, but suggests precision that has not been measured. The API keeps full precision |
| UX-2 | Once the official NAV for a day is published, that day's estimate becomes a comparison line | Keeping both prominent shows two answers for one day |
| UX-3 | Header with four grouped menus, and all pages in the footer | A sidebar shows every page at once, but takes 232 px from every chart and makes the site look like an admin tool. Revised on 2026-12-25 |
| UX-4 | Menu pages cover many funds, fund tabs cover one | Full charts in both would duplicate pages |
| UX-5 | Selected funds live only in the URL | Saving them would become a watchlist, which needs separate approval |
| UX-6 | No winner highlighting or scores | Could read as a recommendation (Q-3) |
| UX-7 | Pair list and joined columns for overlap | A Venn diagram shows counts, not weight. A matrix is compact but plain, and does not show which stocks are shared |
| UX-8 | The assumed part of the estimate has its own row | Hiding it would make the numbers not add up |
| UX-9 | Light and dark themes that share one colour family, layout and fonts | Two looks with their own colours were shown first. Charvit asked for matching themes. Revised on 2026-12-25 |
| UX-10 | Source Serif 4 and Figtree, self-hosted | One sans font is lighter to load, but looked plain. System fonts vary between devices |
| UX-11 | A deep green card with a gold label for every estimate | A solid blue field was clear, but Charvit disliked the look |
| UX-12 | The headline is a finding from the data | A page title such as "Dashboard" says nothing. Fixed templates keep it neutral |
| UX-13 | Light entrance animation, and a pulse only on current estimates | No motion felt flat to Charvit. Constant or flashing motion would distract and suggest live data |

**Assumptions:** the disclosure age is highlighted from day 36, and the refresh and coverage values come from Module 1. None has been tested with users.

**Not covered here:** logo and brand identity, final legal text, and marketing pages.

**Limits:** no user testing has been done. Text contrast was measured in both themes at desktop size, and the mockups were rendered at 1440, 820, 390 and 360 px. Real accessibility testing needs the built interface.

## 16. Coverage of the module request

| Requested | Section |
|---|---|
| 1. Application shell and navigation | 4 |
| 2. Dashboard hierarchy | 5.1 |
| 3. Fund explorer | 5.2 |
| 4. Fund detail | 5.3 |
| 5. Tracker table and detail | 5.4, 5.3 |
| 6. Performance charts | 5.5, 6 |
| 7. Holdings and contribution | 5.6, 6.3 |
| 8. Fund comparison | 5.7 |
| 9. Stock overlap | 5.8 |
| 10. Sector and risk | 5.9, 5.10 |
| 11. iNAV accuracy | 5.11 |
| 12. Responsive behaviour | 7 |
| 13. States | 8, 3.1 |
| 14. Typography, colours, components | 9, 10 |
| Component hierarchy and interactions | 5 |
| Official NAV versus iNAV | 2 |
| Disclosure dates and freshness | 3 |
