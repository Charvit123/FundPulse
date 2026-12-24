package com.fundpulse.shared.api;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Instants are stored in UTC. Trading dates and session times are in Indian Standard Time. */
public final class MarketTime {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private MarketTime() {
    }

    public static LocalDate dateOf(Instant instant) {
        return instant.atZone(IST).toLocalDate();
    }
}
