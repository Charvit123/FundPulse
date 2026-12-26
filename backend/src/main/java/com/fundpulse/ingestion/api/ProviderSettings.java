package com.fundpulse.ingestion.api;

import java.util.List;

/** Says which settings of the data sources are there. It never gives their values. */
public interface ProviderSettings {

    List<Setting> settings();

    /**
     * @param provider the source that needs it
     * @param variable name of the environment variable
     * @param secret   whether the value must be kept in a secret manager
     */
    record Setting(String provider, String variable, boolean secret, State state) {
    }

    enum State {
        SET,
        /** Empty, but the source can work without it. */
        NOT_SET,
        MISSING,
        /** Still the text of the example file. */
        PLACEHOLDER,
        /** The file that it names does not exist or cannot be read. */
        FILE_NOT_READABLE
    }
}
