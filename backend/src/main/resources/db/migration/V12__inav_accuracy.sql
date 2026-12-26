-- Estimates of a finished day from the official closing prices, with the same method as during the day. They are only
-- for accuracy checks: compared with the last intraday estimate, they show how much of an error comes from the time and
-- the kind of the prices. Fractions, not percentages, as in portfolio_estimate.
CREATE TABLE closing_estimate (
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
    coverage            NUMERIC(12, 10) CHECK (coverage BETWEEN 0 AND 1),
    weight_basis        TEXT CHECK (weight_basis IN ('UPDATED', 'DISCLOSED')),
    disclosure_id       BIGINT REFERENCES portfolio_disclosure,
    priced_holdings     INTEGER     NOT NULL,
    unpriced_holdings   INTEGER     NOT NULL,
    UNIQUE (scheme_id, method_version, trade_date),
    CHECK ((status = 'WITHHELD') = (withheld_reason IS NOT NULL)),
    CHECK ((status = 'WITHHELD') = (movement IS NULL))
);
COMMENT ON COLUMN closing_estimate.valuation_time IS 'The end of the session that the closing prices belong to';
COMMENT ON COLUMN closing_estimate.calculated_at IS
    'Always before the next session opens, so that nothing that became known later is in it';

CREATE TABLE reconciliation_run (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    status      TEXT        NOT NULL CHECK (status IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
    started_by  TEXT        NOT NULL CHECK (started_by IN ('SCHEDULE', 'OPERATOR')),
    from_date   DATE        NOT NULL,
    to_date     DATE        NOT NULL,
    started_at  TIMESTAMPTZ NOT NULL,
    lease_until TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    compared    INTEGER     NOT NULL DEFAULT 0,
    excluded    INTEGER     NOT NULL DEFAULT 0,
    message     TEXT
);
COMMENT ON COLUMN reconciliation_run.compared IS 'New or changed results with an error figure. Unchanged ones do not count';
-- The lease: only one run at a time, over all instances of the application.
CREATE UNIQUE INDEX reconciliation_run_one_running ON reconciliation_run ((TRUE)) WHERE status = 'RUNNING';

-- One estimate beside the official NAV of the same plan and day, or the reason why there is no comparison. A changed
-- result is a new revision, and the old row stays. Rupees per unit for NAVs and errors, fractions for the rest.
CREATE TABLE accuracy_result (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scheme_plan_id           BIGINT      NOT NULL REFERENCES scheme_plan,
    trade_date               DATE        NOT NULL,
    estimate_basis           TEXT        NOT NULL CHECK (estimate_basis IN ('LAST_INTRADAY', 'OFFICIAL_CLOSE')),
    method_version           TEXT        NOT NULL REFERENCES estimate_method,
    accuracy_version         TEXT        NOT NULL,
    revision                 INTEGER     NOT NULL CHECK (revision >= 1),
    is_current               BOOLEAN     NOT NULL,
    represents_fund          BOOLEAN     NOT NULL,
    reconciled_at            TIMESTAMPTZ NOT NULL,
    reconciliation_run_id    BIGINT      NOT NULL REFERENCES reconciliation_run,
    exclusion_reason         TEXT,
    withheld_reason          TEXT,
    base_nav_date            DATE        NOT NULL,
    base_nav                 NUMERIC(18, 6),
    base_provider_code       TEXT REFERENCES data_provider,
    official_nav             NUMERIC(18, 6),
    official_provider_code   TEXT REFERENCES data_provider,
    indicative_nav           NUMERIC(18, 4),
    movement                 NUMERIC(14, 10),
    official_change          NUMERIC(14, 10),
    signed_error             NUMERIC(18, 6),
    percentage_error         NUMERIC(14, 10),
    no_change_error          NUMERIC(14, 10),
    valuation_time           TIMESTAMPTZ,
    estimate_status          TEXT,
    coverage                 NUMERIC(12, 10),
    weight_basis             TEXT,
    disclosed_on             DATE,
    priced_holdings          INTEGER,
    unpriced_holdings        INTEGER,
    price_provider_code      TEXT REFERENCES data_provider,
    disclosure_provider_code TEXT REFERENCES data_provider,
    UNIQUE (scheme_plan_id, trade_date, estimate_basis, method_version, accuracy_version, revision),
    CHECK ((exclusion_reason IS NULL) = (percentage_error IS NOT NULL)),
    CHECK (exclusion_reason IS NOT NULL
        OR num_nulls(base_nav, base_provider_code, official_nav, official_provider_code, indicative_nav, movement,
                     official_change, signed_error, no_change_error, valuation_time, coverage, disclosed_on,
                     price_provider_code, disclosure_provider_code) = 0)
);
COMMENT ON COLUMN accuracy_result.represents_fund IS
    'The plan that stands for its fund in figures over several funds, so that a fund with many plans counts once';
COMMENT ON COLUMN accuracy_result.percentage_error IS '(indicative_nav - official_nav) / official_nav';
COMMENT ON COLUMN accuracy_result.no_change_error IS
    '(base_nav - official_nav) / official_nav: the error of saying that the NAV has not moved';
CREATE UNIQUE INDEX accuracy_result_current
    ON accuracy_result (scheme_plan_id, trade_date, estimate_basis, method_version, accuracy_version)
    WHERE is_current;
CREATE INDEX accuracy_result_by_day ON accuracy_result (method_version, accuracy_version, estimate_basis, trade_date)
    WHERE is_current;
