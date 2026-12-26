package com.fundpulse.officialnav.api;

import java.util.List;

public interface OfficialNavWriter {

    /**
     * Stores the usable NAVs of a batch in one transaction. Storing the same batch again changes nothing. A NAV that
     * differs from the stored one of the same day becomes a new revision.
     */
    Result save(NavBatch batch);

    /** Repeated identical rows count once. */
    record Result(int added, int corrected, int unchanged, List<RejectedNav> rejected) {

        public int accepted() {
            return added + corrected + unchanged;
        }
    }
}
