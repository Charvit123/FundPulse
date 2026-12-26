package com.fundpulse.marketdata.persistence;

import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import com.fundpulse.marketdata.domain.FeedState;
import com.fundpulse.marketdata.domain.StockPrice;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Uses SQL rather than JPA because every write is a bulk upsert. */
@Repository
public class PriceRepository {

    private static final int BATCH_SIZE = 500;

    private final JdbcTemplate template;
    private final JdbcClient jdbc;

    PriceRepository(JdbcTemplate template, JdbcClient jdbc) {
        this.template = template;
        this.jdbc = jdbc;
    }

    public void upsertSecurities(String provider, Collection<SecurityRecord> securities) {
        template.batchUpdate("""
                INSERT INTO security (provider_code, provider_token, symbol, series, name, isin)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (provider_code, provider_token) DO UPDATE
                SET symbol = excluded.symbol, series = excluded.series, name = excluded.name,
                    isin = COALESCE(excluded.isin, security.isin), updated_at = now()
                WHERE (security.symbol, security.series, security.name, security.isin)
                    IS DISTINCT FROM
                    (excluded.symbol, excluded.series, excluded.name, COALESCE(excluded.isin, security.isin))
                """, securities, BATCH_SIZE, (statement, security) -> {
            statement.setString(1, provider);
            statement.setString(2, security.token());
            statement.setString(3, security.symbol());
            statement.setString(4, security.series());
            statement.setString(5, security.name());
            statement.setString(6, security.isin());
        });
    }

    public Map<String, Long> securityIdsByToken(String provider) {
        Map<String, Long> ids = new HashMap<>();
        jdbc.sql("SELECT provider_token, id FROM security WHERE provider_code = :provider")
                .param("provider", provider)
                .query(rs -> {
                    ids.put(rs.getString("provider_token"), rs.getLong("id"));
                });
        return ids;
    }

    /** The symbols of each ISIN that the provider has. Two series of one stock share a symbol. */
    public Map<String, Set<String>> symbolsByIsin(String provider, Collection<String> isins) {
        Map<String, Set<String>> symbols = new HashMap<>();
        jdbc.sql("SELECT isin, symbol FROM security WHERE provider_code = :provider AND isin = ANY (:isins)")
                .param("provider", provider)
                .param("isins", isins.toArray(String[]::new))
                .query(rs -> {
                    symbols.computeIfAbsent(rs.getString("isin"), isin -> new TreeSet<>()).add(rs.getString("symbol"));
                });
        return symbols;
    }

    /** Keeps the last price of each interval. An older price never replaces a newer one. */
    public void upsertPrices(Collection<IdentifiedPrice> prices, LocalDate tradeDate, long runId, Instant receivedAt) {
        template.batchUpdate("""
                INSERT INTO stock_price (security_id, interval_start, trade_date, source_time, last_price,
                                         previous_close, volume, received_at, ingestion_run_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (security_id, interval_start) DO UPDATE
                SET source_time = excluded.source_time, last_price = excluded.last_price,
                    previous_close = excluded.previous_close, volume = excluded.volume,
                    received_at = excluded.received_at, ingestion_run_id = excluded.ingestion_run_id
                WHERE excluded.source_time > stock_price.source_time
                """, prices, BATCH_SIZE, (statement, price) -> {
            PriceRecord record = price.record();
            statement.setLong(1, price.securityId());
            statement.setTimestamp(2, Timestamp.from(price.intervalStart()));
            statement.setObject(3, tradeDate);
            statement.setTimestamp(4, Timestamp.from(record.sourceTime()));
            statement.setBigDecimal(5, record.lastPrice());
            statement.setBigDecimal(6, record.previousClose());
            statement.setObject(7, record.volume(), Types.BIGINT);
            statement.setTimestamp(8, Timestamp.from(receivedAt));
            statement.setLong(9, runId);
        });
    }

    public void advanceFeed(String provider, FeedState state) {
        jdbc.sql("""
                        INSERT INTO price_feed_state (provider_code, trade_date, prices_as_of, received_at)
                        VALUES (:provider, :tradeDate, :pricesAsOf, :receivedAt)
                        ON CONFLICT (provider_code) DO UPDATE
                        SET trade_date = excluded.trade_date, prices_as_of = excluded.prices_as_of,
                            received_at = excluded.received_at
                        WHERE excluded.prices_as_of > price_feed_state.prices_as_of
                        """)
                .param("provider", provider)
                .param("tradeDate", state.tradeDate())
                .param("pricesAsOf", Timestamp.from(state.pricesAsOf()))
                .param("receivedAt", Timestamp.from(state.receivedAt()))
                .update();
    }

    public Optional<FeedState> feedState(String provider) {
        return jdbc.sql("""
                        SELECT trade_date, prices_as_of, received_at FROM price_feed_state
                        WHERE provider_code = :provider
                        """)
                .param("provider", provider)
                .query((rs, row) -> new FeedState(
                        rs.getObject("trade_date", LocalDate.class),
                        rs.getTimestamp("prices_as_of").toInstant(),
                        rs.getTimestamp("received_at").toInstant()))
                .optional();
    }

    /** @param symbols an empty list means all securities */
    public List<StockPrice> latest(String provider, List<String> symbols, int limit, long offset) {
        return jdbc.sql("""
                        SELECT s.symbol, s.series, s.name, s.isin, p.trade_date, p.source_time, p.last_price,
                               p.previous_close, p.volume
                        FROM security s
                        CROSS JOIN LATERAL (
                            SELECT * FROM stock_price WHERE security_id = s.id
                            ORDER BY interval_start DESC LIMIT 1
                        ) p
                        WHERE s.provider_code = :provider AND (:all OR s.symbol = ANY (:symbols))
                        ORDER BY s.symbol, s.series, s.id
                        LIMIT :limit OFFSET :offset
                        """)
                .param("provider", provider)
                .param("all", symbols.isEmpty())
                .param("symbols", symbols.toArray(String[]::new))
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, row) -> map(rs))
                .list();
    }

    public long countPriced(String provider, List<String> symbols) {
        return jdbc.sql("""
                        SELECT count(*) FROM security s
                        WHERE s.provider_code = :provider AND (:all OR s.symbol = ANY (:symbols))
                          AND EXISTS (SELECT 1 FROM stock_price p WHERE p.security_id = s.id)
                        """)
                .param("provider", provider)
                .param("all", symbols.isEmpty())
                .param("symbols", symbols.toArray(String[]::new))
                .query(Long.class)
                .single();
    }

    private static StockPrice map(ResultSet rs) throws SQLException {
        return new StockPrice(
                rs.getString("symbol"),
                rs.getString("series"),
                rs.getString("name"),
                rs.getString("isin"),
                rs.getObject("trade_date", LocalDate.class),
                rs.getTimestamp("source_time").toInstant(),
                rs.getBigDecimal("last_price"),
                rs.getBigDecimal("previous_close"),
                rs.getObject("volume", Long.class));
    }

    public record IdentifiedPrice(long securityId, Instant intervalStart, PriceRecord record) {
    }
}
