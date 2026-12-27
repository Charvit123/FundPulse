package com.fundpulse.ingestion.adapter.upstox;

import com.fundpulse.ingestion.api.ProviderSettings;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Read here and not from {@link UpstoxSettings}, so that it can be checked before the source is switched on. */
@Component
class UpstoxProviderSettings implements ProviderSettings {

    private final Environment environment;

    UpstoxProviderSettings(Environment environment) {
        this.environment = environment;
    }

    @Override
    public List<Setting> settings() {
        String token = environment.getProperty("fundpulse.upstox.token", "");
        State state = token.isBlank() ? State.MISSING
                : token.startsWith("REPLACE_WITH") ? State.PLACEHOLDER : State.SET;
        return List.of(new Setting("UPSTOX", "FUNDPULSE_UPSTOX_TOKEN", true, state));
    }
}
