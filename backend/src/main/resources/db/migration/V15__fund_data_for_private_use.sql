-- Some sources allow their data on the user's own computer only. The application then ignores every recorded right in
-- staging and production, whatever the other columns say.
ALTER TABLE data_provider ADD COLUMN private_use_only BOOLEAN NOT NULL DEFAULT FALSE;
COMMENT ON COLUMN data_provider.private_use_only IS
    'The rights hold only on the user''s own computer, never on a server that others can reach';

-- BharatStock API, free plan. Clause "Caching, Data Retention & Active-Subscription Requirement" of its terms allows
-- storing answers for "personal, evaluation, internal, or non-commercial use", and no display to others.
INSERT INTO data_provider (code, name, synthetic, can_store, can_display, can_derive, private_use_only, attribution,
                           evidence_url, reviewed_by, reviewed_on)
VALUES ('BHARATSTOCK', 'BharatStock API, free plan', FALSE, TRUE, TRUE, TRUE, TRUE, 'Data via BharatStock API',
        'https://bharatstockapi.com/terms', 'Claude (not a legal review)', '2026-12-27');

-- One source can now cover several fund houses. A fund house still has one source.
ALTER TABLE disclosure_source DROP CONSTRAINT disclosure_source_pkey;
ALTER TABLE disclosure_source DROP CONSTRAINT disclosure_source_amc_id_key;
ALTER TABLE disclosure_source ADD PRIMARY KEY (amc_id);
CREATE INDEX disclosure_source_by_provider ON disclosure_source (provider_code);
