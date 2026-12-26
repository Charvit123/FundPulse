-- The industry of each share behind an estimate, in the fund house's words, so that contributions can be added up by
-- industry from the same portfolio that the estimate used.
ALTER TABLE estimate_holding ADD COLUMN industry TEXT;
COMMENT ON COLUMN estimate_holding.industry IS
    'As in the portfolio. Null when it gives none, and for estimates from before this column';

-- Inputs of alpha, beta and tracking error. An operator loads them from a source that permits it. None is approved
-- yet, so the table is empty. Only total return levels belong here: a price index leaves out dividends, which would
-- make every fund look better than it was.
CREATE TABLE benchmark_total_return_level (
    benchmark_id  BIGINT         NOT NULL REFERENCES benchmark,
    level_date    DATE           NOT NULL,
    level         NUMERIC(20, 6) NOT NULL CHECK (level > 0),
    provider_code TEXT           NOT NULL REFERENCES data_provider,
    PRIMARY KEY (benchmark_id, level_date)
);
COMMENT ON TABLE benchmark_total_return_level IS 'Official closing levels of the total return variant (TRI) of a benchmark';

-- Input of the Sharpe ratio, the Sortino ratio and alpha. One series is used for every fund.
CREATE TABLE risk_free_series (
    code          TEXT PRIMARY KEY,
    name          TEXT    NOT NULL CHECK (name <> ''),
    provider_code TEXT    NOT NULL REFERENCES data_provider,
    in_use        BOOLEAN NOT NULL
);
CREATE UNIQUE INDEX risk_free_series_one_in_use ON risk_free_series ((TRUE)) WHERE in_use;

CREATE TABLE risk_free_rate (
    series_code TEXT          NOT NULL REFERENCES risk_free_series,
    rate_date   DATE          NOT NULL,
    annual_rate NUMERIC(9, 6) NOT NULL CHECK (annual_rate > -1 AND annual_rate < 1),
    PRIMARY KEY (series_code, rate_date)
);
COMMENT ON COLUMN risk_free_rate.annual_rate IS
    'Simple yearly rate for 365 days as a fraction, so 0.0525 is 5.25%. The bounds catch percentages entered by mistake';
