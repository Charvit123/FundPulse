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
