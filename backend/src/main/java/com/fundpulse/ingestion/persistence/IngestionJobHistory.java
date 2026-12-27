package com.fundpulse.ingestion.persistence;

import com.fundpulse.shared.api.JdbcJobHistory;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class IngestionJobHistory extends JdbcJobHistory {

    IngestionJobHistory(JdbcClient jdbc) {
        super(jdbc, Set.of("STOCK_PRICES", "DAILY_STOCK_PRICES", "STOCK_ISINS", "OFFICIAL_NAV", "PORTFOLIO_DISCLOSURE",
                        "FUND_DATA"),
                """
                SELECT id, job, provider_code AS provider, started_by, status, started_at, finished_at,
                       records_accepted AS accepted, records_rejected AS rejected, message
                FROM ingestion_run
                """);
    }
}
