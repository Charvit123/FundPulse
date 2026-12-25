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
