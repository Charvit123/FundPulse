-- A delay belongs to a price feed. It means nothing for a list of funds, so it can now be left out.
ALTER TABLE data_provider ALTER COLUMN declared_delay_minutes DROP NOT NULL;

-- No right is confirmed: AMFI's terms allow personal, non-commercial use only without written agreement.
-- https://www.amfiindia.com/terms-of-use
INSERT INTO data_provider (code, name, synthetic, attribution)
VALUES ('AMFI', 'Association of Mutual Funds in India', FALSE, 'Source: AMFI');

-- In every table below, provider_code and source_as_of say where the row comes from and which edition of the
-- source it was read from. ingestion_run_id is empty for rows that an operator entered.

CREATE TABLE amc (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code             TEXT        NOT NULL UNIQUE CHECK (code ~ '^[a-z0-9]+(-[a-z0-9]+)*$' AND length(code) <= 60),
    name             TEXT        NOT NULL CHECK (name = btrim(name) AND name <> ''),
    website_url      TEXT CHECK (website_url ~ '^https://[^[:space:]]+$'),
    provider_code    TEXT        NOT NULL REFERENCES data_provider,
    source_as_of     DATE        NOT NULL,
    ingestion_run_id BIGINT REFERENCES ingestion_run,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (provider_code, name)
);
COMMENT ON COLUMN amc.code IS 'Assigned by FundPulse for addresses and filters. AMFI''s NAV file has only the name';

-- Rows, not constants, because SEBI changes the categories. An old category stays, with its last date.
CREATE TABLE fund_category (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code             TEXT        NOT NULL UNIQUE CHECK (code ~ '^[a-z0-9]+(-[a-z0-9]+)*$' AND length(code) <= 60),
    group_name       TEXT CHECK (group_name = btrim(group_name) AND group_name <> ''),
    name             TEXT        NOT NULL CHECK (name = btrim(name) AND name <> ''),
    valid_from       DATE,
    valid_to         DATE,
    provider_code    TEXT        NOT NULL REFERENCES data_provider,
    source_as_of     DATE        NOT NULL,
    ingestion_run_id BIGINT REFERENCES ingestion_run,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (valid_from <= valid_to),
    UNIQUE NULLS NOT DISTINCT (provider_code, group_name, name, valid_from)
);
COMMENT ON COLUMN fund_category.group_name IS 'Such as "Debt Scheme". Empty when the source gives no group';

CREATE TABLE benchmark (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name             TEXT        NOT NULL CHECK (name = btrim(name) AND name <> ''),
    provider_code    TEXT        NOT NULL REFERENCES data_provider,
    source_as_of     DATE        NOT NULL,
    ingestion_run_id BIGINT REFERENCES ingestion_run,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (provider_code, name)
);

-- One fund with one portfolio. Its plans and options are in scheme_plan.
CREATE TABLE scheme (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    amc_id                BIGINT      NOT NULL REFERENCES amc,
    category_id           BIGINT REFERENCES fund_category,
    benchmark_id          BIGINT REFERENCES benchmark,
    name                  TEXT        NOT NULL CHECK (name = btrim(name) AND name <> ''),
    structure             TEXT CHECK (structure IN ('OPEN_ENDED', 'CLOSE_ENDED', 'INTERVAL')),
    status                TEXT CHECK (status IN ('ACTIVE', 'MERGED', 'CLOSED')),
    status_as_of          DATE,
    merged_into_scheme_id BIGINT REFERENCES scheme CHECK (merged_into_scheme_id <> id),
    launch_date           DATE,
    provider_code         TEXT        NOT NULL REFERENCES data_provider,
    source_as_of          DATE        NOT NULL,
    ingestion_run_id      BIGINT REFERENCES ingestion_run,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((status IS NULL) = (status_as_of IS NULL)),
    CHECK (merged_into_scheme_id IS NULL OR status IS NOT DISTINCT FROM 'MERGED'),
    UNIQUE (amc_id, name)
);
COMMENT ON COLUMN scheme.status IS
    'Empty when no source states it. A code in AMFI''s NAV file does not prove that the scheme is active';
CREATE INDEX scheme_by_category ON scheme (category_id);

-- What an AMFI scheme code stands for. One scheme can have several codes with the same plan and option, for
-- example for different payout frequencies, so that combination is not unique.
CREATE TABLE scheme_plan (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scheme_id            BIGINT      NOT NULL REFERENCES scheme,
    scheme_code          TEXT        NOT NULL UNIQUE CHECK (scheme_code ~ '^[A-Z0-9-]{1,20}$'),
    isin                 TEXT CHECK (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$'),
    isin_reinvestment    TEXT CHECK (isin_reinvestment ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$'),
    plan_type            TEXT CHECK (plan_type IN ('DIRECT', 'REGULAR')),
    option_type          TEXT CHECK (option_type IN ('GROWTH', 'IDCW', 'BONUS')),
    source_plan          TEXT,
    source_option        TEXT,
    provider_code        TEXT        NOT NULL REFERENCES data_provider,
    source_as_of         DATE        NOT NULL,
    ingestion_run_id     BIGINT REFERENCES ingestion_run,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now()
);
COMMENT ON COLUMN scheme_plan.isin IS 'AMFI''s "ISIN Div Payout/ ISIN Growth" column';
COMMENT ON COLUMN scheme_plan.isin_reinvestment IS 'AMFI''s "ISIN Div Reinvestment" column. It can be the only ISIN';
COMMENT ON COLUMN scheme_plan.plan_type IS 'Empty when the source''s text does not say. Never guessed from the name';
COMMENT ON COLUMN scheme_plan.source_option IS 'The source''s own words, such as "Monthly IDCW"';
CREATE INDEX scheme_plan_by_scheme ON scheme_plan (scheme_id);
CREATE INDEX scheme_plan_by_isin ON scheme_plan (isin);
CREATE INDEX scheme_plan_by_isin_reinvestment ON scheme_plan (isin_reinvestment);
