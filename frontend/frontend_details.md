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
