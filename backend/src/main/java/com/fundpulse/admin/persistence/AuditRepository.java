package com.fundpulse.admin.persistence;

import com.fundpulse.admin.domain.AuditEntry;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class AuditRepository {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void add(Instant at, String actor, String action, String target, String outcome, Map<String, ?> details,
            String requestId) {
        jdbc.sql("""
                        INSERT INTO admin_audit_entry (at, actor, action, target, outcome, details, request_id)
                        VALUES (:at, :actor, :action, :target, :outcome, :details::JSONB, :request)
                        """)
                .param("at", Timestamp.from(at))
                .param("actor", actor)
                .param("action", action)
                .param("target", target)
                .param("outcome", outcome)
                .param("details", details.isEmpty() ? null : json.writeValueAsString(details))
                .param("request", requestId)
                .update();
    }

    /** Newest first. */
    public List<AuditEntry> list(int size, long offset) {
        return jdbc.sql("SELECT * FROM admin_audit_entry ORDER BY id DESC LIMIT :size OFFSET :offset")
                .param("size", size)
                .param("offset", offset)
                .query((rs, row) -> new AuditEntry(rs.getLong("id"), rs.getTimestamp("at").toInstant(),
                        rs.getString("actor"), rs.getString("action"), rs.getString("target"),
                        rs.getString("outcome"),
                        rs.getString("details") == null ? null : json.readTree(rs.getString("details")),
                        rs.getString("request_id")))
                .list();
    }

    public long count() {
        return jdbc.sql("SELECT count(*) FROM admin_audit_entry").query(Long.class).single();
    }
}
