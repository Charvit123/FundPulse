package com.fundpulse.admin.domain;

import com.fundpulse.shared.api.ScheduledJob;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BinaryOperator;
import java.util.stream.Collectors;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.config.Task;
import org.springframework.scheduling.config.TaskExecutionOutcome;
import org.springframework.scheduling.config.TaskExecutionOutcome.Status;
import org.springframework.stereotype.Component;

/** Reads the state of Spring's scheduler in this instance of the application. */
@Component
class Scheduler {

    private final List<ScheduledTaskHolder> holders;

    Scheduler(List<ScheduledTaskHolder> holders) {
        this.holders = holders;
    }

    /** By job code. A job whose schedule is switched off in the configuration is absent. */
    Map<String, Timing> timings() {
        return holders.stream().map(ScheduledTaskHolder::getScheduledTasks).flatMap(Collection::stream)
                .collect(Collectors.toMap(task -> jobOf(task.getTask()), Scheduler::timing, Timing::merge));
    }

    /** Spring wraps the scheduled method, but the text of the wrapper is still "package.Class.method". */
    static String jobOf(Task task) {
        String name = task.toString();
        int dot = name.lastIndexOf('.');
        try {
            return Arrays.stream(Class.forName(name.substring(0, dot)).getDeclaredMethods())
                    .filter(method -> method.getName().equals(name.substring(dot + 1)))
                    .map(Scheduler::jobOf).filter(Objects::nonNull)
                    .findFirst().orElse(name);
        } catch (ClassNotFoundException | StringIndexOutOfBoundsException e) {
            return name;
        }
    }

    private static String jobOf(Method method) {
        ScheduledJob job = method.getAnnotation(ScheduledJob.class);
        return job == null ? null : job.value();
    }

    private static Timing timing(ScheduledTask task) {
        TaskExecutionOutcome last = task.getTask().getLastExecutionOutcome();
        return new Timing(toSecond(task.nextExecution()), last.executionTime(), last.status() == Status.ERROR);
    }

    /** Spring gives a time just before the real one, so 07:30 would read as 07:29. */
    static Instant toSecond(Instant instant) {
        return instant == null ? null : instant.plusMillis(500).truncatedTo(ChronoUnit.SECONDS);
    }

    /**
     * @param nextAt      null while it is running or when it was cancelled
     * @param lastAt      null when it has not run since the application started
     * @param lastCrashed whether the last start ended with an unexpected error
     */
    record Timing(Instant nextAt, Instant lastAt, boolean lastCrashed) {

        /** A job with several times has a task for each. */
        Timing merge(Timing other) {
            boolean otherIsLater = other.lastAt != null && (lastAt == null || other.lastAt.isAfter(lastAt));
            return new Timing(choose(nextAt, other.nextAt, (a, b) -> a.isBefore(b) ? a : b),
                    otherIsLater ? other.lastAt : lastAt, otherIsLater ? other.lastCrashed : lastCrashed);
        }

        private static Instant choose(Instant a, Instant b, BinaryOperator<Instant> choice) {
            return a == null ? b : b == null ? a : choice.apply(a, b);
        }
    }
}
