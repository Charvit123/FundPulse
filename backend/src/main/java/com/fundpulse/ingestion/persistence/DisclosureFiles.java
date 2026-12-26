package com.fundpulse.ingestion.persistence;

import com.fundpulse.holdings.api.DisclosureIssue;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.Collection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Portfolio files as received, and the problems found in them. */
@Repository
public class DisclosureFiles {

    private static final int BATCH_SIZE = 500;

    private final JdbcTemplate template;
    private final JdbcClient jdbc;

    DisclosureFiles(JdbcTemplate template, JdbcClient jdbc) {
        this.template = template;
        this.jdbc = jdbc;
    }

    /** Keeps a file once, and returns its ID. */
    @Transactional
    public long keep(String provider, String sha256, String name, byte[] content, long runId, Instant receivedAt) {
        jdbc.sql("""
                        INSERT INTO disclosure_file (provider_code, sha256, file_name, content, received_at,
                                                     ingestion_run_id)
                        VALUES (:provider, :sha256, :name, :content, :receivedAt, :run)
                        ON CONFLICT (provider_code, sha256) DO NOTHING
                        """)
                .param("provider", provider)
                .param("sha256", sha256)
                .param("name", name)
                .param("content", content)
                .param("receivedAt", Timestamp.from(receivedAt))
                .param("run", runId)
                .update();
        return jdbc.sql("SELECT id FROM disclosure_file WHERE provider_code = :provider AND sha256 = :sha256")
                .param("provider", provider)
                .param("sha256", sha256)
                .query(Long.class)
                .single();
    }

    /** Replaces the problems that an earlier reading of the file found. */
    @Transactional
    public void recordIssues(long fileId, long runId, Collection<DisclosureIssue> issues) {
        jdbc.sql("DELETE FROM disclosure_issue WHERE file_id = :file").param("file", fileId).update();
        template.batchUpdate("""
                INSERT INTO disclosure_issue (file_id, ingestion_run_id, sheet_name, source_row, reason, effect,
                                              source_text)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, issues, BATCH_SIZE, (statement, issue) -> {
            statement.setLong(1, fileId);
            statement.setLong(2, runId);
            statement.setString(3, issue.sheet());
            statement.setObject(4, issue.row(), Types.INTEGER);
            statement.setString(5, issue.reason().name());
            statement.setString(6, issue.reason().effect().name());
            statement.setString(7, issue.source());
        });
    }
}
