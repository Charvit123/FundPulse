-- Jobs now read NAVs as well as prices, so their counters get a general name.
ALTER TABLE ingestion_run RENAME COLUMN prices_accepted TO records_accepted;
ALTER TABLE ingestion_run RENAME COLUMN prices_rejected TO records_rejected;
ALTER TABLE ingested_file RENAME COLUMN prices_accepted TO records_accepted;
ALTER TABLE ingested_file RENAME COLUMN prices_rejected TO records_rejected;
ALTER TABLE ingestion_run ADD COLUMN started_by TEXT NOT NULL DEFAULT 'SCHEDULE'
    CHECK (started_by IN ('SCHEDULE', 'OPERATOR'));

-- NAVs as published, in rupees per unit. Never an estimate. A corrected NAV is a new revision, and the old row stays.
CREATE TABLE official_nav (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scheme_plan_id      BIGINT         NOT NULL REFERENCES scheme_plan,
    nav_date            DATE           NOT NULL,
    revision            INTEGER        NOT NULL CHECK (revision >= 1),
    nav                 NUMERIC(18, 6) NOT NULL CHECK (nav > 0),
    source_text         TEXT           NOT NULL,
    is_current          BOOLEAN        NOT NULL,
    large_change        BOOLEAN        NOT NULL,
    provider_code       TEXT           NOT NULL REFERENCES data_provider,
    source_published_at TIMESTAMPTZ,
    received_at         TIMESTAMPTZ    NOT NULL,
    ingestion_run_id    BIGINT         NOT NULL REFERENCES ingestion_run,
    UNIQUE (scheme_plan_id, nav_date, revision),
    CHECK (CASE WHEN source_text ~ '^[0-9]+(\.[0-9]+)?$' THEN source_text::NUMERIC = nav ELSE FALSE END)
);
COMMENT ON COLUMN official_nav.nav_date IS 'The day the NAV applies to, as stated by the source';
COMMENT ON COLUMN official_nav.source_text IS 'The value exactly as published, such as "31.4089". This is what is shown';
COMMENT ON COLUMN official_nav.large_change IS
    'More than 20% away from the NAV before it when it was stored. A hint to check it, not a reason to hide it';
COMMENT ON COLUMN official_nav.source_published_at IS 'When the source says it last changed its file, if it says so';
-- One current value for each plan and day. Also serves the latest NAV and the history.
CREATE UNIQUE INDEX official_nav_current ON official_nav (scheme_plan_id, nav_date DESC) WHERE is_current;

-- Rows that could not be used. One line for each scheme code and reason, so that repeated runs do not fill the table.
CREATE TABLE rejected_nav (
    provider_code    TEXT        NOT NULL REFERENCES data_provider,
    record_key       TEXT        NOT NULL,
    reason           TEXT        NOT NULL,
    source_line      TEXT        NOT NULL,
    first_seen_at    TIMESTAMPTZ NOT NULL,
    last_seen_at     TIMESTAMPTZ NOT NULL,
    ingestion_run_id BIGINT      NOT NULL REFERENCES ingestion_run,
    PRIMARY KEY (provider_code, record_key, reason)
);
COMMENT ON COLUMN rejected_nav.record_key IS 'The scheme code, or the start of the line when it has none';
COMMENT ON COLUMN rejected_nav.ingestion_run_id IS 'The latest run that met the problem. Later runs without it mean it is solved';
