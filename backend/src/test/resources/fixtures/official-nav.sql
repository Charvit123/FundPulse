-- TEST FIXTURE, loaded after fund-master.sql. Gives some invented plans codes in AMFI's form, and gives AMFI rights
-- that it has not granted. Never load it outside tests.
UPDATE scheme_plan SET scheme_code = replace(scheme_code, 'DEMO-', '900')
WHERE scheme_code IN ('DEMO-101', 'DEMO-102', 'DEMO-201', 'DEMO-202');
INSERT INTO scheme_plan (scheme_id, scheme_code, isin, provider_code, source_as_of)
SELECT scheme_id, '900103', 'INF000X01060', provider_code, source_as_of FROM scheme_plan WHERE scheme_code = '900101';

UPDATE data_provider
SET can_store = TRUE, can_display = TRUE, evidence_url = 'test', reviewed_by = 'test', reviewed_on = '2026-12-24'
WHERE code = 'AMFI';
