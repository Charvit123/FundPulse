# Frontend change log

Append a dated entry for every frontend update. Do not rewrite earlier entries except to correct a factual error, and explain the correction.

Each entry records functional and UI/UX behavior, technical changes, affected files and API or data contracts, responsive and accessibility considerations, tests actually run with their results, and decisions, assumptions, risks, limitations and follow-up work.

## Entries

### 2026-12-24: Interface design (no code)

- The design for all public pages is in `docs/UI_UX_SPECIFICATION.md`, with mockups in `docs/design/`.
- No frontend project, component, dependency or API contract was created, and no frontend tests exist.
- When coding starts, follow section 2 (official NAV versus estimate), section 8 (states) and section 9 (components). Section 14 lists the API data still needed.

### 2026-12-25: Interface design, revision 2 (no code)

- The visual design in `docs/UI_UX_SPECIFICATION.md` was replaced after Charvit's feedback. Sections 2, 4, 5, 6, 7, 9 and 10 changed.
- Estimates are shown on a solid blue field, published data on white. The font is Archivo, and navigation is in the header.
- `docs/design/mockups.html` is a clickable reference. Do not copy its code into the application.
- Still no frontend project, dependency, API contract or test.

### 2026-12-25: Interface design, revision 3 (no code)

- One green and gold design in matching light and dark themes replaces the blue design. Sections 2 to 7, 9, 10 and 15 of `docs/UI_UX_SPECIFICATION.md` changed.
- Components must use role-named tokens and never check which theme is active (section 10.1).
- Motion rules are in section 10.3. The pulse is only for current estimates, and reduced motion removes all animation.
- Fonts are Source Serif 4 and Figtree, to be self-hosted. The mockup loads them from Google Fonts, which the product must not do.
- `docs/design/mockups.html` is a clickable reference for both themes. Do not copy its code into the application.
- Still no frontend project, dependency, API contract or test.

### 2026-12-25: Frontend foundation (Module 4)

**Functional behaviour**

- The approved design now runs as an application: header menus on desktop, a bottom bar and an "All pages" sheet on phones and tablets, a footer with every page, and matching light and dark themes.
- All 11 menu pages and 4 reference pages have a working address. Each says "This page is not built yet" and shows no example figures. The dashboard introduces the sections until its data exists.
- The header reads the real price status from the backend every 60 seconds: demo label, market session, price time and delay. If the backend cannot be reached it says "Market status is not available". If only the last refresh failed, it keeps the older time and adds a Stale badge.
- Search opens `/funds?q=`. It returns no results yet, and says so.
- `/design-system` shows every shared component with invented content. It exists in development, and in a build only when `VITE_ENABLE_DESIGN_SYSTEM=true`.

**Technical**

- React 19.3, Vite 8.4, TypeScript 6.0, Tailwind CSS 4.3, React Router 8.5, TanStack Query 5.108, Lucide 1.96, Vitest 5.1, Playwright 1.66, ESLint 10, Prettier 3.

| Folder | Content |
|---|---|
| `src/app` | Router, navigation list, shell and pages |
| `src/features/market-data` | Price status for the header |
| `src/components` | Shared components. They must not import from `app` or `features` |
| `src/lib` | API client, query rules, theme, formats, sorting, settings. No UI |
| `src/styles` | `tokens.css` has the colours of both themes, `index.css` the Tailwind setup and animations |
| `src/test`, `e2e` | Test helpers with invented data, and browser tests |

- ESLint enforces the import direction in this table.
- The default Tailwind colours are removed, so only role names such as `bg-card` work. A component cannot pick a colour outside the design.
- `EstimateCard` contains the mandatory disclaimer. It cannot be used without it.
- `ErrorBoundary` goes around each panel. A failed page keeps the header, and a failed shell shows a simple reload page.
- The API client accepts GET only, checks each response, stops after 15 seconds and sends no cookies. Failed requests are retried twice, except 4xx. For 429 it waits as long as the server asks, up to 60 seconds, and retries once.

**API contract:** uses the existing `GET /api/v1/market-data/status`. Nothing changed in the backend.

**Adding a page:** build it in `src/features/<name>`, then replace its planned route in `src/app/routes.tsx`. The menu needs no change.

**Responsive and accessibility**

- Layouts change at 761 and 1081 px. Tables become one card per row on phones, with a "Sort by" field.
- Keyboard use, focus return, a skip link, page titles and focus on the new heading after navigation are built in.
- `prefers-reduced-motion` removes every animation.

**Checks run on 2026-12-25** (Node 22.24, Linux)

- `npm run check`: formatting, lint and types clean, 71 of 71 unit and component tests passed, production build succeeded (122 kB of script, compressed).
- `npm run e2e`: 30 of 30 browser tests passed in Chromium. They include automated WCAG 2.2 AA checks of 4 pages in both themes at 360 and 1440 px, and a check for sideways overflow at 6 widths from 320 to 1440 px.
- Started with the real backend on simulated prices: the header showed the demo label, session, price time and delay from the API.
- Not run on Windows or Node 24.

**Decisions and assumptions**

- The theme choice is stored in the browser as `fundpulse-theme`. A small script in `public/` applies it before the first paint. It is a separate file so that a strict Content Security Policy can be used later.
- The response type for the price status is written by hand. Generating types from OpenAPI starts with the API module, when there are more endpoints.
- `eslint-plugin-jsx-a11y` does not list ESLint 10 yet. `package.json` overrides this, because ESLint 9 is no longer supported. Its rules ran correctly here.
- `IndicativeNavValue`, `OfficialNavValue`, `ChangeValue`, charts, tabs, pagination and search suggestions belong to the modules that need them.

**Limits and follow-up**

- The background light moves slowly all the time, as approved. There is no pause button apart from the reduced-motion setting.
- On tablets, a wide table scrolls inside its card, so its header row does not stay in view.
- Not tested with a real screen reader, or in Firefox or Safari.
- The menu does not hide pages by launch gate yet, because the backend does not report the gates.

**Credentials:** none needed.

### 2026-12-26: Fund explorer (Module 6)

**Functional behaviour**

- `/funds` now searches by fund name, AMC, scheme code or ISIN, filters by category, AMC, plan, option and status, sorts by fund, AMC or category, and has pages of 25, 50 or 100.
- Each fund is one row, with up to 4 plans and their scheme codes, and the number of further plans.
- Filters, sorting and page are in the address, so a list can be shared and Back restores it. Values that are not valid are ignored.
- The page tells "No fund data is available yet" apart from "No funds match these filters". Today it always shows the first, because no fund list is approved.
- The source is shown above the list, with a demo label when any of the data is invented.
- The search field in the header now leads to real results.

**Technical**

- New folder `src/features/funds` and shared component `Pagination`. Pages that are built are listed in `builtPages` in `src/app/routes.tsx`.
- `src/test/fixtures.ts` holds the invented data that unit and browser tests share.

**API contract:** uses `GET /api/v1/funds`, `/amcs` and `/fund-categories`. `/funds/{schemeCode}` and `/amcs/{code}` are not used yet.

**Responsive and accessibility**

- Filters are in five, three or two columns. Rows become cards on phones.
- The number of results is announced to screen readers after each change.
- The accessibility check found that the page buttons and the footer had the same name. They now differ.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- `npm run check`: formatting, lint and types clean, 80 of 80 tests passed, production build succeeded (127 kB of script, compressed).
- `npm run e2e`: 34 of 38 passed. The other 4 were the accessibility problem above, and passed in a new run after the fix.
- The filter columns on phones were changed after that. The checks above and the 8 explorer browser tests were run again and passed.
- Opened with the real backend, on an empty database and on the test fixture, in both themes and at phone width.

**Differences from the design**

- All plans and options are listed at first, not only Direct and Growth. Otherwise a search for the code of a Regular plan would find nothing. Return columns, which need one plan, do not exist yet.
- Category and AMC take one value each, although the API accepts several. On phones the filters are on the page, not in a separate sheet.
- NAV, returns, the estimate filter and selecting funds to compare are left out until their modules exist.

**Limits and follow-up**

- Fund names are not links, because the fund page is not built. AMC pages and search suggestions are not built either.

**Credentials:** none needed.

### 2026-12-26: Fund page with official NAV (Module 7)

**Functional behaviour**

- New page `/funds/{schemeCode}`: the fund, its plans and options, the latest official NAV, and the NAV history in pages of 25, 50 or 100.
- The NAV is shown exactly as published, always with the day it applies to, its source and when it was received. It says when a NAV is late or was corrected, and "No official NAV is available" when there is none.
- Each plan has its own address. Fund names and scheme codes in the explorer now lead there.

**Technical**

- New folder `src/features/official-nav`, and `src/app/pages/FundPage.tsx`, which joins it with the fund feature. Response checks shared by both moved to `src/lib/parse.ts`.
- The NAV stays text from the response to the screen. `OfficialNavValue` accepts only official NAVs, so an estimate cannot be passed to it.

**API contract:** uses `GET /api/v1/funds/{schemeCode}`, `/nav` and `/nav/history`.

**Responsive and accessibility:** history rows become cards on phones. The selected plan is marked for screen readers. No sideways scrolling at 320, 761 and 1081 px, and no automated WCAG 2.2 AA violations in both themes at 360 and 1440 px.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- `npm run check`: formatting, lint and types clean, 93 of 93 tests passed, production build succeeded (128 kB of script, compressed).
- `npm run e2e`: 45 of 45 passed, with the installed Chromium set in `PLAYWRIGHT_CHROMIUM_PATH`.
- Opened with the real backend on invented data, in both themes and at phone width.

**Limits and follow-up**

- The page has no tabs, chart, performance, holdings or estimate yet. The NAV chart belongs to Historical Performance.
- The date filter of the history endpoint is not offered on the page. The explorer has no NAV column.
- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

### 2026-12-26: Historical performance (Module 8)

**Functional behaviour**

- The fund page has two sections with their own addresses, Overview and Performance. Performance shows the NAV chart with 7 periods, a table of returns with the dates and NAVs used, rolling returns, and notes on the benchmark and the method.
- The Historical Performance page lists funds of one category with returns from 1 week to 10 years, to one common end date. It warns when returns are not like-for-like, and is sorted by name.
- Each chart can be shown as a table. Missing results say why, and an IDCW option leads to the Growth option.

**Technical**

- New folder `src/features/performance`. New shared components `LineChart` and `ChoiceBar`. `FundPage` now holds `FundOverview` and `FundPerformance`.
- New dependency `lightweight-charts` 5.4 (Apache 2.0), as the design specifies. It is loaded only with a chart (55 kB compressed). Its licence requires the credit and link under each chart.
- Percentages stay decimal text and are formatted without binary rounding. Only the position of a point in a drawing uses a number.
- The library joins missing days with a line, so each part between gaps is a series of its own.

**API contract:** uses `/funds/{schemeCode}/performance`, `/performance/rolling`, `/performance/daily`, `/nav/series` and `/funds/performance`.

**Responsive and accessibility:** a chart is one stop for the keyboard, and arrow keys read each date and value. Gains and losses have a sign as well as a colour. Tables become cards on phones. No sideways scrolling at 320, 761 and 1081 px, and no automated WCAG 2.2 AA violations in both themes at 360 and 1440 px.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- `npm run check`: formatting, lint and types clean, 129 of 129 tests passed, production build succeeded (136 kB of script, compressed, plus the chart).
- `npm run e2e`: 57 of 58 passed. The failed test took a picture of a chart while it was being replaced. It was rewritten and then passed 5 of 5 runs. The other 57 were not run again, because only that test had changed.
- Opened with the real backend on invented NAVs, in both themes and at phone width.

**Differences from the design**

- The across-funds table leaves out "since inception", because it starts on a different day for each fund, and cannot be sorted by return, because that would sort only one page.
- The rolling window also offers 5 years. The method is explained on the page, because the Methodology page is not built.

**Limits and follow-up**

- The first category in the list is chosen at first, even if it has no Growth plans.
- The explorer has no return columns yet.
- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

### 2026-12-26: Disclosed holdings (Module 9)

**Functional behaviour**

- The fund page has a third section, Holdings, at `/funds/{schemeCode}/holdings`. It starts with the date of the portfolio, its age, when it was published and received, and its source, and says that these are not live positions.
- Earlier portfolios can be chosen. The date is in the address as `?asOf=`, and a notice says which one is the latest.
- Weights by asset type and by industry are shown as bars with numbers. The table has every line, and can be sorted by name, type, weight and value.
- A warning appears when a newer portfolio should have arrived. Without a portfolio, the page says why, for example that only selected fund houses are covered.
- Shares without a listed stock, weight or valid ISIN stay in the table and say so.

**Technical**

- New folder `src/features/holdings`, and `src/app/pages/FundHoldings.tsx`. Changing the plan keeps the section.
- `format.ts` has `formatWeight`, `formatCrore` and `formatQuantity`. Amounts stay decimal text. Only sorting and the length of a bar use numbers. A small amount gets up to 4 decimals instead of being shown as zero.

**API contract:** uses `GET /api/v1/funds/{schemeCode}/holdings` and `/holdings/history`.

**Responsive and accessibility:** rows become cards on phones. Bars are decoration, because each has its number as text. No sideways scrolling at 320, 761 and 1081 px, and no automated WCAG 2.2 AA violations in both themes at 360 and 1440 px.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- `npm run check`: formatting, lint and types clean, 149 of 149 tests passed, production build succeeded (140 kB of script, compressed, plus the chart).
- `npm run e2e`: the first run passed 69 of 70 and found that the table was too wide at 761 px. After the fix, 70 of 70 passed. One sentence was reworded after that, and formatting, types and the 20 holdings unit tests were run again.
- Opened with the real backend on an invented file, in both themes and at phone width.

**Differences from the design**

- The Sectors and Changes views are left out, because they belong to later modules. Fund Holdings in the menu still says that it is not built.
- Industries are in the fund house's own words, because no sector classification is licensed.

**Limits and follow-up**

- The date list has at most the 100 newest portfolios.
- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

### 2026-12-26: Indicative NAV (Module 11)

**Functional behaviour**

- The Indicative NAV Tracker at `/inav` lists funds with their estimated movement, value in rupees, coverage, portfolio date and status. A fund without an estimate shows the reason instead of a figure.
- The fund page has a new section, Indicative NAV, at `/funds/{schemeCode}/estimate`: the estimate beside the official NAV, the estimates of the day as a chart and a table, the shares behind it with their contribution, the shares without a usable price, and what the estimate leaves out. The overview also shows the estimate.
- The required disclaimer is part of every green estimate card, and above the tracker's table. Every estimated fund value is followed by "est.". Official NAVs keep their plain card.
- The tracker and the section ask for new estimates every minute while they are visible. "Pause updates" stops that.
- Old prices turn the card grey with a warning. Withheld estimates have a dashed outline and a reason.

**Technical**

- New folder `src/features/indicative-nav`, and `src/app/pages/FundEstimate.tsx`. An estimate and an official NAV have different types, so one cannot be passed as the other. A response that could be misread is refused.
- The filters, address handling and empty states of Historical Performance moved to `src/features/funds` (`PlanFilters`, `NoPlans`, `use-plan-search`), because the tracker needs the same. `ReturnValue` moved to `src/components`.
- Charts can have times as well as days. The line is interrupted where an estimate was withheld or missing.
- On estimate cards, tables, chips and chart lines now use colours that can be read on green and grey (`tokens.css`).
- Coverage is rounded down, so 84.996% never looks like 85%.

**API contract:** uses the three new indicative NAV endpoints in `docs/API_DOCUMENTATION.md`.

**Responsive and accessibility:** table rows become cards on phones, the chart works with arrow keys, and the same values are in a table. No sideways scrolling at 320, 761 and 1081 px, and no automated WCAG 2.2 AA violations in both themes at 360 and 1440 px, also for delayed, stale and withheld estimates.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- Formatting, lint and types clean, production build succeeded (146 kB of script, compressed, plus the chart). 167 of 167 unit tests passed. In the first run 4 failed: three older tests expected a fund page without estimates, and one expected that the tracker was not built. They were adjusted.
- Browser tests: 92 of 92 passed.
- Opened with the real backend on invented funds, in both themes and at phone width. This showed a chart line that was hard to see on green, and an unclear sentence about the assumed part. Both are fixed.

**Differences from the design:** listed in `docs/UI_UX_SPECIFICATION.md`, below section 5.4.

**Limits and follow-up**

- The tracker cannot be sorted by movement.
- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

### 2026-12-26: Stock contribution (Module 12)

**Functional behaviour**

- The Indicative NAV section of a fund shows which shares moved the estimate: the largest rises and falls as bars left and right of zero, the other shares, the hatched part that is assumed for shares without a price, cash, and a total that equals the estimated movement.
- Below it, a table that can be sorted has the disclosed weight, the weight used, price with time, price change with the previous close, and the contribution of each share. It replaces the table "Shares behind the estimate".
- Shares without a usable price are listed with the reason, and with what the estimate assumes for them.
- The card says that these are estimates from a dated portfolio and the available prices, and that they do not show what the fund manager holds, buys or sells now.
- A withheld estimate shows no contributions, only the missing shares. Parts that do not add up are hidden with an explanation.

**Technical**

- `ContributionSection`, `ContributionList`, `ContributionTable` and `contribution-data.ts` in `src/features/indicative-nav`. `EstimatedHoldings` was removed. A response that could be misread is refused.
- `formatPoints` gives contributions 3 decimals. `PointsValue` shows them in the colours of a return.
- Fixed: on the grey card for old prices, green and red figures could hardly be read in the light theme. This also affected the estimate itself since Module 11.

**API contract:** uses `GET /api/v1/funds/{schemeCode}/indicative-nav/contributions`. The list of shares in the estimate's own answer is no longer read.

**Responsive and accessibility:** one column on phones, two on desktops, with the same scale for all bars. Every bar has its figure as text. Bars grow once when they appear, unless reduced motion is set. No sideways scrolling at 320, 761 and 1081 px, and no automated WCAG 2.2 AA violations in both themes. That check cannot judge text on the coloured cards, so their contrast was calculated and looked at.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- Formatting, lint and types clean, 180 of 180 unit tests and 92 of 92 browser tests passed, production build succeeded (148 kB of script, compressed, plus the chart).
- Opened with the real backend on an invented fund, in both themes and at phone width, with current and old prices. This showed the unreadable colours above, and bars of the lower group in another scale. Both are fixed.

**Differences from the design:** listed in `docs/UI_UX_SPECIFICATION.md`, section 6.3.

**Limits and follow-up**

- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

### 2026-12-26: Fund Comparison (Module 13)

**Functional behaviour**

- `/compare` compares two to five funds. Funds are found with a search on the page, or with the new "Compare" button on a fund page. The funds and the chart period are in the address, so a comparison can be shared. Nothing is saved.
- It shows the growth of 100 as a chart or table, a table with scheme details, official NAV, returns and portfolio figures, the ten largest holdings of each fund, industries, and the overlap of each pair with the shares in common.
- A notice above the results says what is not like for like. Missing figures show the reason, never zero or a blank. No value is marked as the best, and there is no score.
- A note says what is not compared: fund size, expense ratios, benchmark returns and risk figures.
- With no funds, one fund, more than five, unknown codes or no fund data at all, the page says what to do.

**Technical**

- New folder `src/features/comparison`. `comparison-search.ts` holds the address, `comparison-data.ts` checks the answers, and percentages stay text.
- `MultiLineChart` and `draw-lines.ts` in `src/components/chart`. The base of the chart, its keyboard control and the credit are now shared with `LineChart` (`ChartFrame`).
- Checks for days, percentages and counts moved to `src/lib/parse.ts`.
- Two new series colours in `tokens.css`, checked for colour blindness and contrast with the other three.

**API contract:** uses `GET /api/v1/funds/compare` and `/api/v1/funds/compare/growth`.

**Responsive and accessibility:** on phones each figure is a block that lists the funds. On desktops the names of the funds stay in view, and on tablets the first column does. The chart works with arrow keys and has a table with the same values. Bars grow once, unless reduced motion is set. No sideways scrolling at 320, 761 and 1081 px, and no automated WCAG 2.2 AA violations in both themes at 360 and 1440 px, with five funds.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- Formatting, lint and types clean, 199 of 199 unit tests and 101 of 101 browser tests passed, production build succeeded. 20 unit and 9 browser tests are new. In the first run 3 of the new unit tests failed because of mistakes in the tests, which were corrected.
- Opened with the real backend on five invented funds, in both themes, at phone, tablet and desktop width.

**Differences from the design:** listed in `docs/UI_UX_SPECIFICATION.md`, section 5.7.

**Limits and follow-up**

- With five funds the page is long on a phone.
- The build warns that the main script is larger than 500 kB before compression. Loading pages on demand would solve it and is not part of this module.
- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

### 2026-12-26: Stock Overlap and portfolio changes (Module 14)

**Functional behaviour**

- `/overlap` shows the pairs of two to five funds with the highest overlap first, the chosen pair as a chart with a band for each shared stock, its sector overlap, a heatmap of all shared stocks, concentration, and sectors. Funds and pair are in the address. The comparison links to it, and back.
- The Holdings section of a fund has a new view, "Changes between dates" (`?view=changes&from=&to=`), with both dates as column headings, counts that filter the table, sectors, asset types, and lines that cannot be followed.
- Both say which days the portfolios are from. The changes say that they are not trades. The overlap says that it is not about what anybody has invested.
- Missing weights, funds without a portfolio, one portfolio only, dates without a portfolio and unknown codes have their own text. Nothing missing is shown as zero.
- **Fixed:** on a slow computer, adding two funds in quick succession on the comparison page could lose the first one.

**Technical**

- New folder `src/features/overlap`, and `changes-data.ts`, `PortfolioChangesView`, `ChangesTable`, `GroupChangesCard` and `weight-columns.tsx` in `src/features/holdings`. `FundSetPage` holds the picker and the states that comparison and overlap share.
- The fix changes the address at once (`flushSync`). That needs `RouterProvider` from `react-router/dom`, now used in `App.tsx`.
- `src/lib/security-event.ts` and `formatPointChange`. Five band colours and a heat scale in the styles, from the design.

**API contract:** uses `GET /api/v1/funds/overlap` and `/api/v1/funds/{schemeCode}/holdings/changes`.

**Responsive and accessibility:** tables become cards on phones. The band chart is a list with all weights as text. Shades and bars always have their number. No sideways scrolling at 320, 761 and 1081 px, and no automated WCAG 2.2 AA violations in both themes at 360 and 1440 px.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- Formatting, lint and types clean, 227 of 227 unit tests and 117 of 117 browser tests passed, production build succeeded. 28 unit and 16 browser tests are new.
- On the way, some new unit tests failed because of mistakes in the tests, which were corrected. One existing browser test failed once. Repeated under load it failed in 3 of 20 runs, which led to the fix above, and then passed 24 of 24.
- Opened with the real backend on three invented funds.

**Differences from the design:** listed in `docs/UI_UX_SPECIFICATION.md`, sections 5.6 and 5.8.

**Limits and follow-up**

- The build still warns that the main script is larger than 500 kB before compression.
- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

### 2026-12-26: Sector Analysis and Risk & Analytics (Module 15)

**Functional behaviour**

- `/sectors` compares the sectors of two to five funds, with concentration, shades by weight and the spread. Funds are in the address, and the comparison links to it.
- `/risk` lists standard deviation and maximum drawdown for a page of funds and one period, sorted by name, with warnings when funds are not like-for-like.
- A fund has two new tabs. **Sectors:** a ring with its list, concentration, estimated contribution by sector, and both dates. **Risk:** a card for each metric with its meaning and number of observations, a chart of the fall from the previous peak, and the assumptions.
- A metric without data is not shown. One line says why. Nothing missing is shown as zero.
- The comparison has the row group "Risk".
- On phones, the open tab of a fund scrolls into view.

**Technical**

- New folders `src/features/sectors` and `src/features/risk`, and the pages `FundSectors` and `FundRisk`. `Heat` and `PortfolioDates` moved out of the overlap feature, because two features use them now.
- The drawdown chart uses the existing chart component. The ring is SVG, without a new dependency.

**API contract:** uses the endpoints for sectors and risk metrics, `industries` in the contributions and `risk` in the comparison.

**Responsive and accessibility:** the ring and the chart have a list or table with every number. Automated WCAG 2.2 AA checks run in both themes, on phone and desktop widths.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- Formatting, lint and types clean, 254 of 254 unit tests and 148 of 148 browser tests passed, production build succeeded.
- On the way, some new tests failed because of mistakes in the tests, and two existing tests still expected both pages to be missing. They were corrected.
- Looked at in screenshots with invented data. The five changed pages were also opened with the real backend on a temporary database with two invented funds, without errors. The estimated contribution by sector was seen only with test fixtures.

**Differences from the design:** listed in `docs/UI_UX_SPECIFICATION.md`, sections 5.7, 5.9 and 5.10.

**Limits and follow-up**

- The build still warns that the main script is larger than 500 kB before compression.
- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

## 2026-12-26: Module 16, dashboard and market overview

**Functional**

- `/` is now the dashboard: a headline with the median estimated movement through the day, funds up and down, the three largest estimated rises and falls, one-year returns by category, sectors, and the age of each kind of data.
- `/market` has the session, ten movers in each direction with a category filter, all sectors, all categories with 8 periods, index levels, data ages and notices.
- Estimates have "est.", their time and date, and the disclaimer. Past returns say that they come from official NAVs. They never share a list or table.
- Old prices turn the estimate card grey and put a warning first. Missing data is named with its reason. Until there is fund data, the dashboard also links to the sections, as before.

**Technical**

- New folder `src/features/market-overview`. Both pages use one query, so moving between them makes no request. It refreshes every minute while the page is visible, and can be paused.
- Pages other than the dashboard are loaded when they are opened (`routes.tsx`). The main script went from 568 to 437 kB (173 to 139 kB compressed), and the build no longer warns about its size. A thin line at the top shows when a page takes longer to load.
- The gauge and the small lines are SVG, without a new dependency.

**API contract:** uses `/market/overview` and, for one category, `/market/movers`.

**Responsive and accessibility:** counts, movements and weights are always text. The chart has a table. Automated WCAG 2.2 AA checks run in both themes, on phone and desktop widths, also with old prices and without data. No sideways scrolling from 320 to 1440 px.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- Formatting, lint and types clean, 284 of 284 unit tests and 170 of 170 browser tests passed, production build succeeded.
- On the way, one existing test expected a page change to be immediate, and now waits for the page to load. The navigation tests drew the real chart, which jsdom cannot do, and now use a stand-in like the other tests.
- Looked at in screenshots with the real backend and 64 invented funds, in both themes, on desktop and phone.

**Differences from the design:** listed in `docs/UI_UX_SPECIFICATION.md`, sections 5.1 and 5.12.

**Limits and follow-up**

- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

## 2026-12-26: Module 17, iNAV accuracy

**Functional**

- `/accuracy` opens with a plain sentence on how close past estimates were, or with "Not enough days yet". Below are the median and 95th percentile error, the error of "no change", and what was left out, with reasons.
- The view of one fund (`/accuracy?scheme=`) adds a chart of estimated against official change, and every day with both NAVs. It is linked from the fund's estimate page.
- Period, category, kind of estimate and method version are in the address.
- Invented results say so above the figures. When "no change" was at least as close as the estimates, the page says that first.

**Technical**

- New folder `src/features/accuracy`. The page is loaded when it is opened. The chart over time is the shared one with several lines, the other is SVG. No new dependency.
- The page refuses an answer that has statistics from fewer days than required.

**API contract:** uses the three new endpoints under `/estimation-accuracy`.

**Responsive and accessibility:** both charts have their values in tables, and the first can be read with the arrow keys. Automated WCAG 2.2 AA checks run in both themes, on phone and desktop widths. No sideways scrolling at 320, 761 and 1081 px.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium)

- `npm run check` clean, 303 of 303 unit tests and 186 of 186 browser tests passed, 16 of them new. After two later changes of wording, `npm run check` and the 16 new browser tests ran again and passed.
- Looked at in screenshots with the real backend and invented results, in both themes, on desktop and phone.

**Differences from the design:** listed in `docs/UI_UX_SPECIFICATION.md`, section 5.11.

**Limits and follow-up**

- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none needed.

## 2026-12-26: Module 18, admin pages

**Functional**

- `/admin` with a sign-in, and the pages Overview, Jobs, Rejected data, Data sources and Audit log. No public page links to them, and search engines are asked not to list them.
- Operators can start jobs, also for chosen days, repeat a failed one, pause and resume, read a portfolio file again and record rights. Viewers see the same without buttons.
- When a session ends, the sign-in comes back and everything that was loaded is forgotten.

**Technical**

- New folder `src/features/admin` with its own layout. Its code is loaded only under `/admin`. No new dependency.
- `lib/api-client.ts`: `apiRequest` is the shared part, and `apiGet` for public pages still sends no cookies. Errors now have the fields that the server refused.
- Changes send the value of the `XSRF-TOKEN` cookie as a header. The session cookie cannot be read by scripts, and nothing is kept in the storage of the browser.
- Codes that a newer server may add are shown as readable words instead of failing.

**API contract:** uses the new addresses under `/api/v1/admin`. They must be on the same address as the pages.

**Responsive and accessibility:** automated WCAG 2.2 AA checks of all pages, the sign-in and the rights dialog, in both themes, on phone and desktop widths. No sideways scrolling at 320, 761 and 1081 px. Focus returns to the button after a dialog.

**Checks run on 2026-12-26** (Node 22, Linux, Chromium): formatting, lint, types and build clean, 326 of 326 unit tests and 229 of 229 browser tests passed, 23 and 43 of them new. Also used with the real backend, and looked at in screenshots.

**Limits and follow-up**

- No upload pages. The files are sent by command, as `docs/OPERATIONS.md` describes.
- Not tested in Firefox or Safari, or with a real screen reader.

**Credentials:** none in the frontend.

## 2026-12-26: Module 20, pages about the data and hosting

**Functional**

- Methodology, Data sources, Disclaimer and Privacy are built. Disclaimer and Privacy name the operator and a contact address.
- The bottom of each page has the market risk warning.
- `/licenses.txt` lists the licences of the bundled software and fonts.

**Technical**

- New folder `src/features/reference`. The pages have no data requests of their own.
- New optional settings `VITE_OPERATOR_NAME` and `VITE_CONTACT_EMAIL`. A build for a server refuses to start without them. In development the pages say that there is no public operator.
- `vite.config.ts` writes the licences. Nginx serves the build with a strict Content Security Policy, and nothing in the code had to change for it.

**API contract:** no change. 429 can now come from the web server, with `Retry-After`, which the pages already understood.

**Responsive and accessibility:** WCAG 2.2 AA checks of the four pages in both themes, on phone and desktop widths, without violations.

**Checks run:** formatting, lint, types and build clean, 328 unit tests passed. 244 of 245 browser tests passed in the full run. The failed one was a test that did not wait for the page, and passed 60 times after its correction. 241 browser tests also passed against the hosted build with its security headers.

**Limits and follow-up:** the texts are drafts until a lawyer has read them. `src/features/reference/MethodologyPage.tsx` must follow each new version of a method. Fund Holdings in the menu is still not built.

**Credentials:** none. Both new settings are public.

## 2026-12-27: Job for fund data on the admin pages

**Functional:** Jobs shows "Fund list, NAVs and portfolios", which operators can start. The list of runs can be filtered by it. The public pages did not change: they show the new data and its attribution as they do for any source.

**Technical:** `describe-operations.ts`, `RunList.tsx`, the fixtures and one new test. No new dependency.

**API contract:** `GET /admin/jobs`, `GET /admin/runs` and `POST /admin/jobs/{job}/runs` know the job `FUND_DATA`.

**Responsive and accessibility:** no new component.

**Checks run:** formatting, lint, types, build and 329 unit tests passed. The 43 browser tests of the admin pages passed. The other browser tests were not run locally, because no public page changed.

**Credentials:** none in the frontend.

## 2026-12-27: Mark for estimates whose accuracy was not checked

**Functional:** real estimates on the own computer say "Estimate, accuracy not checked" on the fund page, the tracker, the dashboard and Market Overview. The notes on the fund page explain it. Invented data keeps its own badge.

**Technical:** the new `components/EstimateBadge.tsx` replaces four copies of the badge. `parseOrigin` reads `unverified` from `meta.disclaimerCode`. No new dependency.

**API contract:** `INAV_UNVERIFIED` is a new value of `meta.disclaimerCode`.

**Responsive and accessibility:** the badge is text, as before. The longer label was not checked in a browser.

**Checks run:** formatting, lint, types, build and 330 unit tests passed. The browser tests were not run.

**Credentials:** none in the frontend.

## 2026-12-28: Label for simulated prices

**Functional:** the label at the top of every page says "Simulated stock prices" instead of "Demo data, not real funds", because real funds can be loaded while the prices are simulated. Lists and comparisons of invented funds keep the old label.

**Technical:** only the text in `MarketStatusStrip` and its tests changed. No change of the API.

**Tests run** (Windows): formatting, lint, types and build passed, and all 330 unit tests with `npx vitest run --maxWorkers=3`. With the usual number of workers, some tests ran into their time limit on this computer. The browser tests were not run, and `shell.spec.ts` was adapted.

**Accessibility:** no change.
