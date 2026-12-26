package com.fundpulse.marketdata.persistence;

import com.fundpulse.marketdata.api.ReferenceSeries.RiskFreeRates;
import com.fundpulse.marketdata.api.ReferenceSeries.TotalReturnLevels;
import com.fundpulse.sourcing.api.DataProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Operators maintain these tables, as docs/OPERATIONS.md describes. */
@Repository
public class ReferenceSeriesRepository {

    private final JdbcClient jdbc;

    ReferenceSeriesRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Map<Long, TotalReturnLevels> totalReturnLevels(
            Collection<Long> benchmarkIds, LocalDate from, LocalDate to, Map<String, DataProvider> sources) {
        Map<Long, TotalReturnLevels> found = new HashMap<>();
        jdbc.sql("""
                        SELECT benchmark_id, level_date, level, provider_code FROM benchmark_total_return_level
                        WHERE benchmark_id = ANY (:benchmarks) AND level_date BETWEEN :from AND :to
                          AND provider_code = ANY (:sources)
                        """)
                .param("benchmarks", benchmarkIds.toArray(Long[]::new))
                .param("from", from)
                .param("to", to)
                .param("sources", sources.keySet().toArray(String[]::new))
                .query(rs -> {
                    TotalReturnLevels levels = found.computeIfAbsent(rs.getLong("benchmark_id"),
                            id -> new TotalReturnLevels(new HashMap<>(), new ArrayList<>()));
                    levels.byDay().put(rs.getObject("level_date", LocalDate.class), rs.getBigDecimal("level"));
                    DataProvider source = sources.get(rs.getString("provider_code"));
                    if (!levels.sources().contains(source)) {
                        levels.sources().add(source);
                    }
                });
        return found;
    }

    public Optional<RiskFreeRates> riskFreeRates(LocalDate from, LocalDate to, Map<String, DataProvider> sources) {
        NavigableMap<LocalDate, BigDecimal> byDay = new TreeMap<>();
        return jdbc.sql("""
                        SELECT s.name, s.provider_code, r.rate_date, r.annual_rate
                        FROM risk_free_series s JOIN risk_free_rate r ON r.series_code = s.code
                        WHERE s.in_use AND s.provider_code = ANY (:sources) AND r.rate_date BETWEEN :from AND :to
                        """)
                .param("sources", sources.keySet().toArray(String[]::new))
                .param("from", from)
                .param("to", to)
                .query((rs, row) -> {
                    byDay.put(rs.getObject("rate_date", LocalDate.class), rs.getBigDecimal("annual_rate"));
                    return new RiskFreeRates(rs.getString("name"), byDay, sources.get(rs.getString("provider_code")));
                })
                .list().stream().findFirst();
    }
}
