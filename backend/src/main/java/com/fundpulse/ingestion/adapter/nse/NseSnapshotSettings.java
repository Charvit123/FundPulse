package com.fundpulse.ingestion.adapter.nse;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Connection details for NSE's delayed snapshot service. NSE supplies the user name after it has registered
 * the subscriber's SSH public key and static IP address.
 *
 * @param knownHostsFile     file with NSE's verified host keys; unknown servers are refused
 * @param recordTrailerBytes bytes after each record. NSE's sample code reads a trailer but its document gives no
 *                           size, so this must be checked against the first real file
 * @param series             only these series are kept
 * @param requestGap         shortest time between two requests. NSE's document states no limit, so this is a courtesy
 */
@Validated
@ConditionalOnProperty(name = "fundpulse.market-data.provider", havingValue = "NSE_SNAPSHOT15")
@ConfigurationProperties("fundpulse.nse-snapshot")
record NseSnapshotSettings(
        @NotEmpty List<@NotBlank String> hosts,
        @Min(1) @Max(65535) int port,
        @NotBlank String username,
        @NotNull Path privateKeyFile,
        @DefaultValue("") String privateKeyPassphrase,
        @NotNull Path knownHostsFile,
        @NotBlank String productRoot,
        @Min(0) @Max(64) int recordTrailerBytes,
        @NotEmpty Set<@NotBlank String> series,
        @NotNull Duration timeout,
        @NotNull Duration retryDelay,
        @NotNull Duration requestGap) {

    /** Keeps the passphrase out of logs and error messages. */
    @Override
    public String toString() {
        return "NseSnapshotSettings[hosts=" + hosts + ", port=" + port + ", productRoot=" + productRoot + "]";
    }
}
