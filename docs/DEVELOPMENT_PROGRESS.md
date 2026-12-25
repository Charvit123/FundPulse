# FundPulse: Development Progress

Entries are appended in date order.

## 2026-12-24: Module 1, Product requirements and technical architecture

**Status:** Complete. Charvit's instruction on 2026-12-24, in reply to the approval request: "Do not wait for any approval from now onwards and fetch live stock data from NSE even if the data is delayed that should be fine".

**Goal and scope:** Planning only. No application code, project setup, dependency or database was created.

**Dependencies:** Module 0 discovery and `INSTRUCTIONS.md`.

**Files created**

- `docs/PRODUCT_REQUIREMENTS.md`
- `docs/SYSTEM_ARCHITECTURE.md`
- `docs/DEVELOPMENT_PROGRESS.md`

**File changed:** `README.md`, to link the documents.

The `docs/` location is part of the proposal. Charvit decided on 2026-12-24 to keep the repository public, so no licensed market data, secrets or private details may be committed.

**Main decisions proposed**

- Modular monolith with PostgreSQL only, and polling instead of push updates.
- Build on synthetic data. Real sources are switched on through launch gates A to E.
- The live price-based estimate is the core and is built first (Charvit's clarification, 2026-12-24).
- Percentage movement works without an official NAV. Rupee values need one.
- A 5-minute refresh. It starts with delayed prices.
- One portfolio estimate per scheme, applied to each plan's official NAV.
- "Indicative NAV Tracker" instead of "Live NAV Tracker" until a feed that justifies "live" is licensed.
- TypeScript 6.0.x until the lint tools support version 7.

**Checks run**

- All 5 Mermaid diagrams in the architecture rendered without errors.
- The module dependency table was checked by script: 17 modules, no cycles.
- The iNAV worked example and storage estimate were recalculated by script.
- No application tests exist or were run.

**Known issues and limits**

- Data rights are unresolved for AMFI, AMC files, prices and benchmarks (Q-1, Q-5, Q-6, Q-10).
- Portfolio disclosure deadlines in the 2026 SEBI rules are not confirmed (Q-4).
- Some SEBI circulars were read through secondary sources, marked in the documents.
- Legal review has not taken place.

**Credentials:** None required.

**Change logs:** `backend_details.md` and `frontend_details.md` need no entry, because neither side changed.

**Completion**

- [x] Requirements document
- [x] Architecture document
- [x] Go-ahead from Charvit (no line-by-line review recorded)

**Next module:** Project setup. Not started.

## 2026-12-24: Stock price ingestion

**Status:** Complete with simulated prices. Real NSE prices are blocked until there is a subscription.

**Request:** Charvit asked to fetch stock data from NSE, delayed if necessary, without waiting for approvals.

**Finding:** NSE's website terms prohibit automated collection, so the permitted route is NSE's paid feed. Buying it needs Charvit's decision.

**Scope:** Backend project, price tables, simulated and NSE sources, scheduled fetching and a read-only API. Not included: iNAV calculation, frontend and admin pages.

**Files:** `backend/` application, `compose.yaml`, and `docs/DATA_SOURCES.md`, `API_DOCUMENTATION.md` and `DATABASE_SCHEMA.md`. `README.md` and `SYSTEM_ARCHITECTURE.md` were updated.

**Commands run:** `mvn test`, `mvn test -Dtest='Nse*'`, `mvn -DskipTests package`, then the packaged application with the `local` profile.

**Results, decisions and known issues:** in `backend/backend_details.md`.

**Credentials:** `credentials.md` (not in Git) and `backend/.env.example` describe the NSE and database settings.

**Completion**

- [x] Backend project and database
- [x] Simulated prices, end to end
- [x] NSE adapter, tested against a local SFTP server with invented files
- [ ] Connection to NSE: blocked, needs a subscription
- [ ] Tests on PostgreSQL 17 through Docker: not run

**Next module:** Fund holdings and the iNAV calculation on simulated data. Not started.

## 2026-12-24: Module 3, UX, navigation and design system

**Status:** Design complete and ready for Charvit's review. The module asks for approval before coding, so no frontend code was started.

**Goal and scope:** Design of all public pages, navigation, states and visual system. Not included: API, backend, frontend code, admin screens, logo and legal text.

**Dependencies:** `PRODUCT_REQUIREMENTS.md` and `SYSTEM_ARCHITECTURE.md` from Module 1. No Module 2 prompt has been submitted. This module does not depend on it.

**Files created**

- `docs/UI_UX_SPECIFICATION.md`
- `docs/design/mockups.html`, a static design reference with invented data, and 6 images made from it

**Files changed:** `README.md`, `frontend/frontend_details.md` and this file.

**Main decisions** (all are in section 15 of the specification)

- "Indicative NAV Tracker" is used instead of "Live NAV Tracker", following accepted decision A-3.
- Estimates have their own colour, dashed border, `est.` suffix and 2 decimals. Official NAV has none of these.
- Once a day's official NAV is published, that day's estimate becomes a comparison line.
- The contribution list shows the part assumed for stocks without a price, so that it adds up.
- No winner highlighting, scores or saved fund lists.

**Checks run**

- Contrast of 27 colour pairs calculated by script. All meet WCAG AA for their use.
- Fund series colours checked by script for colour blindness: no failures, but 4 of 5 need direct labels or a table. The gain and loss pair is borderline, so signs and arrows are required.
- Mockups rendered in Chromium at 1440 px and 360 px and inspected. A script found no overflowing panels or cells.
- No application tests were run, because no application code changed.

**Known limits:** no user testing. Section 14 of the specification lists data the API does not provide yet.

**Credentials:** None required.

**Completion**

- [x] Specification covering all 14 requested items
- [x] Mockups of the dashboard, tracker, fund estimate, overlap, phone layouts and states
- [ ] Charvit's approval

**Next module:** Frontend project setup, once its prompt is submitted. Not started.

## 2026-12-25: Module 3, revision 2 of the design

**Status:** Ready for Charvit's review. No frontend code was started.

**Request:** Charvit: "design should be looks impressive not just regular design", and "no reference just do design on yourself but should be attractive".

**What changed**

- Estimates now sit on a solid blue field, and published data on white. Blue is used for nothing else apart from the logo.
- New signature graphics: a bar for every fund on the dashboard, a holdings map, contribution steps, and bands joining shared stocks.
- Very large figures and headlines in Archivo, replacing IBM Plex Sans. Full-width blocks replace bordered cards.
- Header menus replace the sidebar, so charts get the full width. The same 11 pages remain.
- Page scope, data rules, states and wording are unchanged.

**Files changed:** `docs/UI_UX_SPECIFICATION.md`, `docs/design/` (all mockups), `frontend/frontend_details.md` and this file. `mockups.html` is now a clickable, responsive preview with invented data. It is a design reference, not application code.

**Checks run**

- Contrast of 24 colour pairs calculated by script. All meet WCAG AA for their use.
- Colour-blindness check: the fund series passed, with yellow needing labels. Gain and loss are borderline on white and on blue, so signs, arrows and direction are required.
- The preview was rendered in Chromium at 1440, 820, 390 and 360 px, with no script errors and no sideways scrolling. At 360 px, the text of three small holdings tiles is slightly cut off. The specification handles this by combining small tiles.
- No application tests were run, because no application code changed.

**Credentials:** None required.

**Completion**

- [x] Redesign and specification
- [ ] Charvit's approval

**Next module:** Frontend project setup, once its prompt is submitted. Not started.
