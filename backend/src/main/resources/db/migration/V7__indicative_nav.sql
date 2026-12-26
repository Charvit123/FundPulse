-- Corporate actions of stocks. An operator enters them from a source that permits it, because none is approved yet.
CREATE TABLE corporate_action (
    source_code TEXT NOT NULL REFERENCES data_provider,
    isin        TEXT NOT NULL CHECK (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$'),
    ex_date     DATE NOT NULL,
    kind        TEXT NOT NULL CHECK (kind IN ('DIVIDEND', 'SPLIT', 'BONUS', 'RIGHTS', 'DEMERGER', 'OTHER')),
    description TEXT,
    PRIMARY KEY (source_code, isin, ex_date, kind)
);
CREATE INDEX corporate_action_by_isin ON corporate_action (isin, ex_date);

-- The period for which a source's list is complete. Outside it, "no corporate action" means "not known".
CREATE TABLE corporate_action_coverage (
    source_code   TEXT PRIMARY KEY REFERENCES data_provider,
    complete_from DATE NOT NULL,
    complete_to   DATE NOT NULL,
    CHECK (complete_from <= complete_to)
);

-- Versions of the method in docs/FINANCIAL_CALCULATIONS.md. Until a version is released, its estimates from real data
-- are calculated and stored, but not shown. Clearing the release hides them at once.
CREATE TABLE estimate_method (
    version      TEXT PRIMARY KEY,
    released_on  DATE,
    released_by  TEXT,
    evidence_url TEXT,
    CHECK (num_nulls(released_on, released_by, evidence_url) IN (0, 3))
);
COMMENT ON COLUMN estimate_method.evidence_url IS 'The accuracy results that the release is based on';
INSERT INTO estimate_method (version) VALUES ('EQ-1');

-- Categories that a method may be used for. A category without a row gets no estimate, whatever its name says.
CREATE TABLE estimate_category (
    category_code  TEXT PRIMARY KEY REFERENCES fund_category (code),
    method_version TEXT NOT NULL REFERENCES estimate_method,
    reviewed_by    TEXT NOT NULL,
    reviewed_on    DATE NOT NULL
);

CREATE TABLE estimate_run (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    method_version      TEXT        NOT NULL REFERENCES estimate_method,
    price_provider_code TEXT        NOT NULL REFERENCES data_provider,
    valuation_time      TIMESTAMPTZ NOT NULL,
    status              TEXT        NOT NULL CHECK (status IN ('RUNNING', 'SUCCEEDED', 'PARTIAL', 'FAILED')),
    started_at          TIMESTAMPTZ NOT NULL,
    lease_until         TIMESTAMPTZ NOT NULL,
    finished_at         TIMESTAMPTZ,
    shown               INTEGER     NOT NULL DEFAULT 0,
    withheld            INTEGER     NOT NULL DEFAULT 0,
    failed              INTEGER     NOT NULL DEFAULT 0,
    message             TEXT
);
COMMENT ON COLUMN estimate_run.shown IS 'Schemes with a movement, whether or not the method is released';
-- The lease: only one run at a time, over all instances of the application.
CREATE UNIQUE INDEX estimate_run_one_running ON estimate_run ((TRUE)) WHERE status = 'RUNNING';
CREATE INDEX estimate_run_by_valuation ON estimate_run (valuation_time DESC);

-- One estimate for each scheme and moment, because all plans share the portfolio. Fractions, not percentages. The
-- value in rupees is worked out for each plan on request, from the official NAV of base_nav_date.
CREATE TABLE portfolio_estimate (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scheme_id           BIGINT      NOT NULL REFERENCES scheme,
    method_version      TEXT        NOT NULL REFERENCES estimate_method,
    trade_date          DATE        NOT NULL,
    valuation_time      TIMESTAMPTZ NOT NULL,
    calculated_at       TIMESTAMPTZ NOT NULL,
    base_nav_date       DATE        NOT NULL,
    price_provider_code TEXT        NOT NULL REFERENCES data_provider,
    status              TEXT        NOT NULL CHECK (status IN ('COMPLETE', 'PARTIAL', 'WITHHELD')),
    withheld_reason     TEXT,
    movement            NUMERIC(14, 10),
    priced_movement     NUMERIC(14, 10),
    coverage            NUMERIC(12, 10) CHECK (coverage BETWEEN 0 AND 1),
    equity_weight       NUMERIC(14, 10),
    cash_weight         NUMERIC(14, 10),
    other_weight        NUMERIC(14, 10),
    weight_basis        TEXT CHECK (weight_basis IN ('UPDATED', 'DISCLOSED')),
    disclosure_id       BIGINT REFERENCES portfolio_disclosure,
    oldest_price_at     TIMESTAMPTZ,
    newest_price_at     TIMESTAMPTZ,
    priced_holdings     INTEGER     NOT NULL,
    unpriced_holdings   INTEGER     NOT NULL,
    estimate_run_id     BIGINT      NOT NULL REFERENCES estimate_run,
    UNIQUE (scheme_id, method_version, valuation_time),
    CHECK ((status = 'WITHHELD') = (withheld_reason IS NOT NULL)),
    CHECK ((status = 'WITHHELD') = (movement IS NULL)),
    CHECK (status = 'WITHHELD' OR (coverage IS NOT NULL AND disclosure_id IS NOT NULL AND newest_price_at IS NOT NULL))
);
COMMENT ON COLUMN portfolio_estimate.valuation_time IS 'The newest price time of the feed. Later prices are not in the estimate';
COMMENT ON COLUMN portfolio_estimate.base_nav_date IS 'The trading day before. Only the official NAV of exactly this day may be the base';
COMMENT ON COLUMN portfolio_estimate.priced_movement IS 'The part that comes from stocks with a usable price. The rest is assumed';
COMMENT ON COLUMN portfolio_estimate.weight_basis IS 'DISCLOSED when the closes of the disclosure day are not stored';

-- The shares behind an estimate. The newest estimate of a day keeps all of them. Earlier ones keep only the shares
-- without a usable price, because all of them would be millions of rows a day.
CREATE TABLE estimate_holding (
    estimate_id    BIGINT  NOT NULL REFERENCES portfolio_estimate ON DELETE CASCADE,
    position       INTEGER NOT NULL,
    name           TEXT,
    isin           TEXT,
    symbol         TEXT,
    weight         NUMERIC(14, 10),
    price          NUMERIC(18, 4),
    price_at       TIMESTAMPTZ,
    previous_close NUMERIC(18, 4),
    stock_return   NUMERIC(20, 10),
    contribution   NUMERIC(14, 10),
    problem        TEXT,
    PRIMARY KEY (estimate_id, position),
    CHECK ((problem IS NULL) = (contribution IS NOT NULL))
);
COMMENT ON COLUMN estimate_holding.problem IS 'Why the price could not be used. The figures that were found are kept';
