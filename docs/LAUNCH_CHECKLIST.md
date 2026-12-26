# FundPulse: Launch Checklist

State on 2026-12-26: **not ready for a public launch.** The software and its deployment are prepared. Data rights, the legal review and tests with real data are missing, and none of them can be done by programming.

`[x]` is done and was checked. `[ ]` is open, with who has to do it.

## 1. Decisions

- [ ] Charvit: who the operator is, as a legal name, with a public contact address
- [ ] Charvit: domain, provider and monthly budget, see [costs](DEPLOYMENT_GUIDE.md#costs)
- [ ] Charvit: what opens first. The requirements plan estimates in percent (gates B, C and E). A site with NAVs and portfolios but without estimates (A, B and E) needs no price contract
- [ ] Charvit: written approval to open the site

## 2. Rights to the data

Details in [REGULATORY_AND_COMPLIANCE.md](REGULATORY_AND_COMPLIANCE.md#licences-and-attribution-of-data). Only the rows for the features that open are needed.

- [ ] Charvit: AMFI's written permission (gate A)
- [ ] Charvit: written permission of each fund house (gate B)
- [ ] Charvit: price contract that covers public estimates (gate C)
- [ ] Charvit: sources for ISINs and corporate actions (gate C)
- [ ] Charvit: index data and risk-free rate (gate D), or leave those figures empty
- [ ] Operator: rights and evidence recorded, attribution compared with each contract

## 3. Legal review

- [ ] Lawyer: the nine questions in [REGULATORY_AND_COMPLIANCE.md](REGULATORY_AND_COMPLIANCE.md#questions-for-the-lawyer)
- [ ] Lawyer: texts of Disclaimer, Privacy, Methodology and Data sources
- [ ] Finance professional: the methods in [FINANCIAL_CALCULATIONS.md](FINANCIAL_CALCULATIONS.md)

## 4. Data

- [ ] Developer: importer for the fund list. **Without it there are no funds**
- [ ] Developer: each adapter with real files, compared line by line
- [ ] Operator: holidays of the year, categories, names of schemes
- [ ] Operator: 60 trading days of hidden estimates, compared with official NAVs, before the release of the estimate (section 6.3 of the requirements)

## 5. Product

- [x] No personal portfolios, transactions, investor accounts or advice
- [x] Disclaimers beside each estimate and at the bottom of each page
- [x] Pages Methodology, Data sources, Disclaimer and Privacy
- [ ] Developer: the menu entry Fund Holdings opens a page that says "not built yet". Build it or hide it. The holdings of each fund are on its own page
- [ ] Developer: hide menu entries whose data has no permission
- [ ] Someone: Firefox, Safari, real phones and a screen reader

## 6. Security

- [x] Limits for each visitor, security headers, admin area only from allowed addresses
- [x] No known vulnerability in the Java and JavaScript libraries on 2026-12-26
- [x] No secrets in the code or its history
- [x] Automatic checks for each change and every Monday (`.github/workflows/ci.yml`)
- [ ] Charvit: two-step sign-in at GitHub, the hosting provider and the domain registrar
- [ ] Someone independent: security test of the site. Whether it is mandatory is a question for the lawyer

## 7. Server

- [x] Scripts for release, going back, backup, restore, monitoring and smoke test, rehearsed
- [ ] Operator: [first setup](DEPLOYMENT_GUIDE.md#first-setup) on a real server, first as staging
- [ ] Operator: backup from the outside storage restored. Private key in two places
- [ ] Operator: an alert and a missed heartbeat arrived on a phone
- [ ] Operator: time source as CERT-In asks
- [ ] Operator: load test on the real server: 50 requests a second, 95% within 500 ms (NF-1)
- [ ] Operator: recovery on a second server within 8 hours, tried once (NF-5)

## 8. The day of the launch

1. Not in market hours. A second person can be reached.
2. `deploy/release.sh`, and its smoke test passes with `prod`.
3. The five [checks by hand](DEPLOYMENT_GUIDE.md#smoke-test).
4. The admin overview has no problem that is not explained.
5. A backup of today is in the outside storage.
6. Look at the log for errors after 1 hour, after 1 day, and look for 429.

**Close the site again** when invented or wrong data is shown as real, when a permission is disputed, or when someone gets into the admin area: `deploy/compose.sh stop web`.

## Known limitations

**Data**

- No fund, NAV, portfolio, price or estimate from real data has ever been shown. All tests use invented data.
- How accurate the estimates are for real funds is unknown.
- Estimates cover only domestic equity funds. Purchases since the last portfolio, expenses and income are not in them.
- No benchmark returns, Sharpe, Sortino, alpha, beta, tracking error, fund size or expense ratio, because no source is approved.
- No returns for IDCW options.

**Operation**

- One server and one instance. A release interrupts the site for some seconds, and a broken server until it is replaced. The 99.5% target was not measured.
- Up to 24 hours of data can be lost with option A.
- Going back does not undo changes of the database schema.
- Logs are only on the server. Someone who takes it over could delete them.
- The application owns its database tables, so someone who controls it could remove the protection of the audit log.
- The base images had open findings on 2026-12-26: 11 rated high in the Java image, 6 in system packages and 5 in a helper program that is never started, and 30 in `gosu` of the PostgreSQL image, one of them critical. `gosu` only changes the user at the start and has no network function. Each release takes the newest images, and `deploy/compose.sh pull db` followed by `up -d db` renews the database.
- Prices and estimates are never deleted.
- Missing scheme names, holidays, corporate actions and the release of the estimate are entered with SQL, which the audit log does not see.
- The limits for visitors are first guesses.

**Interface**

- English only. Tested only in Chromium.
- Fund Holdings in the menu is not built.
