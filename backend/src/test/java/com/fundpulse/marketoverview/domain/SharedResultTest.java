package com.fundpulse.marketoverview.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fundpulse.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SharedResultTest {

    private final MutableClock clock = new MutableClock("2026-12-24T05:30:00Z");
    private final AtomicInteger calls = new AtomicInteger();

    @Test
    void keepsTheResultForAShortTime() {
        SharedResult<Integer> result = new SharedResult<>(calls::incrementAndGet, Duration.ofSeconds(30), clock);
        assertThat(result.get()).isEqualTo(1);
        clock.set("2026-12-24T05:30:29Z");
        assertThat(result.get()).isEqualTo(1);
        clock.set("2026-12-24T05:30:30Z");
        assertThat(result.get()).isEqualTo(2);
        clock.set("2026-12-24T05:00:00Z");
        assertThat(result.get()).isEqualTo(3);
    }

    @Test
    void doesNotKeepAFailure() {
        SharedResult<Integer> result = new SharedResult<>(() -> {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalArgumentException("first");
            }
            return calls.get();
        }, Duration.ofSeconds(30), clock);
        assertThatThrownBy(result::get).isInstanceOf(IllegalArgumentException.class).hasMessage("first");
        assertThat(result.get()).isEqualTo(2);
    }

    @Test
    void worksItOutOnceForRequestsAtTheSameTime() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        SharedResult<Integer> result = new SharedResult<>(() -> {
            started.countDown();
            await(finish);
            return calls.incrementAndGet();
        }, Duration.ofSeconds(30), clock);
        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            Future<Integer> first = threads.submit(result::get);
            await(started);
            List<Future<Integer>> others = IntStream.range(0, 7).mapToObj(i -> threads.submit(result::get)).toList();
            finish.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo(1);
            for (Future<Integer> other : others) {
                assertThat(other.get(5, TimeUnit.SECONDS)).isEqualTo(1);
            }
        }
        assertThat(calls).hasValue(1);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
