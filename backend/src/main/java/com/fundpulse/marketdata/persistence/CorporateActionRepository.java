package com.fundpulse.marketdata.persistence;

import com.fundpulse.marketdata.api.CorporateActionRecord;
import com.fundpulse.marketdata.api.CorporateActionRecord.Kind;
import com.fundpulse.marketdata.api.EstimatePrices.Action;
import com.fundpulse.marketdata.api.EstimatePrices.Period;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Filled by a price source that lists such events, or by operators, as docs/OPERATIONS.md describes. */
@Repository
public class CorporateActionRepository {

    private final JdbcClient jdbc;

    CorporateActionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Sources that say for which period their list is complete. */
    public List<String> sources() {
        return jdbc.sql("SELECT source_code FROM corporate_action_coverage ORDER BY source_code")
                .query(String.class).list();
    }

    public List<Period> known(Collection<String> sources) {
        return jdbc.sql("""
                        SELECT complete_from, complete_to FROM corporate_action_coverage WHERE source_code = ANY (:sources)
                        """)
                .param("sources", sources.toArray(String[]::new))
                .query((rs, row) -> new Period(rs.getObject("complete_from", LocalDate.class),
                        rs.getObject("complete_to", LocalDate.class)))
                .list();
    }

    public Map<String, List<Action>> upTo(LocalDate day, Collection<String> isins, Collection<String> sources) {
        Map<String, List<Action>> actions = new HashMap<>();
        jdbc.sql("""
                        SELECT isin, ex_date, kind FROM corporate_action
                        WHERE isin = ANY (:isins) AND source_code = ANY (:sources) AND ex_date <= :day
                        """)
                .param("isins", isins.toArray(String[]::new))
                .param("sources", sources.toArray(String[]::new))
                .param("day", day)
                .query(rs -> {
                    actions.computeIfAbsent(rs.getString("isin"), isin -> new ArrayList<>()).add(new Action(
                            rs.getObject("ex_date", LocalDate.class), !rs.getString("kind").equals("DIVIDEND")));
                });
        return actions;
    }

    /** @param today the date for events that could not be read */
    public void replace(
            String source, Collection<String> isins, Collection<CorporateActionRecord> actions, LocalDate today) {
        jdbc.sql("DELETE FROM corporate_action WHERE source_code = :source AND isin = ANY (:isins)")
                .param("source", source)
                .param("isins", isins.toArray(String[]::new))
                .update();
        // Two dividends on one day are one event for the price.
        actions.forEach(action -> jdbc.sql("""
                        INSERT INTO corporate_action (source_code, isin, ex_date, kind, description)
                        VALUES (:source, :isin, :day, :kind, :description) ON CONFLICT DO NOTHING
                        """)
                .param("source", source)
                .param("isin", action.isin())
                .param("day", action.kind() == Kind.UNREADABLE ? today : action.exDate())
                .param("kind", action.kind().name())
                .param("description", action.description())
                .update());
    }

    public void setKnown(String source, LocalDate from, LocalDate to) {
        jdbc.sql("""
                        INSERT INTO corporate_action_coverage VALUES (:source, :from, :to)
                        ON CONFLICT (source_code) DO UPDATE
                        SET complete_from = excluded.complete_from, complete_to = excluded.complete_to
                        """)
                .param("source", source)
                .param("from", from)
                .param("to", to)
                .update();
    }

    public void setUnknown(String source) {
        jdbc.sql("DELETE FROM corporate_action_coverage WHERE source_code = :source").param("source", source).update();
    }
}
