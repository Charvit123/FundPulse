package com.fundpulse.admin.domain;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

/**
 * @param target    what it was done to, or null
 * @param outcome   DONE for a change, STARTED for the first entry of a run, and the result for the second
 * @param details   the input, or the values before and after. Null without any
 * @param requestId the same in both entries of a run, and in the server log
 */
public record AuditEntry(long id, Instant at, String actor, String action, String target, String outcome,
        JsonNode details, String requestId) {
}
