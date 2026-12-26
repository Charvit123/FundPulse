package com.fundpulse.ingestion.adapter.amfi;

import com.fundpulse.ingestion.source.NavSourceException;
import com.fundpulse.ingestion.source.OfficialNavSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * AMFI's public file with the latest NAV of every scheme. AMFI's terms allow personal, non-commercial use only, so
 * the ingestion job calls this only after written permission is recorded.
 */
@Component
@ConditionalOnProperty(name = "fundpulse.official-nav.provider", havingValue = "AMFI")
class AmfiNavSource implements OfficialNavSource {

    private static final Logger log = LoggerFactory.getLogger(AmfiNavSource.class);
    private static final int ATTEMPTS = 4;
    private static final Duration LONGEST_WAIT = Duration.ofMinutes(1);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private final AmfiNavSettings settings;
    /** Redirects are not followed, so that the file can only come from the configured address. */
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(Redirect.NEVER)
            .build();

    AmfiNavSource(AmfiNavSettings settings) {
        this.settings = settings;
    }

    @Override
    public String providerCode() {
        return "AMFI";
    }

    @Override
    public NavFile fetchLatest() {
        HttpResponse<byte[]> response = download();
        byte[] content = response.body();
        AmfiNavFormat.Parsed parsed = AmfiNavFormat.parse(new String(content, StandardCharsets.UTF_8));
        return new NavFile(fileName(), sha256(content), lastModified(response.headers()),
                parsed.records(), parsed.malformed());
    }

    /** Tries again after a temporary failure. A refusal, such as 403 or 404, is final. */
    private HttpResponse<byte[]> download() {
        for (int attempt = 1; ; attempt++) {
            Duration wait = settings.retryDelay().multipliedBy(1L << (attempt - 1));
            String problem;
            Exception cause = null;
            try {
                HttpResponse<byte[]> response = request();
                int status = response.statusCode();
                if (status == 200) {
                    return response;
                }
                problem = "the server answered " + status;
                if (status != 408 && status != 429 && status < 500) {
                    throw new NavSourceException("Could not download the NAV file: " + problem + ".");
                }
                wait = longer(wait, retryAfter(response.headers()));
            } catch (IOException e) {
                problem = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                cause = e;
            }
            if (attempt == ATTEMPTS || wait.compareTo(LONGEST_WAIT) > 0) {
                throw new NavSourceException("Could not download the NAV file after " + attempt + " attempts: "
                        + problem + ".", cause);
            }
            log.warn("NAV download failed on attempt {} of {}: {}", attempt, ATTEMPTS, problem);
            pause(wait);
        }
    }

    /** Waits for the whole body, because the client's own timeout ends once the headers have arrived. */
    private HttpResponse<byte[]> request() throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        BodyHandler<Void> limited = BodyHandlers.ofByteArrayConsumer(part -> part.ifPresent(bytes -> {
            if (content.size() + bytes.length > settings.maxBytes()) {
                throw new NavSourceException("The NAV file is larger than " + settings.maxBytes() + " bytes.");
            }
            content.writeBytes(bytes);
        }));
        CompletableFuture<HttpResponse<byte[]>> answer = http
                .sendAsync(HttpRequest.newBuilder(settings.url()).GET().build(), info -> HttpResponse.BodySubscribers
                        .mapping(limited.apply(info), done -> content.toByteArray()));
        try {
            return answer.get(settings.timeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            answer.cancel(true);
            throw new IOException("no complete answer within " + settings.timeout().toSeconds() + " seconds", e);
        } catch (InterruptedException e) {
            answer.cancel(true);
            Thread.currentThread().interrupt();
            throw new NavSourceException("Interrupted while downloading the NAV file.", e);
        } catch (ExecutionException e) {
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof NavSourceException tooLarge) {
                    throw tooLarge;
                }
            }
            throw e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
        }
    }

    private String fileName() {
        String path = settings.url().getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static Duration longer(Duration a, Duration b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    /** Zero when the server does not say. */
    private static Duration retryAfter(HttpHeaders headers) {
        String value = headers.firstValue("Retry-After").orElse("");
        if (value.matches("\\d{1,9}")) {
            return Duration.ofSeconds(Long.parseLong(value));
        }
        Instant until = httpDate(value);
        return until == null || until.isBefore(Instant.now()) ? Duration.ZERO : Duration.between(Instant.now(), until);
    }

    private static Instant lastModified(HttpHeaders headers) {
        return httpDate(headers.firstValue("Last-Modified").orElse(""));
    }

    private static Instant httpDate(String value) {
        try {
            return ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static void pause(Duration wait) {
        try {
            Thread.sleep(wait.toMillis() + ThreadLocalRandom.current().nextLong(wait.toMillis() / 2 + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NavSourceException("Interrupted while waiting to try again.", e);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
