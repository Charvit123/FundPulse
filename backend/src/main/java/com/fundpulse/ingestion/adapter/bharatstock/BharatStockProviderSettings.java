package com.fundpulse.ingestion.adapter.bharatstock;

import com.fundpulse.ingestion.api.ProviderSettings;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Read here and not from {@link BharatStockSettings}, so that it can be checked before the source is switched on. */
@Component
class BharatStockProviderSettings implements ProviderSettings {

    private final Environment environment;

    BharatStockProviderSettings(Environment environment) {
        this.environment = environment;
    }

    @Override
    public List<Setting> settings() {
        String key = environment.getProperty("fundpulse.bharatstock.api-key", "");
        State state = key.isBlank() ? State.MISSING : key.startsWith("REPLACE_WITH") ? State.PLACEHOLDER : State.SET;
        return List.of(new Setting("BHARATSTOCK", "FUNDPULSE_BHARATSTOCK_API_KEY", true, state));
    }
}
