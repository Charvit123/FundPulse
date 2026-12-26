package com.fundpulse.inav.persistence;

import com.fundpulse.inav.api.FinishedEstimates.FinishedEstimate;
import com.fundpulse.inav.domain.Estimate;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads what is final about a day, and stores the estimates from official closes. */
@Repository
public class FinishedEstimateRepository {

    private final JdbcClient jdbc;

    FinishedEstimateRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Map<Long, LocalDate> firstDays(Collection<Long> schemeIds, String method) {
        Map<Long, LocalDate> days = new HashMap<>();
        jdbc.sql("""
                        SELECT s.id, least(
                            (SELECT min(trade_date) FROM portfolio_estimate
                             WHERE scheme_id = s.id AND method_version = :method),
                            (SELECT min(trade_date) FROM closing_estimate
                             WHERE scheme_id = s.id AND method_version = :method)) AS first_day
                        FROM unnest(:schemes::BIGINT[]) AS s(id)
                        """)
                .param("method", method)
                .param("schemes", schemeIds.toArray(Long[]::new))
                .query(rs -> {
                    LocalDate day = rs.getObject("first_day", LocalDate.class);
                    if (day != null) {
                        days.put(rs.getLong("id"), day);
                    }
                });
        return days;
    }

    public Map<Long, FinishedEstimate> lastIntraday(Collection<Long> schemeIds, String method, LocalDate day) {
        return read("portfolio_estimate", schemeIds, method, day);
    }

    public Map<Long, FinishedEstimate> fromOfficialCloses(Collection<Long> schemeIds, String method, LocalDate day) {
        return read("closing_estimate", schemeIds, method, day);
    }

    /** The end of the day decides, never how well an estimate fits. */
    private Map<Long, FinishedEstimate> read(
            String table, Collection<Long> schemeIds, String method, LocalDate day) {
        return jdbc.sql("""
                        SELECT DISTINCT ON (e.scheme_id) e.scheme_id, e.valuation_time, e.base_nav_date, e.status,
                               e.withheld_reason, e.movement, e.coverage, e.weight_basis, e.priced_holdings,
                               e.unpriced_holdings, e.price_provider_code, d.provider_code, d.as_of_date
                        FROM %s e LEFT JOIN portfolio_disclosure d ON d.id = e.disclosure_id
                        WHERE e.scheme_id = ANY (:schemes) AND e.method_version = :method AND e.trade_date = :day
                        ORDER BY e.scheme_id, e.valuation_time DESC
                        """.formatted(table))
                .param("schemes", schemeIds.toArray(Long[]::new))
                .param("method", method)
                .param("day", day)
                .query((rs, row) -> map(rs))
                .list().stream().collect(Collectors.toMap(FinishedEstimate::schemeId, Function.identity()));
    }

    public Set<Long> schemesWithClosing(String method, LocalDate day) {
        return jdbc.sql("SELECT scheme_id FROM closing_estimate WHERE method_version = :method AND trade_date = :day")
                .param("method", method)
                .param("day", day)
                .query(Long.class)
                .set();
    }

    /** The first estimate of a day stays, so repeating a run changes nothing. */
    public void saveClosing(long schemeId, ClosedDay day, Estimate estimate) {
        jdbc.sql("""
                        INSERT INTO closing_estimate (
                            scheme_id, method_version, trade_date, valuation_time, calculated_at, base_nav_date,
                            price_provider_code, status, withheld_reason, movement, coverage, weight_basis,
                            disclosure_id, priced_holdings, unpriced_holdings)
                        VALUES (:scheme, :method, :tradeDate, :valuation, :calculatedAt, :baseNavDate, :provider,
                                :status, :reason, :movement, :coverage, :basis, :disclosure, :priced, :unpriced)
                        ON CONFLICT (scheme_id, method_version, trade_date) DO NOTHING
                        """)
                .param("scheme", schemeId)
                .param("method", day.method())
                .param("tradeDate", day.tradeDate())
                .param("valuation", Timestamp.from(day.valuationTime()))
                .param("calculatedAt", Timestamp.from(day.calculatedAt()))
                .param("baseNavDate", day.baseNavDate())
                .param("provider", day.priceProvider())
                .param("status", estimate.status().name())
                .param("reason", estimate.reason() == null ? null : estimate.reason().name())
                .param("movement", estimate.movement())
                .param("coverage", estimate.coverage())
                .param("basis", estimate.weightBasis() == null ? null : estimate.weightBasis().name())
                .param("disclosure", estimate.disclosureId())
                .param("priced", estimate.priced())
                .param("unpriced", estimate.unpriced())
                .update();
    }

    /** What the estimates of one finished session share. */
    public record ClosedDay(String method, LocalDate tradeDate, Instant valuationTime, Instant calculatedAt,
            LocalDate baseNavDate, String priceProvider) {
    }

    private static FinishedEstimate map(ResultSet rs) throws SQLException {
        return new FinishedEstimate(rs.getLong("scheme_id"), rs.getTimestamp("valuation_time").toInstant(),
                rs.getObject("base_nav_date", LocalDate.class), rs.getString("withheld_reason"),
                rs.getBigDecimal("movement"), "COMPLETE".equals(rs.getString("status")),
                rs.getBigDecimal("coverage"), rs.getString("weight_basis"),
                rs.getObject("as_of_date", LocalDate.class), rs.getInt("priced_holdings"),
                rs.getInt("unpriced_holdings"), rs.getString("price_provider_code"), rs.getString("provider_code"));
    }
}
