package com.fundpulse.shared.api;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Keeps an expensive result for a short time. Requests that arrive while it is being worked out wait for the same
 * result, or for the same failure, instead of each starting the work again. A failure is never kept.
 */
public final class SharedResult<T> {

    private final Supplier<T> work;
    private final Duration keepFor;
    private final Clock clock;
    private final AtomicReference<FutureTask<T>> running = new AtomicReference<>();
    private volatile Kept<T> kept;

    public SharedResult(Supplier<T> work, Duration keepFor, Clock clock) {
        this.work = work;
        this.keepFor = keepFor;
        this.clock = clock;
    }

    public T get() {
        Kept<T> last = kept;
        if (last != null && last.isValidAt(clock.instant())) {
            return last.value();
        }
        FutureTask<T> mine = new FutureTask<>(() -> {
            // Another request may have finished the work between the check above and this one's turn.
            Kept<T> justKept = kept;
            if (justKept != null && justKept.isValidAt(clock.instant())) {
                return justKept.value();
            }
            // From the start of the work, so that no figure is served for longer than intended.
            Instant from = clock.instant();
            T value = work.get();
            kept = new Kept<>(value, from, from.plus(keepFor));
            return value;
        });
        FutureTask<T> other = running.compareAndExchange(null, mine);
        if (other != null) {
            return resultOf(other);
        }
        try {
            mine.run();
            return resultOf(mine);
        } finally {
            running.set(null);
        }
    }

    private static <T> T resultOf(FutureTask<T> task) {
        try {
            return task.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw new IllegalStateException(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Interrupted while waiting for a shared result");
        }
    }

    private record Kept<T>(T value, Instant from, Instant until) {

        /** Not when the clock was set back, or the result could stay for much longer than intended. */
        boolean isValidAt(Instant now) {
            return !now.isBefore(from) && now.isBefore(until);
        }
    }
}
