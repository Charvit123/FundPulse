-- Official end-of-day figures of each stock, in rupees, as the price provider publishes them. Not adjusted for
-- splits, bonus issues or dividends. A price that the provider gives as zero is NULL, except the close, which is needed.
CREATE TABLE stock_daily_price (
    security_id      BIGINT         NOT NULL REFERENCES security,
    trade_date       DATE           NOT NULL,
    open_price       NUMERIC(18, 4) CHECK (open_price > 0),
    high_price       NUMERIC(18, 4) CHECK (high_price > 0),
    low_price        NUMERIC(18, 4) CHECK (low_price > 0),
    close_price      NUMERIC(18, 4) NOT NULL CHECK (close_price > 0),
    previous_close   NUMERIC(18, 4) CHECK (previous_close > 0),
    volume           BIGINT CHECK (volume >= 0),
    received_at      TIMESTAMPTZ    NOT NULL,
    ingestion_run_id BIGINT         NOT NULL REFERENCES ingestion_run,
    PRIMARY KEY (security_id, trade_date),
    CHECK (low_price <= high_price)
);
COMMENT ON COLUMN stock_daily_price.previous_close IS 'As stated in the same file';

-- ISINs for a price provider that has none. An operator uploads them from a source that permits it.
CREATE TABLE security_isin (
    price_provider_code TEXT        NOT NULL REFERENCES data_provider,
    symbol              TEXT        NOT NULL,
    series              TEXT        NOT NULL,
    isin                TEXT        NOT NULL CHECK (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$'),
    source_code         TEXT        NOT NULL REFERENCES data_provider,
    updated_at          TIMESTAMPTZ NOT NULL,
    ingestion_run_id    BIGINT      NOT NULL REFERENCES ingestion_run,
    PRIMARY KEY (price_provider_code, symbol, series)
);
CREATE INDEX security_isin_by_isin ON security_isin (price_provider_code, isin);

ALTER TABLE security ADD COLUMN isin_source_code TEXT REFERENCES data_provider;
ALTER TABLE security ADD CONSTRAINT isin_source_needs_isin CHECK (isin_source_code IS NULL OR isin IS NOT NULL);
COMMENT ON COLUMN security.isin_source_code IS 'Where a mapped ISIN came from. Empty when the price provider gave it';
ALTER TABLE security ADD COLUMN listed_on DATE;
COMMENT ON COLUMN security.listed_on IS
    'Date of the newest security list that has this stock. Older than the others means that it is no longer listed';

-- Prices that could not be used. One line for each stock and reason, so that repeated files do not fill the table.
CREATE TABLE rejected_price (
    provider_code    TEXT        NOT NULL REFERENCES data_provider,
    record_key       TEXT        NOT NULL,
    reason           TEXT        NOT NULL,
    trade_date       DATE        NOT NULL,
    first_seen_at    TIMESTAMPTZ NOT NULL,
    last_seen_at     TIMESTAMPTZ NOT NULL,
    ingestion_run_id BIGINT      NOT NULL REFERENCES ingestion_run,
    PRIMARY KEY (provider_code, record_key, reason)
);
COMMENT ON COLUMN rejected_price.record_key IS 'The provider''s token, or symbol/series for end-of-day prices';

-- A job with a row here is not started by its schedule. An operator can still start it.
CREATE TABLE ingestion_pause (
    job       TEXT PRIMARY KEY,
    reason    TEXT        NOT NULL,
    paused_at TIMESTAMPTZ NOT NULL
);

-- Latest runs of a job, for the operator's list and for the wait after repeated failures.
CREATE INDEX ingestion_run_by_job ON ingestion_run (job, id DESC);

-- Years whose holidays are complete in market_calendar_exception. In other years a holiday looks like a trading day.
CREATE TABLE market_calendar_year (
    year   INTEGER PRIMARY KEY,
    source TEXT NOT NULL
);
INSERT INTO market_calendar_year VALUES
    (2026, 'NSE/CMTR/71775 of 12 December 2025. Only from 7 December, when market_timetable starts'),
    (2027, 'https://nsearchives.nseindia.com/content/circulars/CMTR78111.pdf');
