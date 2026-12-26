package com.fundpulse.admin.domain;

import com.fundpulse.admin.domain.Scheduler.Timing;
import com.fundpulse.ingestion.api.OfficialNavControl;
import com.fundpulse.ingestion.api.StockPriceControl;
import com.fundpulse.ingestion.api.StockPriceControl.Pause;
import com.fundpulse.shared.api.JobHistory;
import com.fundpulse.shared.api.JobHistory.JobRun;
import com.fundpulse.shared.api.JobHistory.Status;
import com.fundpulse.shared.api.JobHistory.Summary;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/** Puts the schedule and the history of all jobs side by side. */
@Service
public class JobOverview {

    private final Scheduler scheduler;
    private final List<JobHistory> histories;
    private final StockPriceControl prices;
    private final OfficialNavControl navs;

    JobOverview(Scheduler scheduler, List<JobHistory> histories, StockPriceControl prices, OfficialNavControl navs) {
        this.scheduler = scheduler;
        this.histories = histories;
        this.prices = prices;
        this.navs = navs;
    }

    public List<JobState> jobs() {
        Map<String, Timing> timings = scheduler.timings();
        Map<String, Pause> pauses = new HashMap<>();
        pauses.put(AdminJob.STOCK_PRICES.name(), prices.currentPause().orElse(null));
        pauses.put(AdminJob.OFFICIAL_NAV.name(), navs.currentPause().orElse(null));
        return Arrays.stream(AdminJob.values()).map(job -> {
            Timing timing = timings.get(job.name());
            JobRun last = newest(job, null);
            JobRun success = last == null || last.status() == Status.SUCCEEDED ? last : newest(job, Status.SUCCEEDED);
            return new JobState(job, job.start(), job.inputs(), timing != null,
                    timing == null ? null : timing.nextAt(), timing == null ? null : timing.lastAt(),
                    timing != null && timing.lastCrashed(), job.pausedWith() != null,
                    job.pausedWith() == null ? null : pauses.get(job.pausedWith()), last,
                    success == null ? null : success.finishedAt());
        }).toList();
    }

    private JobRun newest(AdminJob job, Status status) {
        return histories.stream().filter(history -> history.jobs().contains(job.name()))
                .flatMap(history -> history.latest(Set.of(job.name()), status, 1).stream())
                .findFirst().orElse(null);
    }

    /**
     * Runs of all jobs, newest first. Each module keeps its own, so this reads as many of each as the page could need.
     *
     * @param job    null for all
     * @param status null for all
     */
    public RunPage runs(AdminJob job, Status status, int page, int size) {
        Collection<String> wanted = job == null ? Arrays.stream(AdminJob.values()).map(Enum::name).toList()
                : List.of(job.name());
        int reach = (page + 1) * size;
        List<JobRun> runs = histories.stream()
                .flatMap(history -> history.latest(wanted, status, reach).stream())
                .sorted(Comparator.comparing(JobRun::startedAt).thenComparing(JobRun::id).reversed())
                .skip((long) page * size).limit(size).toList();
        return new RunPage(runs, histories.stream().mapToLong(history -> history.count(wanted, status)).sum());
    }

    List<Summary> summary(Instant since) {
        return histories.stream().flatMap(history -> history.summary(since).stream())
                .sorted(Comparator.comparing(Summary::job)).toList();
    }

    public record RunPage(List<JobRun> runs, long total) {
    }

    /**
     * @param inputs        days that can be given when it is started by hand
     * @param scheduled     false when the job has no schedule, or it is switched off in the configuration
     * @param nextAt        null without a schedule and while the job is running
     * @param lastTriedAt   when the schedule last looked for work since this instance of the application started. Most
     *                      of these looks find nothing to do and leave no run
     * @param crashed       whether that ended with an unexpected error
     * @param pause         null when the schedule is active
     * @param lastRun       null when the job has never run, or keeps no history
     */
    public record JobState(AdminJob job, AdminJob.Start start, Set<String> inputs, boolean scheduled, Instant nextAt,
            Instant lastTriedAt, boolean crashed, boolean canPause, Pause pause, JobRun lastRun,
            Instant lastSuccessAt) {
    }
}
