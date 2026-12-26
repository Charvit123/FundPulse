package com.fundpulse.marketdata.persistence;

import com.fundpulse.marketdata.api.SecurityEvent;
import com.fundpulse.marketdata.api.SecurityEvent.Kind;
import com.fundpulse.sourcing.api.DataProvider;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Operators maintain this table, as docs/OPERATIONS.md describes. */
@Repository
public class SecurityEventRepository {

    private final JdbcClient jdbc;

    SecurityEventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Oldest first. */
    public List<SecurityEvent> of(Map<String, DataProvider> sources) {
        return jdbc.sql("""
                        SELECT source_code, isin, kind, effective_on, successor_isin FROM security_event
                        WHERE source_code = ANY (:sources) ORDER BY effective_on, isin, kind, source_code
                        """)
                .param("sources", sources.keySet().toArray(String[]::new))
                .query((rs, row) -> new SecurityEvent(rs.getString("isin"), Kind.valueOf(rs.getString("kind")),
                        rs.getObject("effective_on", LocalDate.class), rs.getString("successor_isin"),
                        sources.get(rs.getString("source_code"))))
                .list();
    }
}
