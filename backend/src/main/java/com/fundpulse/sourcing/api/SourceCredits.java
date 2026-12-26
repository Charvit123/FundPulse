package com.fundpulse.sourcing.api;

import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.shared.api.ApiResponse.Source;
import java.util.List;

/** Describes the sources of a public response. */
public final class SourceCredits {

    private SourceCredits() {
    }

    public static Meta meta(List<DataProvider> sources) {
        return new Meta(
                sources.stream().anyMatch(DataProvider::synthetic),
                sources.stream().map(source -> new Source(source.name(), source.attribution(),
                        source.declaredDelay() == null ? null : source.declaredDelay().toMinutes())).toList(),
                null);
    }
}
