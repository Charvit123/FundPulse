package com.fundpulse.officialnav.api;

import java.time.Instant;
import java.util.List;

/** @param publishedAt when the source says it last changed the file, or null */
public record NavBatch(
        String providerCode, List<NavRecord> records, Instant publishedAt, Instant receivedAt, long ingestionRunId) {
}
