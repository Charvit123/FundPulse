package com.fundpulse.inav.persistence;

import com.fundpulse.inav.api.MarketEstimates.MedianPoint;
import com.fundpulse.inav.domain.Estimate;
import com.fundpulse.inav.domain.Estimate.EstimatedHolding;
import com.fundpulse.inav.domain.Estimate.WeightBasis;
import com.fundpulse.inav.domain.HoldingProblem;
import com.fundpulse.inav.domain.SectorMovements;
import com.fundpulse.inav.domain.StoredEstimate;
import com.fundpulse.inav.domain.WithheldReason;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Uses SQL rather than JPA because writes are in bulk. */
@Repository
public class EstimateRepository {

    private static final int BATCH_SIZE = 500;

    private static final String SELECT = """
            SELECT e.*, d.provider_code AS disclosure_provider, d.as_of_date AS disclosed_on
            FROM portfolio_estimate e LEFT JOIN portfolio_disclosure d ON d.id = e.disclosure_id
            """;

    private final JdbcTemplate template;
    private final JdbcClient jdbc;

    EstimateRepository(JdbcTemplate template, JdbcClient jdbc) {
        this.template = template;
        this.jdbc = jdbc;
    }

    /** Codes of the categories that a reviewer has approved for the method. */
    public Set<String> supportedCategories(String method) {
        return jdbc.sql("SELECT category_code FROM estimate_category WHERE method_version = :method")
                .param("method", method)
                .query(String.class)
                .set();
    }

    /** Whether estimates from real data may be shown. */
    public boolean isReleased(String method, LocalDate today) {
        return jdbc.sql("SELECT released_on <= :today FROM estimate_method WHERE version = :method")
                .param("today", today)
                .param("method", method)
                .query((rs, row) -> rs.getBoolean(1))
                .single();
    }

    public Set<Long> schemesAt(String method, Instant valuation) {
        return jdbc.sql("""
                        SELECT scheme_id FROM portfolio_estimate
                        WHERE method_version = :method AND valuation_time = :valuation
                        """)
                .param("method", method)
                .param("valuation", Timestamp.from(valuation))
                .query(Long.class)
                .set();
    }

    /** Stores the estimate and thins out the holdings of the scheme's earlier ones of the same day. */
    @Transactional
    public void save(long schemeId, Moment moment, Estimate estimate) {
        Optional<Long> id = jdbc.sql("""
                        INSERT INTO portfolio_estimate (
                            scheme_id, method_version, trade_date, valuation_time, calculated_at, base_nav_date,
                            price_provider_code, status, withheld_reason, movement, priced_movement, coverage,
                            equity_weight, cash_weight, other_weight, weight_basis, disclosure_id, oldest_price_at,
                            newest_price_at, priced_holdings, unpriced_holdings, estimate_run_id)
                        VALUES (:scheme, :method, :tradeDate, :valuation, :calculatedAt, :baseNavDate, :provider, :status,
                                :reason, :movement, :pricedMovement, :coverage, :equity, :cash, :other, :basis,
                                :disclosure, :oldest, :newest, :priced, :unpriced, :run)
                        ON CONFLICT (scheme_id, method_version, valuation_time) DO NOTHING
                        RETURNING id
                        """)
                .param("scheme", schemeId)
                .param("method", moment.method())
                .param("tradeDate", moment.tradeDate())
                .param("valuation", Timestamp.from(moment.valuationTime()))
                .param("calculatedAt", Timestamp.from(moment.calculatedAt()))
                .param("baseNavDate", moment.baseNavDate())
                .param("provider", moment.priceProvider())
                .param("status", estimate.status().name())
                .param("reason", name(estimate.reason()))
                .param("movement", estimate.movement())
                .param("pricedMovement", estimate.pricedMovement())
                .param("coverage", estimate.coverage())
                .param("equity", estimate.equityWeight())
                .param("cash", estimate.cashWeight())
                .param("other", estimate.otherWeight())
                .param("basis", name(estimate.weightBasis()))
                .param("disclosure", estimate.disclosureId())
                .param("oldest", timestamp(estimate.oldestPriceAt()))
                .param("newest", timestamp(estimate.newestPriceAt()))
                .param("priced", estimate.priced())
                .param("unpriced", estimate.unpriced())
                .param("run", moment.runId())
                .query(Long.class)
                .optional();
        if (id.isEmpty()) {
            return;
        }
        insertHoldings(id.get(), estimate.holdings());
        jdbc.sql("""
                        DELETE FROM estimate_holding h USING portfolio_estimate e
                        WHERE h.estimate_id = e.id AND e.scheme_id = :scheme AND e.method_version = :method
                          AND e.trade_date = :tradeDate AND e.valuation_time < :valuation
                          AND (h.problem IS NULL OR e.status = 'WITHHELD')
                        """)
                .param("scheme", schemeId)
                .param("method", moment.method())
                .param("tradeDate", moment.tradeDate())
                .param("valuation", Timestamp.from(moment.valuationTime()))
                .update();
    }

    private void insertHoldings(long estimateId, List<EstimatedHolding> holdings) {
        AtomicInteger position = new AtomicInteger();
        template.batchUpdate("""
                INSERT INTO estimate_holding (estimate_id, position, name, isin, symbol, industry, disclosed_weight,
                                              weight, price, price_at, previous_close, stock_return, contribution, problem)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, holdings, BATCH_SIZE, (statement, holding) -> {
            statement.setLong(1, estimateId);
            statement.setInt(2, position.incrementAndGet());
            statement.setString(3, holding.name());
            statement.setString(4, holding.isin());
            statement.setString(5, holding.symbol());
            statement.setString(6, holding.industry());
            statement.setBigDecimal(7, holding.disclosed());
            statement.setBigDecimal(8, holding.weight());
            statement.setBigDecimal(9, holding.price());
            statement.setTimestamp(10, timestamp(holding.priceAt()));
            statement.setBigDecimal(11, holding.previousClose());
            statement.setBigDecimal(12, holding.stockReturn());
            statement.setBigDecimal(13, holding.contribution());
            statement.setString(14, name(holding.problem()));
        });
    }

    /** The newest estimate of each scheme, also when it was withheld. */
    public Map<Long, StoredEstimate> latest(Collection<Long> schemeIds, String method) {
        return jdbc.sql("SELECT l.* FROM unnest(:schemes::BIGINT[]) AS s(id) CROSS JOIN LATERAL (" + SELECT + """
                        WHERE e.scheme_id = s.id AND e.method_version = :method
                        ORDER BY e.valuation_time DESC LIMIT 1) l
                        """)
                .param("schemes", schemeIds.toArray(Long[]::new))
                .param("method", method)
                .query((rs, row) -> estimate(rs))
                .list().stream().collect(Collectors.toMap(StoredEstimate::schemeId, Function.identity()));
    }

    /** The newest price time with estimates and how good they are, whatever their sources. */
    public Quality newestQuality(String method) {
        Instant newest = jdbc.sql("""
                        SELECT valuation_time FROM estimate_run
                        WHERE method_version = :method AND status IN ('SUCCEEDED', 'PARTIAL') AND shown + withheld > 0
                        ORDER BY valuation_time DESC LIMIT 1
                        """)
                .param("method", method)
                .query(Timestamp.class)
                .optional().map(Timestamp::toInstant).orElse(null);
        if (newest == null) {
            return new Quality(null, null, 0, Map.of(), null, null);
        }
        Map<String, Long> withheld = new TreeMap<>();
        jdbc.sql("""
                        SELECT withheld_reason, count(*) AS funds FROM portfolio_estimate
                        WHERE method_version = :method AND valuation_time = :valuation AND status = 'WITHHELD'
                        GROUP BY withheld_reason
                        """)
                .param("method", method)
                .param("valuation", Timestamp.from(newest))
                .query(rs -> {
                    withheld.put(rs.getString("withheld_reason"), rs.getLong("funds"));
                });
        return jdbc.sql("""
                        SELECT max(calculated_at) AS calculated_at, count(movement) AS shown,
                               min(coverage) FILTER (WHERE movement IS NOT NULL) AS lowest,
                               percentile_disc(0.5) WITHIN GROUP (ORDER BY coverage)
                                   FILTER (WHERE movement IS NOT NULL) AS median
                        FROM portfolio_estimate WHERE method_version = :method AND valuation_time = :valuation
                        """)
                .param("method", method)
                .param("valuation", Timestamp.from(newest))
                .query((rs, row) -> new Quality(newest, instant(rs, "calculated_at"), rs.getLong("shown"), withheld,
                        rs.getBigDecimal("lowest"), rs.getBigDecimal("median")))
                .single();
    }

    /** The estimates of one moment, also those that were withheld. */
    public List<StoredEstimate> at(Collection<Long> schemeIds, String method, Instant valuation) {
        return jdbc.sql(SELECT + """
                        WHERE e.scheme_id = ANY (:schemes) AND e.method_version = :method
                          AND e.valuation_time = :valuation
                        """)
                .param("schemes", schemeIds.toArray(Long[]::new))
                .param("method", method)
                .param("valuation", Timestamp.from(valuation))
                .query((rs, row) -> estimate(rs))
                .list();
    }

    /** The median movement at each time of a day, oldest first. Times at which everything was withheld are left out. */
    public List<MedianPoint> mediansOfDay(
            Collection<Long> schemeIds, String method, LocalDate day, Instant until, Shown shown) {
        // Not percentile_cont, which would calculate with binary numbers.
        return ofDay("""
                        SELECT valuation_time, funds, (sorted[(funds + 1) / 2] + sorted[funds / 2 + 1]) / 2 AS median
                        FROM (SELECT e.valuation_time, count(*)::INTEGER AS funds,
                                     array_agg(e.movement ORDER BY e.movement) AS sorted
                        """, """
                              GROUP BY e.valuation_time) AS times
                        ORDER BY valuation_time
                        """, schemeIds, method, day, until, shown)
                .query((rs, row) -> new MedianPoint(instant(rs, "valuation_time"), rs.getBigDecimal("median"),
                        rs.getInt("funds")))
                .list();
    }

    /** Movements by scheme and time. Withheld ones are left out. */
    public Map<Long, Map<Instant, BigDecimal>> courses(
            Collection<Long> schemeIds, String method, LocalDate day, Instant until, Shown shown) {
        Map<Long, Map<Instant, BigDecimal>> courses = new HashMap<>();
        ofDay("SELECT e.scheme_id, e.valuation_time, e.movement ", "", schemeIds, method, day, until, shown)
                .query(rs -> {
                    courses.computeIfAbsent(rs.getLong("scheme_id"), scheme -> new HashMap<>())
                            .put(instant(rs, "valuation_time"), rs.getBigDecimal("movement"));
                });
        return courses;
    }

    private JdbcClient.StatementSpec ofDay(String select, String end, Collection<Long> schemeIds, String method,
            LocalDate day, Instant until, Shown shown) {
        return jdbc.sql(select + """
                        FROM portfolio_estimate e JOIN portfolio_disclosure d ON d.id = e.disclosure_id
                        WHERE e.method_version = :method AND e.trade_date = :day AND e.valuation_time <= :until
                          AND e.scheme_id = ANY (:schemes) AND e.movement IS NOT NULL
                          AND e.price_provider_code = ANY (:usable) AND d.provider_code = ANY (:usable)
                          AND (:released OR e.price_provider_code = ANY (:synthetic)
                               OR d.provider_code = ANY (:synthetic))
                        """ + end)
                .param("method", method)
                .param("day", day)
                .param("until", Timestamp.from(until))
                .param("schemes", schemeIds.toArray(Long[]::new))
                .param("usable", shown.usable().toArray(String[]::new))
                .param("synthetic", shown.synthetic().toArray(String[]::new))
                .param("released", shown.released());
    }

    /** The shares behind estimates, added up by the industry name in the portfolio. */
    public List<SectorMovements.Part> sectorParts(Collection<Long> estimateIds) {
        return jdbc.sql("""
                        SELECT estimate_id, industry, coalesce(sum(weight), 0) AS weight,
                               coalesce(sum(weight) FILTER (WHERE problem IS NULL), 0) AS priced_weight,
                               coalesce(sum(contribution), 0) AS contribution
                        FROM estimate_holding WHERE estimate_id = ANY (:ids) GROUP BY estimate_id, industry
                        """)
                .param("ids", estimateIds.toArray(Long[]::new))
                .query((rs, row) -> new SectorMovements.Part(rs.getLong("estimate_id"), rs.getString("industry"),
                        rs.getBigDecimal("weight"), rs.getBigDecimal("priced_weight"),
                        rs.getBigDecimal("contribution")))
                .list();
    }

    /** Every estimate of a scheme's day, oldest first. */
    public List<StoredEstimate> ofDay(long schemeId, String method, LocalDate tradeDate) {
        return jdbc.sql(SELECT + """
                        WHERE e.scheme_id = :scheme AND e.method_version = :method AND e.trade_date = :day
                        ORDER BY e.valuation_time
                        """)
                .param("scheme", schemeId)
                .param("method", method)
                .param("day", tradeDate)
                .query((rs, row) -> estimate(rs))
                .list();
    }

    /** In the order of the portfolio. */
    public List<EstimatedHolding> holdings(long estimateId) {
        return jdbc.sql("SELECT * FROM estimate_holding WHERE estimate_id = :id ORDER BY position")
                .param("id", estimateId)
                .query((rs, row) -> new EstimatedHolding(rs.getString("name"), rs.getString("isin"),
                        rs.getString("symbol"), rs.getString("industry"), rs.getBigDecimal("disclosed_weight"),
                        rs.getBigDecimal("weight"), rs.getBigDecimal("price"), instant(rs, "price_at"),
                        rs.getBigDecimal("previous_close"), rs.getBigDecimal("stock_return"),
                        rs.getBigDecimal("contribution"), value(HoldingProblem.class, rs.getString("problem"))))
                .list();
    }

    private static StoredEstimate estimate(ResultSet rs) throws SQLException {
        return new StoredEstimate(
                rs.getLong("id"),
                rs.getLong("scheme_id"),
                rs.getString("method_version"),
                rs.getObject("trade_date", LocalDate.class),
                instant(rs, "valuation_time"),
                instant(rs, "calculated_at"),
                rs.getObject("base_nav_date", LocalDate.class),
                rs.getString("price_provider_code"),
                rs.getString("disclosure_provider"),
                rs.getObject("disclosed_on", LocalDate.class),
                rs.getInt("priced_holdings"),
                rs.getInt("unpriced_holdings"),
                new Estimate(
                        Estimate.Status.valueOf(rs.getString("status")),
                        value(WithheldReason.class, rs.getString("withheld_reason")),
                        rs.getObject("disclosure_id", Long.class),
                        rs.getBigDecimal("movement"),
                        rs.getBigDecimal("priced_movement"),
                        rs.getBigDecimal("coverage"),
                        rs.getBigDecimal("equity_weight"),
                        rs.getBigDecimal("cash_weight"),
                        rs.getBigDecimal("other_weight"),
                        value(WeightBasis.class, rs.getString("weight_basis")),
                        instant(rs, "oldest_price_at"),
                        instant(rs, "newest_price_at"),
                        List.of()));
    }

    private static <E extends Enum<E>> E value(Class<E> type, String name) {
        return name == null ? null : Enum.valueOf(type, name);
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    /**
     * Which estimates may be shown.
     *
     * @param usable    codes of the sources whose data may be shown and used in calculations
     * @param synthetic those of them whose data is invented
     * @param released  whether estimates from real data may be shown
     */
    public record Shown(Set<String> usable, Set<String> synthetic, boolean released) {
    }

    /** What all estimates of a run share. {@link StoredEstimate} explains the fields. */
    public record Moment(String method, LocalDate tradeDate, Instant valuationTime, Instant calculatedAt,
            LocalDate baseNavDate, String priceProvider, long runId) {
    }

    /** @param withheld funds by reason */
    public record Quality(Instant valuationAt, Instant calculatedAt, long shown, Map<String, Long> withheld,
            BigDecimal lowestCoverage, BigDecimal medianCoverage) {
    }
}
