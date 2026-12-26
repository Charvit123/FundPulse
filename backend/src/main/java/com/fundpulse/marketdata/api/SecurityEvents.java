package com.fundpulse.marketdata.api;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** @param byIsin only securities that have any */
public record SecurityEvents(Map<String, List<SecurityEvent>> byIsin) {

    public static final SecurityEvents NONE = new SecurityEvents(Map.of());

    /** Follows an ISIN to the one that was valid on a day. Without a recorded event it stays as it is. */
    public Trace trace(String isin, LocalDate day) {
        List<SecurityEvent> passed = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String current = isin;
        // A wrong entry could lead back to an ISIN that was already passed.
        while (current != null && seen.add(current)) {
            String next = null;
            for (SecurityEvent event : byIsin.getOrDefault(current, List.of())) {
                if (event.effectiveOn().isAfter(day) || seen.contains(event.successorIsin())) {
                    continue;
                }
                passed.add(event);
                next = event.successorIsin() == null ? next : event.successorIsin();
            }
            if (next == null) {
                break;
            }
            current = next;
        }
        return new Trace(current, List.copyOf(passed));
    }

    /** @param passed the events up to the day, in the order of the ISINs */
    public record Trace(String isin, List<SecurityEvent> passed) {
    }
}
