package com.fundpulse.holdings.persistence;

import com.fundpulse.holdings.api.AssetClass;
import com.fundpulse.holdings.api.HoldingRecord;
import com.fundpulse.holdings.api.HoldingsWriter.Batch;
import com.fundpulse.holdings.api.HoldingsWriter.Source;
import com.fundpulse.holdings.domain.Disclosure;
import com.fundpulse.holdings.domain.Holding;
import com.fundpulse.holdings.domain.ValidPortfolio;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Set;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Uses SQL rather than JPA because writes are in bulk. */
@Repository
public class HoldingsRepository {

    private static final int BATCH_SIZE = 500;

    private static final String DISCLOSURE = """
            SELECT id, as_of_date, revision, provider_code, source_url, published_on, stated_total, holding_count,
                   received_at
            """;

    /** The portfolios that the public may see. */
    private static final String SHOWN = """
            FROM portfolio_disclosure
            WHERE scheme_id = :scheme AND is_current AND provider_code = ANY (:providers)
            """;

    private final JdbcTemplate template;
    private final JdbcClient jdbc;

    HoldingsRepository(JdbcTemplate template, JdbcClient jdbc) {
        this.template = template;
        this.jdbc = jdbc;
    }

    public Optional<Source> source(String provider) {
        List<Source> found = jdbc
                .sql("SELECT provider_code, amc_id, file_format FROM disclosure_source WHERE provider_code = :code")
                .param("code", provider)
                .query((rs, row) -> new Source(
                        rs.getString("provider_code"), rs.getLong("amc_id"), rs.getString("file_format")))
                .list();
        return found.size() == 1 ? Optional.of(found.getFirst()) : Optional.empty();
    }

    /** Empty when the fund house has another provider, which stays. */
    public Optional<Source> connect(Source source) {
        jdbc.sql("""
                        INSERT INTO disclosure_source (provider_code, amc_id, file_format)
                        VALUES (:provider, :amc, :format) ON CONFLICT (amc_id) DO NOTHING
                        """)
                .param("provider", source.providerCode())
                .param("amc", source.amcId())
                .param("format", source.fileFormat())
                .update();
        return sourceOfAmc(source.amcId()).filter(source.providerCode()::equals).map(provider -> source);
    }

    /** The provider of a fund house's portfolios, or empty when the fund house is not covered. */
    public Optional<String> sourceOfAmc(long amcId) {
        return jdbc.sql("SELECT provider_code FROM disclosure_source WHERE amc_id = :amc")
                .param("amc", amcId)
                .query(String.class)
                .optional();
    }

    public Optional<Current> current(long schemeId, LocalDate asOf) {
        return jdbc.sql("""
                        SELECT id, revision, fingerprint FROM portfolio_disclosure
                        WHERE scheme_id = :scheme AND as_of_date = :asOf AND is_current
                        """)
                .param("scheme", schemeId)
                .param("asOf", asOf)
                .query((rs, row) -> new Current(
                        rs.getLong("id"), rs.getInt("revision"), rs.getString("fingerprint")))
                .optional();
    }

    public void supersede(Current current) {
        jdbc.sql("UPDATE portfolio_disclosure SET is_current = FALSE WHERE id = :id").param("id", current.id()).update();
    }

    public void insert(ValidPortfolio portfolio, int revision, Batch batch) {
        long id = jdbc.sql("""
                        INSERT INTO portfolio_disclosure (scheme_id, as_of_date, revision, is_current, provider_code,
                                                          file_id, sheet_name, source_url, published_on, stated_total,
                                                          holding_count, fingerprint, received_at, ingestion_run_id)
                        VALUES (:scheme, :asOf, :revision, TRUE, :provider, :file, :sheet, :url, :publishedOn, :total,
                                :count, :fingerprint, :receivedAt, :run)
                        RETURNING id
                        """)
                .param("scheme", portfolio.schemeId())
                .param("asOf", portfolio.record().asOf())
                .param("revision", revision)
                .param("provider", batch.source().providerCode())
                .param("file", batch.fileId())
                .param("sheet", portfolio.record().sheet())
                .param("url", batch.sourceUrl())
                .param("publishedOn", batch.publishedOn())
                .param("total", portfolio.record().statedTotal())
                .param("count", portfolio.record().holdings().size())
                .param("fingerprint", portfolio.fingerprint())
                .param("receivedAt", Timestamp.from(batch.receivedAt()))
                .param("run", batch.ingestionRunId())
                .query(Long.class)
                .single();
        insertHoldings(id, portfolio.record().holdings());
    }

    private void insertHoldings(long disclosureId, List<HoldingRecord> holdings) {
        AtomicInteger position = new AtomicInteger();
        template.batchUpdate("""
                INSERT INTO portfolio_holding (disclosure_id, position, source_row, name, isin, stated_isin, asset_class,
                                               section, industry, rating, quantity, market_value_inr, weight,
                                               weight_text, source_text)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, holdings, BATCH_SIZE, (statement, holding) -> {
            statement.setLong(1, disclosureId);
            statement.setInt(2, position.incrementAndGet());
            statement.setInt(3, holding.row());
            statement.setString(4, holding.name());
            statement.setString(5, ValidPortfolio.isin(holding));
            statement.setString(6, holding.statedIsin());
            statement.setString(7, holding.assetClass() == null ? null : holding.assetClass().name());
            statement.setString(8, holding.section());
            statement.setString(9, holding.industry());
            statement.setString(10, holding.rating());
            statement.setBigDecimal(11, holding.quantity());
            statement.setBigDecimal(12, holding.marketValue());
            statement.setBigDecimal(13, holding.weight());
            statement.setString(14, holding.weightText());
            statement.setString(15, holding.sourceText());
        });
    }

    public Optional<LocalDate> latestDate(long schemeId, Collection<String> providers) {
        return history(schemeId, providers, 1, 0).stream().findFirst().map(Disclosure::asOf);
    }

    public Optional<Disclosure> find(long schemeId, LocalDate asOf, Collection<String> providers) {
        return shown(DISCLOSURE + SHOWN + "AND as_of_date = :asOf", schemeId, providers)
                .param("asOf", asOf)
                .query((rs, row) -> disclosure(rs))
                .optional();
    }

    /** Newest first. */
    public List<Disclosure> history(long schemeId, Collection<String> providers, int limit, long offset) {
        return shown(DISCLOSURE + SHOWN + "ORDER BY as_of_date DESC LIMIT :limit OFFSET :offset", schemeId, providers)
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, row) -> disclosure(rs))
                .list();
    }

    public long count(long schemeId, Collection<String> providers) {
        return shown("SELECT count(*) " + SHOWN, schemeId, providers).query(Long.class).single();
    }

    /** Largest weight first. Lines without a weight are last. */
    public List<Holding> holdings(long disclosureId) {
        return jdbc.sql("""
                        SELECT name, isin, stated_isin, asset_class, section, industry, rating, quantity,
                               market_value_inr, weight, weight_text
                        FROM portfolio_holding WHERE disclosure_id = :id
                        ORDER BY weight DESC NULLS LAST, position
                        """)
                .param("id", disclosureId)
                .query((rs, row) -> holding(rs))
                .list();
    }

    /** For each scheme, its newest portfolio from before a day. Absent when there is none. */
    public Map<Long, Disclosure> latestBefore(
            Collection<Long> schemeIds, LocalDate day, Collection<String> providers) {
        Map<Long, Disclosure> found = new HashMap<>();
        jdbc.sql("SELECT s.id AS scheme, d.* FROM unnest(:schemes::BIGINT[]) AS s(id) CROSS JOIN LATERAL ("
                        + DISCLOSURE + """
                        FROM portfolio_disclosure
                        WHERE scheme_id = s.id AND is_current AND provider_code = ANY (:providers) AND as_of_date < :day
                        ORDER BY as_of_date DESC LIMIT 1) d
                        """)
                .param("schemes", schemeIds.toArray(Long[]::new))
                .param("providers", providers.toArray(String[]::new))
                .param("day", day)
                .query(rs -> {
                    found.put(rs.getLong("scheme"), disclosure(rs));
                });
        return found;
    }

    /** Valid ISINs of Indian shares by the day of the portfolio. */
    public Map<LocalDate, Set<String>> sharesSince(LocalDate day, Collection<String> providers) {
        Map<LocalDate, Set<String>> shares = new HashMap<>();
        jdbc.sql("""
                        SELECT DISTINCT d.as_of_date, h.isin
                        FROM portfolio_disclosure d JOIN portfolio_holding h ON h.disclosure_id = d.id
                        WHERE d.is_current AND d.as_of_date >= :day AND d.provider_code = ANY (:providers)
                          AND h.asset_class = 'EQUITY' AND h.isin IS NOT NULL
                        """)
                .param("day", day)
                .param("providers", providers.toArray(String[]::new))
                .query(rs -> {
                    shares.computeIfAbsent(rs.getObject("as_of_date", LocalDate.class), asOf -> new HashSet<>())
                            .add(rs.getString("isin"));
                });
        return shares;
    }

    /** How far the portfolios of these schemes reach, from any source. */
    public Reach reach(Collection<Long> schemeIds, LocalDate oldestCurrent) {
        return jdbc.sql("""
                        SELECT (SELECT count(*) FROM disclosure_source) AS sources, count(*) AS schemes,
                               count(d.as_of_date) AS with_portfolio, max(d.as_of_date) AS latest,
                               count(*) FILTER (WHERE d.as_of_date >= :oldest) AS current,
                               max(d.received_at) AS received
                        FROM unnest(:schemes::BIGINT[]) AS s(id) LEFT JOIN LATERAL (
                            SELECT as_of_date, received_at FROM portfolio_disclosure
                            WHERE scheme_id = s.id AND is_current ORDER BY as_of_date DESC LIMIT 1) d ON TRUE
                        """)
                .param("schemes", schemeIds.toArray(Long[]::new))
                .param("oldest", oldestCurrent)
                .query((rs, row) -> new Reach(rs.getLong("sources"), rs.getLong("schemes"),
                        rs.getLong("with_portfolio"), rs.getLong("current"), rs.getObject("latest", LocalDate.class),
                        rs.getTimestamp("received") == null ? null : rs.getTimestamp("received").toInstant()))
                .single();
    }

    /** The lines of several portfolios by disclosure ID, in the order of the source. */
    public Map<Long, List<Holding>> holdingsOf(Collection<Long> disclosureIds) {
        Map<Long, List<Holding>> found = new HashMap<>();
        jdbc.sql("""
                        SELECT disclosure_id, name, isin, stated_isin, asset_class, section, industry, rating, quantity,
                               market_value_inr, weight, weight_text
                        FROM portfolio_holding WHERE disclosure_id = ANY (:ids) ORDER BY disclosure_id, position
                        """)
                .param("ids", disclosureIds.toArray(Long[]::new))
                .query(rs -> {
                    found.computeIfAbsent(rs.getLong("disclosure_id"), id -> new ArrayList<>()).add(holding(rs));
                });
        return found;
    }

    private JdbcClient.StatementSpec shown(String sql, long schemeId, Collection<String> providers) {
        return jdbc.sql(sql).param("scheme", schemeId).param("providers", providers.toArray(String[]::new));
    }

    private static Disclosure disclosure(ResultSet rs) throws SQLException {
        return new Disclosure(
                rs.getLong("id"),
                rs.getObject("as_of_date", LocalDate.class),
                rs.getInt("revision"),
                rs.getString("provider_code"),
                rs.getString("source_url"),
                rs.getObject("published_on", LocalDate.class),
                rs.getBigDecimal("stated_total"),
                rs.getInt("holding_count"),
                rs.getTimestamp("received_at").toInstant());
    }

    private static Holding holding(ResultSet rs) throws SQLException {
        String assetClass = rs.getString("asset_class");
        return new Holding(
                rs.getString("name"),
                rs.getString("isin"),
                rs.getString("stated_isin"),
                assetClass == null ? null : AssetClass.valueOf(assetClass),
                rs.getString("section"),
                rs.getString("industry"),
                rs.getString("rating"),
                rs.getBigDecimal("quantity"),
                rs.getBigDecimal("market_value_inr"),
                rs.getBigDecimal("weight"),
                rs.getString("weight_text"));
    }

    public record Current(long id, int revision, String fingerprint) {
    }

    /** @param current schemes whose newest portfolio is not too old */
    public record Reach(long sources, long schemes, long withPortfolio, long current, LocalDate latestAsOf,
            Instant lastReceivedAt) {
    }
}
