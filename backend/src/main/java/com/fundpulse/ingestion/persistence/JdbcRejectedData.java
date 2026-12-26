package com.fundpulse.ingestion.persistence;

import com.fundpulse.ingestion.api.RejectedData;
import java.time.LocalDate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
class JdbcRejectedData implements RejectedData {

    private static final String PRICES = """
            SELECT provider_code, record_key, reason, NULL::TEXT AS effect, NULL::TEXT AS source_text, trade_date,
                   first_seen_at, last_seen_at, ingestion_run_id, NULL::BIGINT AS file_id, NULL::TEXT AS file_name
            FROM rejected_price ORDER BY last_seen_at DESC, provider_code, record_key, reason
            """;
    private static final String NAVS = """
            SELECT provider_code, record_key, reason, NULL::TEXT AS effect, source_line AS source_text,
                   NULL::DATE AS trade_date, first_seen_at, last_seen_at, ingestion_run_id, NULL::BIGINT AS file_id,
                   NULL::TEXT AS file_name
            FROM rejected_nav ORDER BY last_seen_at DESC, provider_code, record_key, reason
            """;
    private static final String PORTFOLIOS = """
            SELECT f.provider_code, concat_ws(', row ', i.sheet_name, i.source_row) AS record_key, i.reason, i.effect,
                   i.source_text, NULL::DATE AS trade_date, r.started_at AS first_seen_at, r.started_at AS last_seen_at,
                   i.ingestion_run_id, f.id AS file_id, f.file_name
            FROM disclosure_issue i
            JOIN disclosure_file f ON f.id = i.file_id
            JOIN ingestion_run r ON r.id = i.ingestion_run_id
            ORDER BY i.ingestion_run_id DESC, i.id
            """;

    private final JdbcClient jdbc;

    JdbcRejectedData(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page list(Kind kind, int page, int size) {
        String select = switch (kind) {
            case STOCK_PRICES -> PRICES;
            case OFFICIAL_NAV -> NAVS;
            case PORTFOLIO_DISCLOSURE -> PORTFOLIOS;
        };
        String table = switch (kind) {
            case STOCK_PRICES -> "rejected_price";
            case OFFICIAL_NAV -> "rejected_nav";
            case PORTFOLIO_DISCLOSURE -> "disclosure_issue";
        };
        return new Page(jdbc.sql(select + "LIMIT :size OFFSET :offset")
                .param("size", size)
                .param("offset", (long) page * size)
                .query((rs, row) -> new Entry(rs.getString("provider_code"), rs.getString("record_key"),
                        rs.getString("reason"), rs.getString("effect"), rs.getString("source_text"),
                        rs.getObject("trade_date", LocalDate.class), rs.getTimestamp("first_seen_at").toInstant(),
                        rs.getTimestamp("last_seen_at").toInstant(), rs.getLong("ingestion_run_id"),
                        rs.getObject("file_id", Long.class), rs.getString("file_name")))
                .list(),
                jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single());
    }
}
