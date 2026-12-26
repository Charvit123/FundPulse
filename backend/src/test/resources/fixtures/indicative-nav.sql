-- TEST FIXTURE, loaded after fund-master.sql and holdings.sql. Everything here is invented, and the rights and the
-- approval are not real. Never load it outside tests.
UPDATE data_provider SET can_derive = TRUE WHERE code = 'TEST_FUNDS';
INSERT INTO estimate_category VALUES ('equity-large-cap', 'EQ-1', 'test', '2026-12-24');
UPDATE security SET isin = 'INE000X01022' WHERE provider_token = 'T4';

INSERT INTO ingestion_run (job, provider_code, status, started_at, lease_until)
VALUES ('TEST_FIXTURE', 'TEST_FUNDS', 'SUCCEEDED', now(), now());
INSERT INTO disclosure_file (provider_code, sha256, file_name, content, received_at, ingestion_run_id)
SELECT 'ALPHA_PORTFOLIOS', 'test', 'test.xlsx', '', now(), max(id) FROM ingestion_run;
INSERT INTO portfolio_disclosure (scheme_id, as_of_date, revision, is_current, provider_code, file_id, sheet_name,
                                  holding_count, fingerprint, received_at, ingestion_run_id)
SELECT s.id, '2026-11-30', 1, TRUE, 'ALPHA_PORTFOLIOS', f.id, 'test', 4, 'test', now(), f.ingestion_run_id
FROM scheme s, disclosure_file f WHERE s.name = 'Alpha Large Cap Fund' AND f.sha256 = 'test';
INSERT INTO portfolio_holding (disclosure_id, position, source_row, name, isin, asset_class, weight, source_text)
SELECT d.id, v.position, v.position, v.name, v.isin, v.type, v.weight, 'test'
FROM portfolio_disclosure d, (VALUES
    (1, 'Demo Bank Limited', 'INE000X01014', 'EQUITY', 0.50),
    (2, 'Demo Software Limited', 'INE000X01022', 'EQUITY', 0.40),
    (3, 'Demo Unlisted Limited', 'INE000X01048', 'EQUITY', 0.05),
    (4, 'TREPS', NULL, 'CASH', 0.05)
) AS v (position, name, isin, type, weight)
WHERE d.fingerprint = 'test';
