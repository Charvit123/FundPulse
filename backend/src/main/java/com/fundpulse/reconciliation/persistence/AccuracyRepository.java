package com.fundpulse.reconciliation.persistence;

import com.fundpulse.inav.api.FinishedEstimates.FinishedEstimate;
import com.fundpulse.reconciliation.domain.AccuracyResult;
import com.fundpulse.reconciliation.domain.AccuracyResult.Nav;
import com.fundpulse.reconciliation.domain.EstimateBasis;
import com.fundpulse.reconciliation.domain.Exclusion;
import com.fundpulse.reconciliation.domain.NavComparison;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Uses SQL rather than JPA because writes are in bulk. Only results of the current accuracy method are read. */
@Repository
public class AccuracyRepository {

    private static final int BATCH_SIZE = 500;

    private final JdbcTemplate template;
    private final JdbcClient jdbc;

    AccuracyRepository(JdbcTemplate template, JdbcClient jdbc) {
        this.template = template;
        this.jdbc = jdbc;
    }

    /**
     * Current results of the plans, oldest first.
     *
     * @param onePerFund only the results of the plan that stands for its fund
     */
    public List<AccuracyResult> current(Collection<Long> planIds, String method, EstimateBasis basis, LocalDate from,
            LocalDate to, boolean onePerFund) {
        return jdbc.sql("""
                        SELECT * FROM accuracy_result
                        WHERE is_current AND scheme_plan_id = ANY (:plans) AND method_version = :method
                          AND accuracy_version = :accuracy AND estimate_basis = :basis
                          AND trade_date BETWEEN :from AND :to AND (represents_fund OR NOT :onePerFund)
                        ORDER BY trade_date, scheme_plan_id
                        """)
                .param("plans", planIds.toArray(Long[]::new))
                .param("method", method)
                .param("accuracy", NavComparison.VERSION)
                .param("basis", basis.name())
                .param("from", from)
                .param("to", to)
                .param("onePerFund", onePerFund)
                .query((rs, row) -> map(rs))
                .list();
    }

    /** Versions of the estimate method that have any result. */
    public Set<String> methods() {
        return jdbc.sql("SELECT DISTINCT method_version FROM accuracy_result WHERE is_current")
                .query(String.class)
                .set();
    }

    /** Stores results as new revisions. What they replace stays in the table and is no longer current. */
    @Transactional
    public void save(Collection<AccuracyResult> results, long runId, Instant now) {
        template.batchUpdate("""
                UPDATE accuracy_result SET is_current = FALSE
                WHERE is_current AND scheme_plan_id = ? AND trade_date = ? AND estimate_basis = ? AND method_version = ?
                  AND accuracy_version = ?
                """, results, BATCH_SIZE, (statement, result) -> {
            statement.setLong(1, result.planId());
            statement.setObject(2, result.day());
            statement.setString(3, result.basis().name());
            statement.setString(4, result.method());
            statement.setString(5, NavComparison.VERSION);
        });
        template.batchUpdate("""
                INSERT INTO accuracy_result (
                    scheme_plan_id, trade_date, estimate_basis, method_version, accuracy_version, represents_fund,
                    reconciled_at, reconciliation_run_id, exclusion_reason, base_nav_date, base_nav,
                    base_provider_code, official_nav, official_provider_code, indicative_nav, official_change,
                    signed_error, percentage_error, no_change_error, valuation_time, estimate_status, withheld_reason,
                    movement, coverage, weight_basis, disclosed_on, priced_holdings, unpriced_holdings,
                    price_provider_code, disclosure_provider_code, is_current, revision)
                SELECT v.*, TRUE, 1 + coalesce((
                    SELECT max(r.revision) FROM accuracy_result r
                    WHERE r.scheme_plan_id = v.plan AND r.trade_date = v.day AND r.estimate_basis = v.basis
                      AND r.method_version = v.method AND r.accuracy_version = v.accuracy), 0)
                FROM (SELECT ?::BIGINT AS plan, ?::DATE AS day, ?::TEXT AS basis, ?::TEXT AS method, ?::TEXT AS accuracy,
                             ?::BOOLEAN, ?::TIMESTAMPTZ, ?::BIGINT, ?::TEXT, ?::DATE, ?::NUMERIC, ?::TEXT, ?::NUMERIC,
                             ?::TEXT, ?::NUMERIC, ?::NUMERIC, ?::NUMERIC, ?::NUMERIC, ?::NUMERIC, ?::TIMESTAMPTZ,
                             ?::TEXT, ?::TEXT, ?::NUMERIC, ?::NUMERIC, ?::TEXT, ?::DATE, ?::INTEGER, ?::INTEGER, ?::TEXT,
                             ?::TEXT) AS v
                """, results, BATCH_SIZE, (statement, result) -> {
            Nav base = result.base();
            Nav official = result.official();
            NavComparison comparison = result.comparison();
            FinishedEstimate estimate = result.estimate();
            Object[] values = {
                    result.planId(), result.day(), result.basis().name(), result.method(), NavComparison.VERSION,
                    result.representsFund(), Timestamp.from(now), runId,
                    result.exclusion() == null ? null : result.exclusion().name(), result.baseNavDate(),
                    base == null ? null : base.value(), base == null ? null : base.provider(),
                    official == null ? null : official.value(), official == null ? null : official.provider(),
                    comparison == null ? null : comparison.indicativeNav(),
                    comparison == null ? null : comparison.officialChange(),
                    comparison == null ? null : comparison.signedError(),
                    comparison == null ? null : comparison.percentageError(),
                    comparison == null ? null : comparison.noChangeError(),
                    estimate == null ? null : Timestamp.from(estimate.valuationTime()),
                    estimate == null ? null : status(estimate),
                    estimate == null ? null : estimate.withheldReason(),
                    estimate == null ? null : estimate.movement(), estimate == null ? null : estimate.coverage(),
                    estimate == null ? null : estimate.weightBasis(), estimate == null ? null : estimate.disclosedOn(),
                    estimate == null ? null : estimate.pricedHoldings(),
                    estimate == null ? null : estimate.unpricedHoldings(),
                    estimate == null ? null : estimate.priceProvider(),
                    estimate == null ? null : estimate.disclosureProvider()};
            for (int i = 0; i < values.length; i++) {
                if (values[i] == null) {
                    // The casts in the statement give the real type.
                    statement.setNull(i + 1, Types.VARCHAR);
                } else {
                    statement.setObject(i + 1, values[i]);
                }
            }
        });
    }

    private static String status(FinishedEstimate estimate) {
        return estimate.movement() == null ? "WITHHELD" : estimate.complete() ? "COMPLETE" : "PARTIAL";
    }

    private static AccuracyResult map(ResultSet rs) throws SQLException {
        long planId = rs.getLong("scheme_plan_id");
        String exclusion = rs.getString("exclusion_reason");
        Timestamp valuation = rs.getTimestamp("valuation_time");
        FinishedEstimate estimate = valuation == null ? null : new FinishedEstimate(
                // The fund is not stored here, because its plan identifies it.
                0, valuation.toInstant(), rs.getObject("base_nav_date", LocalDate.class),
                rs.getString("withheld_reason"), rs.getBigDecimal("movement"),
                "COMPLETE".equals(rs.getString("estimate_status")), rs.getBigDecimal("coverage"),
                rs.getString("weight_basis"), rs.getObject("disclosed_on", LocalDate.class),
                rs.getInt("priced_holdings"), rs.getInt("unpriced_holdings"), rs.getString("price_provider_code"),
                rs.getString("disclosure_provider_code"));
        return new AccuracyResult(planId, rs.getObject("trade_date", LocalDate.class),
                EstimateBasis.valueOf(rs.getString("estimate_basis")), rs.getString("method_version"),
                rs.getBoolean("represents_fund"), exclusion == null ? null : Exclusion.valueOf(exclusion), estimate,
                rs.getObject("base_nav_date", LocalDate.class), nav(rs, "base_nav", "base_provider_code"),
                nav(rs, "official_nav", "official_provider_code"),
                exclusion != null ? null : new NavComparison(rs.getBigDecimal("indicative_nav"),
                        rs.getBigDecimal("official_change"), rs.getBigDecimal("signed_error"),
                        rs.getBigDecimal("percentage_error"), rs.getBigDecimal("no_change_error")));
    }

    private static Nav nav(ResultSet rs, String value, String provider) throws SQLException {
        BigDecimal nav = rs.getBigDecimal(value);
        return nav == null ? null : new Nav(nav, rs.getString(provider));
    }
}
