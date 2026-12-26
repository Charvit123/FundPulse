-- What happened to a security between two portfolios. An operator enters each event from a source that permits it,
-- because none is approved yet. Without a row, two ISINs are two securities, however similar their names are.
CREATE TABLE security_event (
    source_code    TEXT NOT NULL REFERENCES data_provider,
    isin           TEXT NOT NULL CHECK (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$'),
    kind           TEXT NOT NULL CHECK (kind IN ('ISIN_CHANGED', 'MERGED', 'DELISTED')),
    effective_on   DATE NOT NULL,
    successor_isin TEXT CHECK (successor_isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$' AND successor_isin <> isin),
    evidence       TEXT NOT NULL CHECK (evidence <> ''),
    PRIMARY KEY (source_code, isin, kind),
    CHECK ((kind = 'DELISTED') = (successor_isin IS NULL))
);
COMMENT ON COLUMN security_event.kind IS
    'ISIN_CHANGED: the same shares have a new ISIN, for example after a split. MERGED: holders got shares of another company';
COMMENT ON COLUMN security_event.effective_on IS 'First day on which the old ISIN is no longer valid, or the share no longer listed';
COMMENT ON COLUMN security_event.evidence IS 'Address or number of the circular that says so';
-- An ISIN continues as one other ISIN at most, whatever the source.
CREATE UNIQUE INDEX security_event_one_successor ON security_event (isin) WHERE successor_isin IS NOT NULL;
