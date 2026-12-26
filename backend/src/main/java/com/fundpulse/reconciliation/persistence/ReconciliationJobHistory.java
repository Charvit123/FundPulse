package com.fundpulse.reconciliation.persistence;

import com.fundpulse.shared.api.JdbcJobHistory;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ReconciliationJobHistory extends JdbcJobHistory {

    ReconciliationJobHistory(JdbcClient jdbc) {
        super(jdbc, Set.of("RECONCILIATION"), """
                SELECT id, 'RECONCILIATION' AS job, NULL::TEXT AS provider, started_by, status, started_at, finished_at,
                       compared AS accepted, excluded AS rejected, message
                FROM reconciliation_run
                """);
    }
}
