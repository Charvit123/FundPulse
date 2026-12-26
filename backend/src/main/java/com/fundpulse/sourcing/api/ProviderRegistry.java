package com.fundpulse.sourcing.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** Every data source with the evidence of its rights, for operators. */
public interface ProviderRegistry {

    List<Entry> all();

    /**
     * Records which rights a source has given. It takes effect at once, although cached answers can be a minute older.
     *
     * @param reviewer the person who has read the evidence
     * @throws com.fundpulse.shared.api.ResourceNotFoundException when there is no such source
     * @throws com.fundpulse.shared.api.InvalidInputException     for invented data, whose rights are fixed
     */
    Change recordRights(String code, Rights rights, String reviewer);

    /**
     * @param inUse    whether the configuration selects it for prices or NAVs. False for other kinds of sources
     * @param reviewer null while nobody has reviewed it, like the date
     */
    record Entry(DataProvider provider, boolean inUse, String evidenceUrl, String reviewer, LocalDate reviewedOn) {
    }

    /**
     * @param endOn       last day of the rights, or null when open-ended
     * @param evidenceUrl address of the contract or permission. Needed with any right
     */
    record Rights(Set<UsageRight> rights, LocalDate endOn, String evidenceUrl) {
    }

    record Change(Entry before, Entry after) {
    }
}
