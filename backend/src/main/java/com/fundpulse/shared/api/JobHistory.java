package com.fundpulse.shared.api;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Past runs of the background jobs of one module, for operators. */
public interface JobHistory {

    /** Codes of the jobs whose runs are kept here. */
    Set<String> jobs();

    /**
     * Newest first.
     *
     * @param status null for all
     */
    List<JobRun> latest(Collection<String> jobs, Status status, int limit);

    /** @param status null for all */
    long count(Collection<String> jobs, Status status);

    /** One entry for each job that ran. */
    List<Summary> summary(Instant since);

    /**
     * @param provider   null when the job has no single source
     * @param startedBy  SCHEDULE or OPERATOR
     * @param finishedAt null while it is running
     * @param accepted   records that were stored, or funds or days that were calculated
     * @param rejected   those that could not be used
     * @param message    what happened, or null
     */
    record JobRun(long id, String job, String provider, String startedBy, Status status, Instant startedAt,
            Instant finishedAt, long accepted, long rejected, String message) {
    }

    /** @param averageMillis over the finished runs, or null without any */
    record Summary(String job, long runs, long partial, long failed, Long averageMillis) {
    }

    enum Status {
        RUNNING, SUCCEEDED, PARTIAL, FAILED
    }
}
