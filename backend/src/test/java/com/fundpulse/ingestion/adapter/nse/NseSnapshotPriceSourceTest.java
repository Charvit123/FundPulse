package com.fundpulse.ingestion.adapter.nse;

import static com.fundpulse.ingestion.adapter.nse.NseFiles.daily;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.file;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.gzip;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.price;
import static com.fundpulse.ingestion.adapter.nse.NseFiles.security;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fundpulse.ingestion.source.PriceConnectionException;
import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.DailyPriceRecord;
import com.fundpulse.marketdata.api.PriceRecord;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NseSnapshotPriceSourceTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-24");

    @TempDir
    Path directory;
    private NseServer server;

    @BeforeEach
    void start() throws Exception {
        server = new NseServer(directory);
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
    }

    @Test
    void readsTheLatestSecuritiesAndPriceFilesInNumberOrder() throws Exception {
        server.put("CM30/SECURITY/December232026/Securities.dat",
                file(security(1, "ABC", "EQ", "ABC LTD"), security(2, "BOND", "GB", "A BOND")));
        server.put("CM30/DATA/December242026/10.mkt.gz", gzip(price(1, "2026-12-24T09:24", 10_100, 1)));
        server.put("CM30/DATA/December242026/9.mkt.gz",
                gzip(file(price(1, "2026-12-24T09:23", 10_000, 1), price(2, "2026-12-24T09:23", 500, 1))));
        server.put("CM30/DATA/December242026/9.ind.gz", gzip(new byte[0]));

        try (PriceSession session = source(server.knownHosts(), server.port()).open(Set.of())) {
            assertThat(session.securities(TODAY).publishedOn()).isEqualTo("2026-12-23");
            assertThat(session.priceFiles(TODAY, Instant.now())).containsExactly("9.mkt.gz", "10.mkt.gz");
            assertThat(session.read(TODAY, "9.mkt.gz").prices()).extracting(PriceRecord::token).containsExactly("1");
            assertThat(session.priceFiles(TODAY.plusDays(1), Instant.now())).isEmpty();
        }
    }

    @Test
    void readsTheEndOfDayFileOfADay() throws Exception {
        server.put("CM30/BHAVCOPY/December242026/CMBhavcopy_24122026.txt",
                file(daily("ABC", "EQ", "2.00", "1.00", "1.00", "2.00", "1.00", 5),
                        daily("BOND", "GB", "2.00", "1.00", "1.00", "2.00", "1.00", 5)));

        try (PriceSession session = source(server.knownHosts(), server.port()).open(Set.of())) {
            var file = session.dailyPrices(TODAY).orElseThrow();
            assertThat(file.name()).isEqualTo("CMBhavcopy_24122026.txt");
            assertThat(file.sha256()).hasSize(64);
            assertThat(file.prices()).extracting(DailyPriceRecord::symbol).containsExactly("ABC");
            assertThat(session.dailyPrices(TODAY.minusDays(1))).isEmpty();
        }
    }

    @Test
    void saysWhenTheConnectionWasLost() throws Exception {
        try (PriceSession session = source(server.knownHosts(), server.port()).open(Set.of())) {
            server.dropConnections();
            assertThatThrownBy(() -> session.priceFiles(TODAY, Instant.now()))
                    .isInstanceOf(PriceConnectionException.class);
        }
    }

    @Test
    void waitsBetweenRequests() throws Exception {
        try (PriceSession session = source(server.knownHosts(), server.port(), Duration.ofMillis(100)).open(Set.of())) {
            long start = System.nanoTime();
            for (int request = 0; request < 4; request++) {
                session.priceFiles(TODAY, Instant.now());
            }
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(300));
        }
    }

    @Test
    void refusesAServerThatIsNotInKnownHosts() throws Exception {
        Path empty = Files.createFile(directory.resolve("empty"));

        assertThatThrownBy(() -> source(empty, server.port()).open(Set.of()))
                .isInstanceOf(PriceSourceException.class).hasMessageContaining("HostKey");
    }

    @Test
    void reportsAnUnreachableServer() throws Exception {
        int unusedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            unusedPort = socket.getLocalPort();
        }
        assertThatThrownBy(() -> source(server.knownHosts(), unusedPort).open(Set.of()))
                .isInstanceOf(PriceSourceException.class).hasMessageContaining("Could not connect");
    }

    private NseSnapshotPriceSource source(Path knownHosts, int port) {
        return source(knownHosts, port, Duration.ZERO);
    }

    private NseSnapshotPriceSource source(Path knownHosts, int port, Duration requestGap) {
        return new NseSnapshotPriceSource(new NseSnapshotSettings(List.of("127.0.0.1"), port, "subscriber",
                server.privateKey(), "", knownHosts, "/CM30", 0, Set.of("EQ"), Duration.ofSeconds(5),
                Duration.ofMillis(1), requestGap));
    }
}
