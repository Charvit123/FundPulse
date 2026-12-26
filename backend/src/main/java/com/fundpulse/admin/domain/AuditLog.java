package com.fundpulse.admin.domain;

import com.fundpulse.admin.persistence.AuditRepository;
import com.fundpulse.shared.api.InvalidInputException;
import com.fundpulse.shared.api.ResourceNotFoundException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

/** Records who changed what. If an entry cannot be written, the action does not happen. */
@Service
public class AuditLog {

    static final String REQUEST_ID = "requestId";

    private final AuditRepository entries;
    private final Clock clock;

    AuditLog(AuditRepository entries, Clock clock) {
        this.entries = entries;
        this.clock = clock;
    }

    /** For a change that belongs to the same transaction. */
    public void done(Actor actor, Action action, String target, Map<String, ?> details) {
        add(actor, action, target, "DONE", details);
    }

    /** For work that takes time or can fail: one entry before it, and one with its outcome. */
    public <T> T around(Actor actor, Action action, String target, Map<String, ?> details, Supplier<T> work,
            Function<T, Outcome> outcome) {
        add(actor, action, target, "STARTED", details);
        T result;
        try {
            result = work.get();
        } catch (InvalidInputException | ResourceNotFoundException e) {
            add(actor, action, target, "REFUSED", Map.of("message", e.getMessage()));
            throw e;
        } catch (RuntimeException e) {
            add(actor, action, target, "ERROR", Map.of());
            throw e;
        }
        Outcome end = outcome.apply(result);
        add(actor, action, target, end.code(), end.runId() == null ? Map.of() : Map.of("runId", end.runId()));
        return result;
    }

    void add(Actor actor, Action action, String target, String outcome, Map<String, ?> details) {
        entries.add(clock.instant(), actor.name(), action.name(), target, outcome, details, MDC.get(REQUEST_ID));
    }

    public List<AuditEntry> list(int page, int size) {
        return entries.list(size, (long) page * size);
    }

    public long count() {
        return entries.count();
    }

    public enum Action {
        SIGN_IN, SIGN_OUT, SAVE_ACCOUNT, DISABLE_ACCOUNT, RUN_JOB, READ_FILE_AGAIN, PAUSE_JOB, RESUME_JOB,
        UPLOAD_ISINS, UPLOAD_PORTFOLIO, RECORD_RIGHTS
    }

    /** @param runId null when nothing was started, or the job keeps no runs */
    public record Outcome(String code, Long runId) {
    }
}
