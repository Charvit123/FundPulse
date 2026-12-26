package com.fundpulse.officialnav.persistence;

import com.fundpulse.officialnav.api.NavBatch;
import com.fundpulse.officialnav.domain.OfficialNav;
import com.fundpulse.officialnav.domain.ValidNav;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Uses SQL rather than JPA because writes are in bulk. */
@Repository
public class OfficialNavRepository {

    private static final int BATCH_SIZE = 500;

    /** The rows that the public may see: current values from sources with display rights, within a period. */
    private static final String SHOWN = """
            FROM official_nav
            WHERE scheme_plan_id = :plan AND is_current AND provider_code = ANY (:providers)
              AND nav_date BETWEEN COALESCE(:from::DATE, '-infinity') AND COALESCE(:to::DATE, 'infinity')
            """;

    private final JdbcTemplate template;
    private final JdbcClient jdbc;

    OfficialNavRepository(JdbcTemplate template, JdbcClient jdbc) {
        this.template = template;
        this.jdbc = jdbc;
    }

    /** Stored values for the plans and days in the list. The result can also have other days of the same plans. */
    public Map<DayKey, Current> current(Collection<ValidNav> navs) {
        Map<DayKey, Current> current = new HashMap<>();
        jdbc.sql("""
                        SELECT scheme_plan_id, nav_date, revision, nav FROM official_nav
                        WHERE is_current AND scheme_plan_id = ANY (:plans) AND nav_date = ANY (:dates::DATE[])
                        """)
                .param("plans", navs.stream().map(ValidNav::planId).distinct().toArray(Long[]::new))
                .param("dates", navs.stream().map(nav -> nav.navDate().toString()).distinct().toArray(String[]::new))
                .query(rs -> {
                    current.put(new DayKey(rs.getLong("scheme_plan_id"), rs.getObject("nav_date", LocalDate.class)),
                            new Current(rs.getInt("revision"), rs.getBigDecimal("nav")));
                });
        return current;
    }

    public void supersede(Collection<Revision> corrections) {
        template.batchUpdate("""
                UPDATE official_nav SET is_current = FALSE WHERE scheme_plan_id = ? AND nav_date = ? AND is_current
                """, corrections, BATCH_SIZE, (statement, correction) -> {
            statement.setLong(1, correction.nav().planId());
            statement.setObject(2, correction.nav().navDate());
        });
    }

    public void insert(Collection<Revision> revisions, NavBatch batch) {
        template.batchUpdate("""
                INSERT INTO official_nav (scheme_plan_id, nav_date, revision, nav, source_text, is_current,
                                          large_change, provider_code, source_published_at, received_at,
                                          ingestion_run_id)
                SELECT v.plan, v.day, ?, v.nav, ?, TRUE,
                       COALESCE((SELECT abs(v.nav - p.nav) > p.nav * 0.2 FROM official_nav p
                                 WHERE p.scheme_plan_id = v.plan AND p.is_current AND p.nav_date < v.day
                                 ORDER BY p.nav_date DESC LIMIT 1), FALSE),
                       ?, ?, ?, ?
                FROM (SELECT ?::BIGINT AS plan, ?::DATE AS day, ?::NUMERIC AS nav) v
                """, revisions, BATCH_SIZE, (statement, revision) -> {
            ValidNav nav = revision.nav();
            statement.setInt(1, revision.number());
            statement.setString(2, nav.sourceText());
            statement.setString(3, batch.providerCode());
            statement.setTimestamp(4, batch.publishedAt() == null ? null : Timestamp.from(batch.publishedAt()));
            statement.setTimestamp(5, Timestamp.from(batch.receivedAt()));
            statement.setLong(6, batch.ingestionRunId());
            statement.setLong(7, nav.planId());
            statement.setObject(8, nav.navDate());
            statement.setBigDecimal(9, nav.nav());
        });
    }

    public Optional<OfficialNav> latest(long planId, Collection<String> providers) {
        return history(planId, providers, null, null, 1, 0).stream().findFirst();
    }

    /**
     * Newest first.
     *
     * @param from first day, or null for no limit
     * @param to   last day, or null for no limit
     */
    public List<OfficialNav> history(
            long planId, Collection<String> providers, LocalDate from, LocalDate to, int limit, long offset) {
        return shown("SELECT source_text, nav_date, revision, provider_code, source_published_at, received_at " + SHOWN
                + "ORDER BY nav_date DESC LIMIT :limit OFFSET :offset", planId, providers, from, to)
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, row) -> map(rs))
                .list();
    }

    public long count(long planId, Collection<String> providers, LocalDate from, LocalDate to) {
        return shown("SELECT count(*) " + SHOWN, planId, providers, from, to).query(Long.class).single();
    }

    private JdbcClient.StatementSpec shown(
            String sql, long planId, Collection<String> providers, LocalDate from, LocalDate to) {
        return jdbc.sql(sql)
                .param("plan", planId)
                .param("providers", providers.toArray(String[]::new))
                .param("from", from)
                .param("to", to);
    }

    private static OfficialNav map(ResultSet rs) throws SQLException {
        Timestamp publishedAt = rs.getTimestamp("source_published_at");
        return new OfficialNav(
                rs.getString("source_text"),
                rs.getObject("nav_date", LocalDate.class),
                rs.getInt("revision"),
                rs.getString("provider_code"),
                publishedAt == null ? null : publishedAt.toInstant(),
                rs.getTimestamp("received_at").toInstant());
    }

    public record DayKey(long planId, LocalDate navDate) {
    }

    public record Current(int revision, BigDecimal nav) {
    }

    public record Revision(ValidNav nav, int number) {
    }
}
