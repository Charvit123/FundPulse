package com.fundpulse.marketdata.persistence;

import com.fundpulse.marketdata.api.DailyPriceRecord;
import com.fundpulse.marketdata.api.IsinRecord;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import com.fundpulse.marketdata.domain.FeedState;
import com.fundpulse.marketdata.domain.StockPrice;
import com.fundpulse.marketdata.domain.StockPrice.DailyClose;
import java.math.BigDecimal;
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

    /** An ISIN from the provider itself always wins. A mapped one is set by {@link #applyIsins}. */
    public void upsertSecurities(String provider, LocalDate listedOn, Collection<SecurityRecord> securities) {
        template.batchUpdate("""
                INSERT INTO security (provider_code, provider_token, symbol, series, name, isin, listed_on)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (provider_code, provider_token) DO UPDATE
                SET symbol = excluded.symbol, series = excluded.series, name = excluded.name,
                    isin = CASE WHEN excluded.isin IS NOT NULL THEN excluded.isin
                                WHEN security.symbol = excluded.symbol THEN security.isin END,
                    isin_source_code = CASE WHEN excluded.isin IS NULL AND security.symbol = excluded.symbol
                                            THEN security.isin_source_code END,
                    listed_on = excluded.listed_on, updated_at = now()
                WHERE security.listed_on IS NULL OR security.listed_on < excluded.listed_on
                   OR (security.listed_on = excluded.listed_on
                       AND (security.symbol, security.series, security.name, security.isin)
                           IS DISTINCT FROM (excluded.symbol, excluded.series, excluded.name,
                                             COALESCE(excluded.isin, security.isin)))
                """, securities, BATCH_SIZE, (statement, security) -> {
            statement.setString(1, provider);
            statement.setString(2, security.token());
            statement.setString(3, security.symbol());
            statement.setString(4, security.series());
            statement.setString(5, security.name());
            statement.setString(6, security.isin());
            statement.setObject(7, listedOn);
        });
    }

    public void upsertIsins(String provider, String source, Collection<IsinRecord> isins, long runId, Instant now) {
        jdbc.sql("DELETE FROM security_isin WHERE price_provider_code = :provider AND isin = ANY (:isins)")
                .param("provider", provider)
                .param("isins", isins.stream().map(IsinRecord::isin).toArray(String[]::new))
                .update();
        template.batchUpdate("""
                INSERT INTO security_isin (price_provider_code, symbol, series, isin, source_code, updated_at,
                                           ingestion_run_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (price_provider_code, symbol, series) DO UPDATE
                SET isin = excluded.isin, source_code = excluded.source_code, updated_at = excluded.updated_at,
                    ingestion_run_id = excluded.ingestion_run_id
                """, isins, BATCH_SIZE, (statement, record) -> {
            statement.setString(1, provider);
            statement.setString(2, record.symbol());
            statement.setString(3, record.series());
            statement.setString(4, record.isin());
            statement.setString(5, source);
            statement.setTimestamp(6, Timestamp.from(now));
            statement.setLong(7, runId);
        });
    }

    /** Gives every security the mapped ISIN of its symbol and series, unless the provider supplied one. */
    public void applyIsins(String provider) {
        jdbc.sql("""
                        UPDATE security s SET isin = mapped.isin, isin_source_code = mapped.source_code, updated_at = now()
                        FROM (SELECT c.id, m.isin, m.source_code
                              FROM security c
                              LEFT JOIN security_isin m ON m.price_provider_code = c.provider_code
                                  AND m.symbol = c.symbol AND m.series = c.series
                              WHERE c.provider_code = :provider
                                AND (c.isin IS NULL OR c.isin_source_code IS NOT NULL)) mapped
                        WHERE s.id = mapped.id
                          AND (s.isin, s.isin_source_code) IS DISTINCT FROM (mapped.isin, mapped.source_code)
                        """)
                .param("provider", provider)
                .update();
    }

    public Map<String, String> symbolsByToken(String provider) {
        Map<String, String> symbols = new HashMap<>();
        jdbc.sql("SELECT provider_token, symbol FROM security WHERE provider_code = :provider")
                .param("provider", provider)
                .query(rs -> {
                    symbols.put(rs.getString("provider_token"), rs.getString("symbol"));
                });
        return symbols;
    }

    /** By symbol/series. When two securities had the same symbol, the one that was listed last counts. */
    public Map<String, Long> securityIdsBySymbol(String provider) {
        Map<String, Long> ids = new HashMap<>();
        jdbc.sql("""
                        SELECT symbol || '/' || series AS key, id FROM security WHERE provider_code = :provider
                        ORDER BY listed_on NULLS FIRST, id
                        """)
                .param("provider", provider)
                .query(rs -> {
                    ids.put(rs.getString("key"), rs.getLong("id"));
                });
        return ids;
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

    /**
     * The symbols of each ISIN among the stocks that are still listed. Two series of one stock share a symbol.
     *
     * @param isinSources sources whose ISINs may be used, besides the price provider itself
     */
    public Map<String, Set<String>> symbolsByIsin(
            String provider, Collection<String> isins, Collection<String> isinSources) {
        Map<String, Set<String>> symbols = new HashMap<>();
        jdbc.sql("""
                        SELECT isin, symbol FROM security
                        WHERE provider_code = :provider AND isin = ANY (:isins)
                          AND (isin_source_code IS NULL OR isin_source_code = ANY (:sources))
                          AND listed_on IS NOT DISTINCT FROM
                              (SELECT max(listed_on) FROM security WHERE provider_code = :provider)
                        """)
                .param("provider", provider)
                .param("sources", isinSources.toArray(String[]::new))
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

    public void upsertDailyPrices(
            Map<Long, DailyPriceRecord> prices, LocalDate tradeDate, long runId, Instant receivedAt) {
        template.batchUpdate("""
                INSERT INTO stock_daily_price (security_id, trade_date, open_price, high_price, low_price, close_price,
                                               previous_close, volume, received_at, ingestion_run_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (security_id, trade_date) DO UPDATE
                SET open_price = excluded.open_price, high_price = excluded.high_price,
                    low_price = excluded.low_price, close_price = excluded.close_price,
                    previous_close = excluded.previous_close, volume = excluded.volume,
                    received_at = excluded.received_at, ingestion_run_id = excluded.ingestion_run_id
                WHERE (stock_daily_price.open_price, stock_daily_price.high_price, stock_daily_price.low_price,
                       stock_daily_price.close_price, stock_daily_price.previous_close, stock_daily_price.volume)
                    IS DISTINCT FROM (excluded.open_price, excluded.high_price, excluded.low_price,
                                      excluded.close_price, excluded.previous_close, excluded.volume)
                """, prices.entrySet(), BATCH_SIZE, (statement, entry) -> {
            DailyPriceRecord price = entry.getValue();
            statement.setLong(1, entry.getKey());
            statement.setObject(2, tradeDate);
            statement.setBigDecimal(3, price.open());
            statement.setBigDecimal(4, price.high());
            statement.setBigDecimal(5, price.low());
            statement.setBigDecimal(6, price.close());
            statement.setBigDecimal(7, price.previousClose());
            statement.setObject(8, price.volume(), Types.BIGINT);
            statement.setTimestamp(9, Timestamp.from(receivedAt));
            statement.setLong(10, runId);
        });
    }

    /** @param staleBefore a stock whose latest price is older than this counts as stale. Null when there is no feed */
    public Counts counts(String provider, Instant staleBefore) {
        return jdbc.sql("""
                        SELECT max(s.listed_on) AS listed_on,
                               count(*) AS listed,
                               count(*) FILTER (WHERE s.isin IS NULL) AS without_isin,
                               count(*) FILTER (WHERE p.source_time IS NULL) AS never_priced,
                               count(*) FILTER (WHERE p.source_time < :staleBefore) AS stale,
                               (SELECT max(d.trade_date) FROM stock_daily_price d JOIN security x ON x.id = d.security_id
                                WHERE x.provider_code = :provider) AS latest_daily
                        FROM security s
                        LEFT JOIN LATERAL (
                            SELECT source_time FROM stock_price WHERE security_id = s.id
                            ORDER BY interval_start DESC LIMIT 1
                        ) p ON TRUE
                        WHERE s.provider_code = :provider AND s.listed_on IS NOT DISTINCT FROM
                              (SELECT max(listed_on) FROM security WHERE provider_code = :provider)
                        """)
                .param("provider", provider)
                .param("staleBefore", staleBefore == null ? null : Timestamp.from(staleBefore), Types.TIMESTAMP)
                .query((rs, row) -> new Counts(rs.getObject("listed_on", LocalDate.class), rs.getLong("listed"),
                        rs.getLong("without_isin"), rs.getLong("never_priced"), rs.getLong("stale"),
                        rs.getObject("latest_daily", LocalDate.class)))
                .single();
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

    /**
     * @param symbols     an empty list means all securities
     * @param isinSources sources whose ISINs may be shown, besides the price provider itself
     */
    public List<StockPrice> latest(
            String provider, List<String> symbols, Collection<String> isinSources, int limit, long offset) {
        return jdbc.sql("""
                        SELECT s.symbol, s.series, s.name, p.trade_date, p.source_time, p.last_price, p.previous_close,
                               p.volume, d.trade_date AS close_date, d.close_price,
                               CASE WHEN s.isin_source_code IS NULL OR s.isin_source_code = ANY (:sources)
                                    THEN s.isin END AS isin
                        FROM security s
                        CROSS JOIN LATERAL (
                            SELECT * FROM stock_price WHERE security_id = s.id
                            ORDER BY interval_start DESC LIMIT 1
                        ) p
                        LEFT JOIN LATERAL (
                            SELECT trade_date, close_price FROM stock_daily_price
                            WHERE security_id = s.id AND trade_date < p.trade_date
                            ORDER BY trade_date DESC LIMIT 1
                        ) d ON TRUE
                        WHERE s.provider_code = :provider AND (:all OR s.symbol = ANY (:symbols))
                        ORDER BY s.symbol, s.series, s.id
                        LIMIT :limit OFFSET :offset
                        """)
                .param("provider", provider)
                .param("sources", isinSources.toArray(String[]::new))
                .param("all", symbols.isEmpty())
                .param("symbols", symbols.toArray(String[]::new))
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, row) -> map(rs))
                .list();
    }

    /** Every listed stock with one of the ISINs. A stock without any price has no trade date, time or price. */
    public List<StockPrice> latestByIsin(
            String provider, Collection<String> isins, Collection<String> isinSources) {
        return jdbc.sql("""
                        SELECT s.symbol, s.series, s.name, s.isin, p.trade_date, p.source_time, p.last_price,
                               p.previous_close, p.volume, d.trade_date AS close_date, d.close_price
                        FROM security s
                        LEFT JOIN LATERAL (
                            SELECT * FROM stock_price WHERE security_id = s.id
                            ORDER BY interval_start DESC LIMIT 1
                        ) p ON TRUE
                        LEFT JOIN LATERAL (
                            SELECT trade_date, close_price FROM stock_daily_price
                            WHERE security_id = s.id AND trade_date < p.trade_date
                            ORDER BY trade_date DESC LIMIT 1
                        ) d ON TRUE
                        WHERE s.provider_code = :provider AND s.isin = ANY (:isins)
                          AND (s.isin_source_code IS NULL OR s.isin_source_code = ANY (:sources))
                          AND s.listed_on IS NOT DISTINCT FROM
                              (SELECT max(listed_on) FROM security WHERE provider_code = :provider)
                        """)
                .param("provider", provider)
                .param("isins", isins.toArray(String[]::new))
                .param("sources", isinSources.toArray(String[]::new))
                .query((rs, row) -> map(rs))
                .list();
    }

    public boolean hasDailyPrices(String provider, LocalDate day, Collection<String> isins) {
        return jdbc.sql("""
                        SELECT NOT EXISTS (
                            SELECT 1 FROM security s WHERE s.provider_code = :provider AND s.isin = ANY (:isins)
                              AND NOT EXISTS (SELECT 1 FROM stock_daily_price d
                                              WHERE d.security_id = s.id AND d.trade_date = :day))
                        """)
                .param("provider", provider)
                .param("isins", isins.toArray(String[]::new))
                .param("day", day)
                .query(Boolean.class).single();
    }

    /**
     * End-of-day closes by day and ISIN. A day without any close is absent. When a stock has several series on a day,
     * the one with the largest volume counts.
     */
    public Map<LocalDate, Map<String, BigDecimal>> closes(String provider, Collection<String> isins,
            Collection<String> isinSources, Collection<LocalDate> days) {
        Map<LocalDate, Map<String, BigDecimal>> closes = new HashMap<>();
        jdbc.sql("""
                        SELECT DISTINCT ON (d.trade_date, s.isin) d.trade_date, s.isin, d.close_price
                        FROM security s JOIN stock_daily_price d ON d.security_id = s.id
                        WHERE s.provider_code = :provider AND s.isin = ANY (:isins)
                          AND (s.isin_source_code IS NULL OR s.isin_source_code = ANY (:sources))
                          AND d.trade_date = ANY (:days::DATE[])
                        ORDER BY d.trade_date, s.isin, d.volume DESC NULLS LAST, s.id
                        """)
                .param("provider", provider)
                .param("isins", isins.toArray(String[]::new))
                .param("sources", isinSources.toArray(String[]::new))
                .param("days", days.stream().map(LocalDate::toString).toArray(String[]::new))
                .query(rs -> {
                    closes.computeIfAbsent(rs.getObject("trade_date", LocalDate.class), day -> new HashMap<>())
                            .put(rs.getString("isin"), rs.getBigDecimal("close_price"));
                });
        return closes;
    }

    /**
     * The official figures of one day for every stock with one of the ISINs, those with the largest volume first. The
     * close is null for a stock without a price on that day.
     */
    public List<DailyQuote> dailyQuotes(
            String provider, Collection<String> isins, Collection<String> isinSources, LocalDate day) {
        return jdbc.sql("""
                        SELECT s.isin, s.symbol, d.close_price, d.previous_close
                        FROM security s LEFT JOIN stock_daily_price d ON d.security_id = s.id AND d.trade_date = :day
                        WHERE s.provider_code = :provider AND s.isin = ANY (:isins)
                          AND (s.isin_source_code IS NULL OR s.isin_source_code = ANY (:sources))
                          AND (d.security_id IS NOT NULL OR s.listed_on IS NOT DISTINCT FROM
                              (SELECT max(listed_on) FROM security WHERE provider_code = :provider))
                        ORDER BY s.isin, (d.close_price IS NULL), d.volume DESC NULLS LAST, s.id
                        """)
                .param("provider", provider)
                .param("isins", isins.toArray(String[]::new))
                .param("sources", isinSources.toArray(String[]::new))
                .param("day", day)
                .query((rs, row) -> new DailyQuote(rs.getString("isin"), rs.getString("symbol"),
                        rs.getBigDecimal("close_price"), rs.getBigDecimal("previous_close")))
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
        LocalDate closeDate = rs.getObject("close_date", LocalDate.class);
        Timestamp sourceTime = rs.getTimestamp("source_time");
        return new StockPrice(
                rs.getString("symbol"),
                rs.getString("series"),
                rs.getString("name"),
                rs.getString("isin"),
                rs.getObject("trade_date", LocalDate.class),
                sourceTime == null ? null : sourceTime.toInstant(),
                rs.getBigDecimal("last_price"),
                rs.getBigDecimal("previous_close"),
                closeDate == null ? null : new DailyClose(closeDate, rs.getBigDecimal("close_price")),
                rs.getObject("volume", Long.class));
    }

    /** @param previousClose as stated in the same file, or null */
    public record DailyQuote(String isin, String symbol, BigDecimal close, BigDecimal previousClose) {
    }

    public record Counts(LocalDate listedOn, long listed, long withoutIsin, long neverPriced, long stale,
                         LocalDate latestDaily) {
    }

    public record IdentifiedPrice(long securityId, Instant intervalStart, PriceRecord record) {
    }
}
