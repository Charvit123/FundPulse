package com.fundpulse;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Stores invented portfolios directly, for tests of what is calculated from them. */
final class TestPortfolios {

    private TestPortfolios() {
    }

    /** Adds a source for the second fund house of fund-master.sql. holdings.sql has one for the first. */
    static void coverBeta(JdbcClient jdbc) {
        jdbc.sql("""
                INSERT INTO data_provider (code, name, synthetic, can_store, can_display, can_derive)
                VALUES ('BETA_PORTFOLIOS', 'Beta portfolios (test)', TRUE, TRUE, TRUE, TRUE)
                """).update();
        jdbc.sql("INSERT INTO disclosure_source SELECT 'BETA_PORTFOLIOS', id, 'MONTHLY_SPREADSHEET' FROM amc "
                + "WHERE code = 'demo-beta'").update();
    }

    /**
     * Needs a row in ingestion_run.
     *
     * @param lines SQL rows with name, ISIN, kind of asset, industry and weight, and with a quantity in all or none
     */
    static void disclose(JdbcClient jdbc, String provider, String scheme, String day, String... lines) {
        String key = scheme + day;
        String columns = "name, isin, type, industry, weight"
                + (lines[0].chars().filter(character -> character == ',').count() == 5 ? ", quantity" : "");
        jdbc.sql("""
                        INSERT INTO disclosure_file (provider_code, sha256, file_name, content, received_at,
                                                     ingestion_run_id)
                        SELECT :provider, :key, 'test.xlsx', '', now(), max(id) FROM ingestion_run
                        """).param("provider", provider).param("key", key).update();
        jdbc.sql("""
                        INSERT INTO portfolio_disclosure (scheme_id, as_of_date, revision, is_current, provider_code,
                                                          file_id, sheet_name, holding_count, fingerprint, received_at,
                                                          ingestion_run_id)
                        SELECT s.id, :day::DATE, 1, TRUE, :provider, f.id, 'test', :count, :key, now(),
                               f.ingestion_run_id
                        FROM scheme s, disclosure_file f WHERE s.name = :scheme AND f.sha256 = :key
                        """)
                .param("day", day).param("provider", provider).param("count", lines.length).param("key", key)
                .param("scheme", scheme).update();
        jdbc.sql("""
                        INSERT INTO portfolio_holding (disclosure_id, position, source_row, name, isin, asset_class,
                                                       industry, weight, quantity, source_text)
                        SELECT d.id, row_number() OVER (), 1, v.name, v.isin, v.type, v.industry, v.weight, %s, 'test'
                        FROM portfolio_disclosure d, (VALUES %s) AS v (%s)
                        WHERE d.fingerprint = :key
                        """.formatted(columns.endsWith("quantity") ? "v.quantity" : "NULL::NUMERIC",
                        String.join(", ", lines), columns)).param("key", key).update();
    }
}
