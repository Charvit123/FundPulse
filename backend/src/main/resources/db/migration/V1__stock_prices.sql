-- Sources and what we may do with their data. A right is false until a reviewer confirms it.
CREATE TABLE data_provider (
    code                   TEXT PRIMARY KEY,
    name                   TEXT        NOT NULL,
    synthetic              BOOLEAN     NOT NULL,
    declared_delay_minutes INTEGER     NOT NULL CHECK (declared_delay_minutes >= 0),
    can_store              BOOLEAN     NOT NULL DEFAULT FALSE,
    can_display            BOOLEAN     NOT NULL DEFAULT FALSE,
    can_derive             BOOLEAN     NOT NULL DEFAULT FALSE,
    can_redistribute       BOOLEAN     NOT NULL DEFAULT FALSE,
    can_use_commercially   BOOLEAN     NOT NULL DEFAULT FALSE,
    rights_end_on          DATE,
    attribution            TEXT,
    evidence_url           TEXT,
    reviewed_by            TEXT,
    reviewed_on            DATE,
    CHECK (synthetic
        OR NOT (can_store OR can_display OR can_derive OR can_redistribute OR can_use_commercially)
        OR (evidence_url IS NOT NULL AND reviewed_by IS NOT NULL AND reviewed_on IS NOT NULL))
);

INSERT INTO data_provider (code, name, synthetic, declared_delay_minutes, can_store, can_display, can_derive)
VALUES ('SYNTHETIC', 'Simulated prices', TRUE, 15, TRUE, TRUE, TRUE);

INSERT INTO data_provider (code, name, synthetic, declared_delay_minutes, attribution)
VALUES ('NSE_SNAPSHOT15', 'NSE cash market snapshot, delayed 15 minutes', FALSE, 15,
        'Source: NSE Data & Analytics Ltd');

-- Normal session times in IST. A change is a new row, so past days keep their own times.
CREATE TABLE market_timetable (
    effective_from DATE PRIMARY KEY,
    open_time      TIME NOT NULL,
    close_time     TIME NOT NULL,
    end_time       TIME NOT NULL,
    CHECK (open_time < close_time AND close_time <= end_time)
);

-- From 7 December 2026: continuous trading to 15:30, closing auction to 15:40. Earlier dates are not covered.
INSERT INTO market_timetable VALUES ('2026-12-07', '09:15', '15:30', '15:40');

-- Holidays have no times. Special sessions have their own.
CREATE TABLE market_calendar_exception (
    trade_date  DATE PRIMARY KEY,
    description TEXT NOT NULL,
    open_time   TIME,
    close_time  TIME,
    end_time    TIME,
    CHECK ((open_time IS NULL AND close_time IS NULL AND end_time IS NULL)
        OR (open_time < close_time AND close_time <= end_time))
);

-- NSE's 2027 holidays: https://nsearchives.nseindia.com/content/circulars/CMTR78111.pdf
-- Muhurat trading on 29 October 2027 has no announced times yet, so that day is a full holiday until it does.
INSERT INTO market_calendar_exception (trade_date, description) VALUES
    ('2026-12-25', 'Christmas'),
    ('2027-01-26', 'Republic Day'),
    ('2027-03-10', 'Id-Ul-Fitr'),
    ('2027-03-22', 'Holi'),
    ('2027-03-26', 'Good Friday'),
    ('2027-04-14', 'Dr. Baba Saheb Ambedkar Jayanti'),
    ('2027-04-15', 'Shri Ram Navami'),
    ('2027-04-19', 'Shri Mahavir Jayanti'),
    ('2027-05-17', 'Bakri Id'),
    ('2027-06-16', 'Muharram'),
    ('2027-10-29', 'Diwali Laxmi Pujan');

-- One row per provider identifier. The same company can appear once for each provider.
CREATE TABLE security (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider_code  TEXT        NOT NULL REFERENCES data_provider,
    provider_token TEXT        NOT NULL,
    symbol         TEXT        NOT NULL,
    series         TEXT        NOT NULL,
    name           TEXT        NOT NULL,
    isin           TEXT CHECK (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$'),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (provider_code, provider_token)
);
CREATE INDEX security_by_symbol ON security (provider_code, symbol);

CREATE TABLE ingestion_run (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job             TEXT        NOT NULL,
    provider_code   TEXT        NOT NULL REFERENCES data_provider,
    status          TEXT        NOT NULL CHECK (status IN ('RUNNING', 'SUCCEEDED', 'PARTIAL', 'FAILED')),
    started_at      TIMESTAMPTZ NOT NULL,
    lease_until     TIMESTAMPTZ NOT NULL,
    finished_at     TIMESTAMPTZ,
    files_stored    INTEGER     NOT NULL DEFAULT 0,
    files_failed    INTEGER     NOT NULL DEFAULT 0,
    prices_accepted INTEGER     NOT NULL DEFAULT 0,
    prices_rejected INTEGER     NOT NULL DEFAULT 0,
    message         TEXT
);
-- The lease: a job can have only one running row.
CREATE UNIQUE INDEX ingestion_run_one_running ON ingestion_run (job) WHERE status = 'RUNNING';

CREATE TABLE ingested_file (
    provider_code    TEXT    NOT NULL REFERENCES data_provider,
    trade_date       DATE    NOT NULL,
    file_name        TEXT    NOT NULL,
    sha256           TEXT,
    prices_accepted  INTEGER NOT NULL,
    prices_rejected  INTEGER NOT NULL,
    ingestion_run_id BIGINT  NOT NULL REFERENCES ingestion_run,
    PRIMARY KEY (provider_code, trade_date, file_name)
);

-- The last price of each security in each 5-minute interval, in rupees.
CREATE TABLE stock_price (
    security_id      BIGINT         NOT NULL REFERENCES security,
    interval_start   TIMESTAMPTZ    NOT NULL,
    trade_date       DATE           NOT NULL,
    source_time      TIMESTAMPTZ    NOT NULL,
    last_price       NUMERIC(18, 4) NOT NULL CHECK (last_price > 0),
    previous_close   NUMERIC(18, 4) CHECK (previous_close > 0),
    volume           BIGINT,
    received_at      TIMESTAMPTZ    NOT NULL,
    ingestion_run_id BIGINT         NOT NULL REFERENCES ingestion_run,
    PRIMARY KEY (security_id, interval_start)
);

CREATE TABLE price_feed_state (
    provider_code TEXT PRIMARY KEY REFERENCES data_provider,
    trade_date    DATE        NOT NULL,
    prices_as_of  TIMESTAMPTZ NOT NULL,
    received_at   TIMESTAMPTZ NOT NULL
);
