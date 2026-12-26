-- TEST FIXTURE. Every fund house, fund, code and ISIN here is invented. Never load it outside tests.
INSERT INTO data_provider (code, name, synthetic, can_store, can_display)
VALUES ('TEST_FUNDS', 'Test fixture', TRUE, TRUE, TRUE);

INSERT INTO amc (code, name, website_url, provider_code, source_as_of) VALUES
    ('demo-alpha', 'Demo Alpha Mutual Fund', 'https://alpha.example', 'TEST_FUNDS', '2026-12-24'),
    ('demo-beta', 'demo Beta Mutual Fund', NULL, 'TEST_FUNDS', '2026-12-24'),
    ('hidden', 'Hidden Mutual Fund', NULL, 'AMFI', '2026-12-24');

INSERT INTO fund_category (code, group_name, name, valid_from, valid_to, provider_code, source_as_of) VALUES
    ('equity-large-cap', 'Equity Scheme', 'Large Cap Fund', NULL, NULL, 'TEST_FUNDS', '2026-12-24'),
    ('debt-liquid', 'Debt Scheme', 'Liquid Fund', NULL, NULL, 'TEST_FUNDS', '2026-12-24'),
    ('growth', NULL, 'Growth', NULL, '2026-06-30', 'TEST_FUNDS', '2026-12-24'),
    ('hidden', 'Equity Scheme', 'Hidden Fund', NULL, NULL, 'AMFI', '2026-12-24');

INSERT INTO benchmark (name, provider_code, source_as_of) VALUES
    ('Demo 100 TRI', 'TEST_FUNDS', '2026-12-24'),
    ('Hidden TRI', 'AMFI', '2026-12-24');

INSERT INTO scheme (amc_id, category_id, benchmark_id, name, structure, status, status_as_of, launch_date,
                    provider_code, source_as_of)
SELECT a.id, c.id, b.id, v.name, v.structure, v.status, v.status_as_of::date, v.launch_date::date, v.provider,
       '2026-12-24'
FROM (VALUES
    ('demo-alpha', 'equity-large-cap', 'Demo 100 TRI', 'Alpha Large Cap Fund', 'OPEN_ENDED', 'ACTIVE', '2026-12-24',
     '2013-01-01', 'TEST_FUNDS'),
    ('demo-alpha', 'debt-liquid', 'Hidden TRI', 'Alpha Liquid Fund', 'OPEN_ENDED', NULL, NULL, NULL, 'TEST_FUNDS'),
    ('demo-alpha', NULL, NULL, 'Alpha 100% Series_1', 'CLOSE_ENDED', 'MERGED', '2026-03-31', NULL, 'TEST_FUNDS'),
    ('demo-beta', 'equity-large-cap', NULL, 'beta Small & Mid Fund', 'OPEN_ENDED', 'ACTIVE', '2026-12-24', NULL,
     'TEST_FUNDS'),
    ('demo-beta', 'hidden', NULL, 'Beta Hidden Category Fund', NULL, NULL, NULL, NULL, 'TEST_FUNDS'),
    ('demo-beta', NULL, NULL, 'Beta Hidden Plan Fund', NULL, NULL, NULL, NULL, 'TEST_FUNDS'),
    ('demo-beta', NULL, NULL, 'Beta Hidden Scheme Fund', NULL, NULL, NULL, NULL, 'AMFI'),
    ('hidden', NULL, NULL, 'Hidden AMC Fund', NULL, NULL, NULL, NULL, 'TEST_FUNDS')
) AS v (amc, category, benchmark, name, structure, status, status_as_of, launch_date, provider)
JOIN amc a ON a.code = v.amc
LEFT JOIN fund_category c ON c.code = v.category
LEFT JOIN benchmark b ON b.name = v.benchmark;

UPDATE scheme SET merged_into_scheme_id = (SELECT id FROM scheme WHERE name = 'Alpha Large Cap Fund')
WHERE name = 'Alpha 100% Series_1';

INSERT INTO scheme_plan (scheme_id, scheme_code, isin, isin_reinvestment, plan_type, option_type, source_plan,
                         source_option, provider_code, source_as_of)
SELECT s.id, v.code, v.isin, v.isin_reinvestment, v.plan, v.option, v.source_plan, v.source_option, v.provider,
       '2026-12-24'
FROM (VALUES
    ('Alpha Large Cap Fund', 'DEMO-101', 'INF000X01011', NULL, 'DIRECT', 'GROWTH', 'Direct Plan', 'Growth Option',
     'TEST_FUNDS'),
    ('Alpha Large Cap Fund', 'DEMO-102', 'INF000X01029', 'INF000X01037', 'REGULAR', 'IDCW', 'Regular Plan',
     'IDCW Option', 'TEST_FUNDS'),
    ('Alpha Large Cap Fund', 'DEMO-199', NULL, NULL, 'REGULAR', 'GROWTH', NULL, NULL, 'AMFI'),
    -- The same plan and option twice, and a plan with only a reinvestment ISIN. Both occur in AMFI's file.
    ('Alpha Liquid Fund', 'DEMO-201', NULL, 'INF000X01045', 'DIRECT', 'IDCW', 'Direct Plan', 'Daily IDCW',
     'TEST_FUNDS'),
    ('Alpha Liquid Fund', 'DEMO-202', 'INF000X01052', NULL, 'DIRECT', 'IDCW', 'Direct Plan', 'Monthly IDCW',
     'TEST_FUNDS'),
    ('Alpha 100% Series_1', 'DEMO-301', NULL, NULL, NULL, NULL, NULL, NULL, 'TEST_FUNDS'),
    ('beta Small & Mid Fund', 'DEMO-401', NULL, NULL, 'DIRECT', 'GROWTH', 'Direct Plan', 'Growth', 'TEST_FUNDS'),
    ('Beta Hidden Category Fund', 'DEMO-501', NULL, NULL, 'DIRECT', 'GROWTH', NULL, NULL, 'TEST_FUNDS'),
    ('Beta Hidden Plan Fund', 'DEMO-502', NULL, NULL, 'DIRECT', 'GROWTH', NULL, NULL, 'AMFI'),
    ('Beta Hidden Scheme Fund', 'DEMO-503', NULL, NULL, 'DIRECT', 'GROWTH', NULL, NULL, 'TEST_FUNDS'),
    ('Hidden AMC Fund', 'DEMO-504', NULL, NULL, 'DIRECT', 'GROWTH', NULL, NULL, 'TEST_FUNDS')
) AS v (scheme, code, isin, isin_reinvestment, plan, option, source_plan, source_option, provider)
JOIN scheme s ON s.name = v.scheme;
