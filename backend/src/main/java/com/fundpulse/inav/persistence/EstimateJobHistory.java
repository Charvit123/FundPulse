package com.fundpulse.inav.persistence;

import com.fundpulse.shared.api.JdbcJobHistory;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The estimates from official closes keep no history of runs, only their results. */
@Repository
class EstimateJobHistory extends JdbcJobHistory {

    EstimateJobHistory(JdbcClient jdbc) {
        super(jdbc, Set.of("INDICATIVE_NAV"), """
                SELECT id, 'INDICATIVE_NAV' AS job, price_provider_code AS provider, started_by, status, started_at,
                       finished_at, shown AS accepted, withheld + failed AS rejected, message
                FROM estimate_run
                """);
    }
}
