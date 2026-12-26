package com.fundpulse.ingestion.api;

import com.fundpulse.ingestion.api.StockPriceControl.JobState;
import com.fundpulse.ingestion.api.StockPriceControl.Pause;
import com.fundpulse.officialnav.api.NavMonitor;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** What an operator needs to see and switch for official NAVs. */
public interface OfficialNavControl {

    Health health();

    /** Empty when the schedule is active. */
    Optional<Pause> currentPause();

    /** Stops scheduled NAV fetching until {@link #resume}. A run in progress still ends. */
    void pause(String reason);

    void resume();

    /**
     * @param problems    what needs attention. Empty when everything is in order
     * @param provider    null when NAVs are switched off, like job
     * @param rightsEndOn null when open-ended
     * @param pause       null when the schedule is active
     */
    record Health(List<Problem> problems, String provider, LocalDate rightsEndOn, Pause pause,
            NavMonitor.Snapshot navs, JobState job) {
    }

    enum Problem {
        NO_PROVIDER, STORE_RIGHT_NOT_CONFIRMED, DISPLAY_RIGHT_NOT_CONFIRMED,
        /** Within 30 days. */
        RIGHTS_END_SOON,
        PAUSED,
        /** At least 3 in a row. */
        REPEATED_FAILURES,
        /** No plan has the NAV that should have arrived by now. */
        NAVS_LATE,
        /** Only some plans have it. */
        SOME_NAVS_MISSING
    }
}
