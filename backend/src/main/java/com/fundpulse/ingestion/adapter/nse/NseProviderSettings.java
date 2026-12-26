package com.fundpulse.ingestion.adapter.nse;

import com.fundpulse.ingestion.api.ProviderSettings;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * NSE is the only source with credentials. The settings are read here and not from {@link NseSnapshotSettings}, so that
 * an operator can check them before switching the source on.
 */
@Component
class NseProviderSettings implements ProviderSettings {

    private static final String PROVIDER = "NSE_SNAPSHOT15";
    private static final String PREFIX = "fundpulse.nse-snapshot.";

    private final Environment environment;

    NseProviderSettings(Environment environment) {
        this.environment = environment;
    }

    @Override
    public List<Setting> settings() {
        return List.of(
                new Setting(PROVIDER, "FUNDPULSE_NSE_USERNAME", false, state("username", State.MISSING)),
                new Setting(PROVIDER, "FUNDPULSE_NSE_PRIVATE_KEY_FILE", false, file("private-key-file")),
                new Setting(PROVIDER, "FUNDPULSE_NSE_PRIVATE_KEY_PASSPHRASE", true,
                        state("private-key-passphrase", State.NOT_SET)),
                new Setting(PROVIDER, "FUNDPULSE_NSE_KNOWN_HOSTS_FILE", false, file("known-hosts-file")));
    }

    private State file(String name) {
        State state = state(name, State.MISSING);
        if (state != State.SET) {
            return state;
        }
        try {
            Path path = Path.of(environment.getRequiredProperty(PREFIX + name));
            return Files.isRegularFile(path) && Files.isReadable(path) ? State.SET : State.FILE_NOT_READABLE;
        } catch (InvalidPathException e) {
            return State.FILE_NOT_READABLE;
        }
    }

    private State state(String name, State whenEmpty) {
        String value = environment.getProperty(PREFIX + name, "");
        if (value.isBlank()) {
            return whenEmpty;
        }
        return value.startsWith("REPLACE_WITH") ? State.PLACEHOLDER : State.SET;
    }
}
