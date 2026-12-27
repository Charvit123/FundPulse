# FundPulse: Regulatory and Compliance

What a qualified lawyer has to review before a public launch. Written on 2026-12-26 from public sources, several of them summaries by law firms. **This is not legal advice. No lawyer has reviewed FundPulse. It has no registration, approval or licence of any kind,** and nothing on the site may suggest one.

## Questions for the lawyer

| | Question | What was found | What FundPulse does until then |
|---|---|---|---|
| 1 | Does publishing calculated returns, risk figures, sorted lists or estimates need a SEBI registration, for example as a research analyst? Does it change if the site is free, has advertisements or charges money? | The [Research Analyst Regulations](https://www.sebi.gov.in/sebi_data/attachdocs/oct-2026/1792127227860.pdf) cover research "for consideration". SEBI's [FAQs of July 2025](https://images.taxscan.in/feeds/2025/07/24/2068522-faqsonresearchanalystwatermark.pdf) count any economic benefit as consideration (34) and leave out statistical summaries of companies' financial data (4). They do not mention rankings or estimates of a NAV | No advice, rating, target or "best" label. Lists are sorted by name. No income from the site |
| 2 | May estimates from delayed exchange prices be published? | SEBI's [2024 circular](https://apmiindia.org/storagebox/images/Circulars/Norms%20for%20sharing%20of%20real%20time%20price%20data%20to%20third%20parties.pdf) restricts sharing real-time prices. A [2026 circular](https://taxguru.in/sebi/sebi-sets-conditions-educational-real-time-market-data.html) sets a 30-day lag for education | No real prices are connected. An "education" label is not relied on |
| 3 | Are there rules for showing past performance that apply to someone who sells nothing? | SEBI's [2017 circular](https://www.sebi.gov.in/sebi_data/attachdocs/1489580582241.pdf) has rules for advertisements of mutual funds. [PaRRVA](https://www.taxmann.com/post/blog/sebi-launches-parrva-for-verified-performance-in-ads/), in operation since 4 May 2026, verifies performance claims of advisers, research analysts and algorithmic trading providers | Dated history with its method, no claim about FundPulse's own results. The accuracy page shows errors and excluded days |
| 4 | Are the texts on the pages Disclaimer, Privacy, Methodology and Data sources enough, and may the site say that it is not registered? | | The texts are in `frontend/src/features/reference`. They were written by Claude and are drafts for this review |
| 5 | Is a legal entity, terms of use, or a grievance contact with fixed response times needed? | Not researched | The operator's name and address are mandatory settings. There are no terms of use |
| 6 | Which CERT-In duties apply? | The [directions of 2022](https://natlawreview.com/article/cyber-security-india-revamps-rules-mandatory-incident-reporting-allied-compliances) name body corporates and service providers: report within 6 hours, logs for 180 days in India, clocks synchronised with NIC or NPL or a source traceable to them | Logs for one year on the server. The provider's region must be in India. The time source must be set |
| 7 | Which duties of the DPDP Act apply to IP addresses in a log? | Its main duties start on [13 May 2027](https://www.khaitanco.com/sites/default/files/2025-11/ERGO%20-%20Digital%20Personal%20%20Data%20Protection%20Rules%20-%2015%20November%202025.pdf): notice, security, reports to the Board and the people affected, and logs for at least one year | No accounts, cookies or statistics for visitors. A Privacy page says what the log has |
| 8 | Do the contracts with data sources match what the site does? | See below | Nothing is shown without a recorded right |
| 9 | May names and trademarks of funds, fund houses and indices be shown? | Not researched | Only as plain text, no logos |

**Rules change.** Repeat this review every year, and before advertisements, paid features, a mobile app, a new fund category or real-time prices.

## Licences and attribution of data

Today **every source is closed for a public site.** [DATA_SOURCES.md](DATA_SOURCES.md) has the terms that were read. For each source, the written permission must answer: automatic download, storage and for how long, public display, derived figures, commercial use, website and app, attribution text, what happens to stored data at the end.

| Data | Source looked at | State on 2026-12-26 | Attribution |
|---|---|---|---|
| Fund list, official NAV | AMFI | Personal use only. **Written permission needed.** Drafts of the request are with Charvit | As the permission says |
| Portfolios | PPFAS, DSP, Tata, Aditya Birla Sun Life | **Written permission of each needed.** Others not read | Fund house and address of the file |
| Fund list, NAV, portfolios | BharatStock, free plan (2026-12-27) | **Own computer only.** Servers refuse it. A paid plan allows public display, but gives no warranty for the rights of the original owners | Data via BharatStock API |
| Stock prices | NSE, delayed by 15 minutes | **Paid contract needed**, and a written answer that public fund estimates are covered | As the contract says, with the delay |
| Stock prices, corporate actions | Upstox (2026-12-27) | **Own computer only**, with the own token. Servers refuse it. Showing the data to others is forbidden | Prices: Upstox |
| ISIN list, corporate actions, new ISINs for a public site | None | **No source** | |
| Index levels (TRI) | None | **No source.** Index names are trademarks | |
| Risk-free rate | CCIL, FBIL | **Rights not confirmed** | |

How it is enforced: each source has its own rights in the database, `can_store`, `can_display` and `can_derive`, all off at first. Recording them needs a person and the address of the evidence, and the audit log keeps it. `attribution` is shown beside the figures: check it against the contract before `can_display` is switched on. Rights with an end date stop by themselves.

**Software and fonts:** the licences are at `/licenses.txt` on the site and made with each build. Charts carry the notice that TradingView's Lightweight Charts asks for.

## Texts that must stay

| Text | Where |
|---|---|
| "Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction price or a guarantee of the NAV applicable to any purchase or redemption." | Beside every estimate, built into the component. Also on Disclaimer and Methodology |
| Mutual funds are subject to market risks. No advice, no sales | Bottom of every page, and Disclaimer |
| Date and source of each figure, delay of prices, date of the portfolio, coverage | Beside the figure |
| Name and address of the operator | Disclaimer and Privacy |

## If something goes wrong

The lawyer has to confirm these steps. Have the contacts ready before the launch.

1. **Write down the time** when it was noticed. The 6 hours of CERT-In start then.
2. Limit the damage: close the admin area or the site, change secrets, keep the logs. [Recovery](DEPLOYMENT_GUIDE.md#recovery) has the commands.
3. Report to CERT-In within 6 hours if it is on its list of incidents.
4. From May 2027, tell the Data Protection Board and the people affected without delay if personal data is involved, with details within 72 hours.
5. If a source's data was exposed or shown without a right, tell that source as its contract says.
6. For wrong figures, correct them, and say on the site what was wrong and when.
