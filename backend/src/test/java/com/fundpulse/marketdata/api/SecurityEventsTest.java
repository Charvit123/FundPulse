package com.fundpulse.marketdata.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.marketdata.api.SecurityEvent.Kind;
import com.fundpulse.marketdata.api.SecurityEvents.Trace;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The ISINs are shortened to letters. */
class SecurityEventsTest {

    private static final LocalDate MARCH = LocalDate.of(2026, 3, 1);
    private static final LocalDate JUNE = LocalDate.of(2026, 6, 1);

    @Test
    void followsSeveralEventsUpToTheDay() {
        SecurityEvents events = events(event("A", Kind.ISIN_CHANGED, MARCH, "B"), event("B", Kind.MERGED, JUNE, "C"));
        assertThat(events.trace("A", MARCH.minusDays(1)).isin()).isEqualTo("A");
        assertThat(events.trace("A", MARCH).isin()).isEqualTo("B");
        Trace trace = events.trace("A", JUNE);
        assertThat(trace.isin()).isEqualTo("C");
        assertThat(trace.passed()).extracting(SecurityEvent::kind).containsExactly(Kind.ISIN_CHANGED, Kind.MERGED);
    }

    @Test
    void keepsADelistedShareUnderItsIsin() {
        Trace trace = events(event("A", Kind.DELISTED, MARCH, null)).trace("A", JUNE);
        assertThat(trace.isin()).isEqualTo("A");
        assertThat(trace.passed()).hasSize(1);
    }

    @Test
    void changesNothingWithoutAnEvent() {
        assertThat(SecurityEvents.NONE.trace("A", JUNE)).isEqualTo(new Trace("A", List.of()));
    }

    @Test
    void endsWhenWrongEntriesFormACircle() {
        SecurityEvents events = events(event("A", Kind.MERGED, MARCH, "B"), event("B", Kind.MERGED, MARCH, "A"));
        assertThat(events.trace("A", JUNE).isin()).isEqualTo("B");
    }

    private static SecurityEvent event(String isin, Kind kind, LocalDate day, String successor) {
        return new SecurityEvent(isin, kind, day, successor, null);
    }

    private static SecurityEvents events(SecurityEvent... events) {
        return new SecurityEvents(Arrays.stream(events).collect(Collectors.groupingBy(SecurityEvent::isin)));
    }
}
