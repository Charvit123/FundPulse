-- TEST FIXTURE, loaded after fund-master.sql. The source, companies and ISINs are invented. Never load it outside tests.
INSERT INTO data_provider (code, name, synthetic, can_store, can_display, can_derive)
VALUES ('ALPHA_PORTFOLIOS', 'Alpha portfolios (test)', TRUE, TRUE, TRUE, TRUE);
INSERT INTO disclosure_source (provider_code, amc_id, file_format)
SELECT 'ALPHA_PORTFOLIOS', id, 'MONTHLY_SPREADSHEET' FROM amc WHERE code = 'demo-alpha';

-- Stocks that other tests left behind must not make these look as if they were no longer listed.
UPDATE security SET listed_on = NULL;
INSERT INTO security (provider_code, provider_token, symbol, series, name, isin) VALUES
    ('SYNTHETIC', 'T1', 'DEMOBANK', 'EQ', 'Demo Bank', 'INE000X01014'),
    ('SYNTHETIC', 'T1B', 'DEMOBANK', 'BE', 'Demo Bank', 'INE000X01014'),
    ('SYNTHETIC', 'T2', 'DEMOTWICE', 'EQ', 'Demo Twice', 'INE000X01030'),
    ('SYNTHETIC', 'T3', 'DEMOOTHER', 'EQ', 'Demo Other', 'INE000X01030'),
    ('SYNTHETIC', 'T4', 'DEMOSOFT', 'EQ', 'Demo Software', NULL);
