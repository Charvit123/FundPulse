-- Fund houses whose portfolio files FundPulse can read. No row is added here, because no fund house has given
-- permission yet. A fund house without a row is not covered, and the API says so.
CREATE TABLE disclosure_source (
    provider_code TEXT PRIMARY KEY REFERENCES data_provider,
    amc_id        BIGINT NOT NULL UNIQUE REFERENCES amc,
    file_format   TEXT   NOT NULL
);
COMMENT ON COLUMN disclosure_source.file_format IS 'Selects the adapter, such as MONTHLY_SPREADSHEET';

-- Every accepted upload as received, so that a figure can always be traced back and a file can be read again.
CREATE TABLE disclosure_file (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider_code    TEXT        NOT NULL REFERENCES data_provider,
    sha256           TEXT        NOT NULL,
    file_name        TEXT        NOT NULL,
    content          BYTEA       NOT NULL,
    received_at      TIMESTAMPTZ NOT NULL,
    ingestion_run_id BIGINT      NOT NULL REFERENCES ingestion_run,
    UNIQUE (provider_code, sha256)
);

-- What a scheme said it held on one day. A changed portfolio is a new revision, and the old one stays.
CREATE TABLE portfolio_disclosure (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scheme_id        BIGINT      NOT NULL REFERENCES scheme,
    as_of_date       DATE        NOT NULL,
    revision         INTEGER     NOT NULL CHECK (revision >= 1),
    is_current       BOOLEAN     NOT NULL,
    provider_code    TEXT        NOT NULL REFERENCES data_provider,
    file_id          BIGINT      NOT NULL REFERENCES disclosure_file,
    sheet_name       TEXT        NOT NULL,
    source_url       TEXT CHECK (source_url ~ '^https://[^[:space:]]+$'),
    published_on     DATE,
    stated_total     NUMERIC(14, 8),
    holding_count    INTEGER     NOT NULL CHECK (holding_count > 0),
    fingerprint      TEXT        NOT NULL,
    received_at      TIMESTAMPTZ NOT NULL,
    ingestion_run_id BIGINT      NOT NULL REFERENCES ingestion_run,
    UNIQUE (scheme_id, as_of_date, revision)
);
COMMENT ON COLUMN portfolio_disclosure.as_of_date IS 'The day the portfolio was held, as stated in the file';
COMMENT ON COLUMN portfolio_disclosure.published_on IS 'When the fund house published the file, if the operator knows it';
COMMENT ON COLUMN portfolio_disclosure.stated_total IS 'The grand total in the file, as a fraction of net assets';
COMMENT ON COLUMN portfolio_disclosure.fingerprint IS 'Checksum of the holdings. The same portfolio again adds nothing';
-- One current portfolio for each scheme and day. Also serves the latest one and the history.
CREATE UNIQUE INDEX portfolio_disclosure_current ON portfolio_disclosure (scheme_id, as_of_date DESC) WHERE is_current;

-- Every line of a portfolio, including lines that match no known stock or miss a figure. A missing figure is NULL.
CREATE TABLE portfolio_holding (
    disclosure_id    BIGINT  NOT NULL REFERENCES portfolio_disclosure,
    position         INTEGER NOT NULL,
    source_row       INTEGER NOT NULL,
    name             TEXT,
    isin             TEXT CHECK (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$'),
    stated_isin      TEXT,
    asset_class      TEXT CHECK (asset_class IN ('EQUITY', 'FOREIGN_EQUITY', 'REIT_INVIT', 'DEBT', 'MONEY_MARKET',
                                                 'CASH', 'DERIVATIVE', 'MUTUAL_FUND', 'OTHER')),
    section          TEXT,
    industry         TEXT,
    rating           TEXT,
    quantity         NUMERIC(24, 6),
    market_value_inr NUMERIC(26, 4),
    weight           NUMERIC(14, 8),
    weight_text      TEXT,
    source_text      TEXT    NOT NULL,
    PRIMARY KEY (disclosure_id, position),
    CHECK (name IS NOT NULL OR stated_isin IS NOT NULL)
);
COMMENT ON COLUMN portfolio_holding.isin IS 'Only a valid ISIN. stated_isin has the text of the file';
COMMENT ON COLUMN portfolio_holding.asset_class IS 'From the heading above the line. Empty when the heading is not known';
COMMENT ON COLUMN portfolio_holding.industry IS 'The fund house''s own words. No licensed sector classification is used';
COMMENT ON COLUMN portfolio_holding.weight IS 'Fraction of net assets. Negative for payables and short positions';
COMMENT ON COLUMN portfolio_holding.weight_text IS 'As displayed in the file, for example "^" for a very small weight';
CREATE INDEX portfolio_holding_by_isin ON portfolio_holding (isin);

-- Problems found when a file was last read. Reading it again replaces them.
CREATE TABLE disclosure_issue (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    file_id          BIGINT NOT NULL REFERENCES disclosure_file,
    ingestion_run_id BIGINT NOT NULL REFERENCES ingestion_run,
    sheet_name       TEXT,
    source_row       INTEGER,
    reason           TEXT   NOT NULL,
    effect           TEXT   NOT NULL,
    source_text      TEXT
);
CREATE INDEX disclosure_issue_by_file ON disclosure_issue (file_id);

-- Holdings are matched with stocks by ISIN.
CREATE INDEX security_by_isin ON security (isin);
