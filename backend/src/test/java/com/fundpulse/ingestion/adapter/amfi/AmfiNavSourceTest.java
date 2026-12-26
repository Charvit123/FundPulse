package com.fundpulse.ingestion.adapter.amfi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fundpulse.ingestion.adapter.amfi.NavServer.Answer;
import com.fundpulse.ingestion.source.NavSourceException;
import com.fundpulse.ingestion.source.OfficialNavSource.NavFile;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Real HTTP against a local server. AMFI is never contacted. */
class AmfiNavSourceTest {

    private static final String FILE = NavServer.file("900101;-;-;Demo Fund;;;10.5;24-Dec-2026");

    private NavServer server;

    @BeforeEach
    void start() throws Exception {
        server = new NavServer();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void readsTheFileWithItsChecksumAndTime() {
        server.answer(new Answer(200, FILE, Map.of("Last-Modified", "Thu, 24 Dec 2026 16:30:00 GMT"), false));

        NavFile file = fetch();

        assertThat(file.name()).isEqualTo("NAVAll.txt");
        assertThat(file.sha256()).hasSize(64);
        assertThat(file.publishedAt()).isEqualTo(Instant.parse("2026-12-24T16:30:00Z"));
        assertThat(file.records()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {408, 429, 500, 503})
    void triesAgainAfterATemporaryFailure(int status) {
        server.answer(Answer.status(status), Answer.status(status), Answer.ok(FILE));

        assertThat(fetch().records()).hasSize(1);
        assertThat(fetch().publishedAt()).isNull();
        assertThat(server.requests()).isEqualTo(4);
    }

    @Test
    void givesUpAfterFourAttempts() {
        server.answer(Answer.status(503));

        assertThatThrownBy(this::fetch).isInstanceOf(NavSourceException.class)
                .hasMessage("Could not download the NAV file after 4 attempts: the server answered 503.");
        assertThat(server.requests()).isEqualTo(4);
    }

    /** A redirect could lead to another host, so it is a refusal too. */
    @ParameterizedTest
    @CsvSource({"302", "403", "404"})
    void doesNotRepeatARefusedRequest(int status) {
        server.answer(new Answer(status, "", Map.of("Location", "http://127.0.0.1:1/"), false));

        assertThatThrownBy(this::fetch).hasMessageContaining("answered " + status);
        assertThat(server.requests()).isEqualTo(1);
    }

    @Test
    void waitsAsLongAsTheServerAsksButNotForever() {
        server.answer(new Answer(503, "", Map.of("Retry-After", "1"), false), Answer.ok(FILE));
        long start = System.nanoTime();
        fetch();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofSeconds(1));

        server.answer(new Answer(503, "", Map.of("Retry-After", "3600"), false));
        assertThatThrownBy(this::fetch).hasMessageContaining("after 1 attempts");
    }

    @Test
    void stopsWaitingForAServerThatStopsSending() {
        server.answer(new Answer(200, "", Map.of(), true), Answer.ok(FILE));

        assertThat(fetch().records()).hasSize(1);
        assertThat(server.requests()).isEqualTo(2);
    }

    @Test
    void refusesAnUnreachableServerAndATooLargeFile() {
        server.answer(Answer.ok(FILE + "x".repeat(5_000)));
        assertThatThrownBy(this::fetch).hasMessage("The NAV file is larger than 4000 bytes.");
        assertThat(server.requests()).isEqualTo(1);

        server.close();
        assertThatThrownBy(this::fetch).hasMessageContaining("after 4 attempts");
    }

    @Test
    void allowsPlainHttpOnlyOnThisMachine() {
        assertThat(settings("https://portal.amfiindia.com/spages/NAVAll.txt").isSecure()).isTrue();
        assertThat(settings("http://portal.amfiindia.com/spages/NAVAll.txt").isSecure()).isFalse();
        assertThat(settings("file:///etc/passwd").isSecure()).isFalse();
    }

    private NavFile fetch() {
        return new AmfiNavSource(settings(server.url())).fetchLatest();
    }

    private static AmfiNavSettings settings(String url) {
        return new AmfiNavSettings(URI.create(url), Duration.ofMillis(700), Duration.ofMillis(5), 4_000);
    }
}
