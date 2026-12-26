package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** The whole application over HTTP: health, API description, error format and database access. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestDatabase.class)
class FoundationIntegrationTest {

    @LocalServerPort
    int port;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    EntityManager entities;
    @Autowired
    TransactionTemplate transaction;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void reportsHealthWithoutDetails() throws Exception {
        for (String path : List.of("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness")) {
            HttpResponse<String> response = send("GET", path);
            assertThat(response.statusCode()).as(path).isEqualTo(200);
            assertThat(this.<String>read(response, "$.status")).isEqualTo("UP");
            assertThat(response.body()).doesNotContain("PostgreSQL", "components");
        }
    }

    @Test
    void describesThePublicApiAndItsErrors() throws Exception {
        HttpResponse<String> response = send("GET", "/v3/api-docs");

        assertThat(this.<String>read(response, "$.info.title")).isEqualTo("FundPulse API");
        assertThat(this.<Map<String, Object>>read(response, "$.paths").keySet())
                .isNotEmpty().allMatch(path -> path.startsWith("/api/v1/"));
        assertThat(this.<String>read(response, "$.paths['/api/v1/market-data/status'].get.responses.default"
                + ".content['application/problem+json'].schema['$ref']")).isEqualTo("#/components/schemas/Problem");
        assertThat(this.<List<String>>read(response, "$.components.schemas.Problem.properties.code.enum"))
                .contains("VALIDATION_FAILED");
        assertThat(send("GET", "/swagger-ui/index.html").statusCode()).isEqualTo(200);
    }

    @Test
    void namesEachInvalidInput() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/market-data/prices?size=101&symbols=bad!");

        assertProblem(response, 400, "VALIDATION_FAILED");
        assertThat(this.<List<String>>read(response, "$.errors[*].field")).containsExactlyInAnyOrder("size", "symbols");
        assertThat(this.<String>read(response, "$.detail"))
                .contains("size must be less than or equal to 100.", "symbols must be an upper-case stock symbol.");

        HttpResponse<String> wrongType = send("GET", "/api/v1/market-data/prices?page=first");
        assertProblem(wrongType, 400, "VALIDATION_FAILED");
        assertThat(this.<String>read(wrongType, "$.detail")).isEqualTo("page has the wrong type.");
    }

    @Test
    void refusesEverythingThatIsNotAPublicReadInTheStandardFormat() throws Exception {
        assertProblem(send("POST", "/api/v1/market-data/prices"), 403, "ACCESS_DENIED");
        assertProblem(send("GET", "/api/v1/admin/runs"), 401, "SIGN_IN_REQUIRED");
        assertProblem(send("GET", "/actuator/env"), 403, "ACCESS_DENIED");
        assertProblem(send("GET", "/api/v1/market-data/unknown"), 404, "NOT_FOUND");
    }

    @Test
    void usesTheStandardFormatWhenTheAddressIsRejectedBeforeSpringMvc() throws Exception {
        assertProblem(send("GET", "/api/v1/market-data;x=1/status"), 400, "INVALID_REQUEST");
    }

    @Test
    void refusesAnAddressThatIsNotUtf8() throws Exception {
        for (String path : new String[] {"/api/v1/funds?search=%ED%A0%80", "/api/v1/market-data/prices?page=%FF"}) {
            assertProblem(send("GET", path), 400, "INVALID_REQUEST");
        }
    }

    /** Prices are written with SQL and other modules may use JPA, so both must share one transaction. */
    @Test
    void jpaAndSqlShareATransaction() {
        String name = transaction.execute(status -> {
            jdbc.sql("""
                    INSERT INTO data_provider (code, name, synthetic, declared_delay_minutes)
                    VALUES ('TX_TEST', 'Only in this transaction', TRUE, 0)
                    """).update();
            status.setRollbackOnly();
            return (String) entities.createNativeQuery("SELECT name FROM data_provider WHERE code = 'TX_TEST'")
                    .getSingleResult();
        });

        assertThat(name).isEqualTo("Only in this transaction");
        assertThat(jdbc.sql("SELECT count(*) FROM data_provider WHERE code = 'TX_TEST'").query(Long.class).single())
                .isZero();
    }

    private void assertProblem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("application/problem+json"));
        assertThat(this.<String>read(response, "$.code")).isEqualTo(code);
        assertThat(this.<Integer>read(response, "$.status")).isEqualTo(status);
        assertThat(this.<String>read(response, "$.requestId"))
                .isEqualTo(response.headers().firstValue("X-Request-Id").orElseThrow());
    }

    private <T> T read(HttpResponse<String> response, String path) {
        return JsonPath.read(response.body(), path);
    }

    private HttpResponse<String> send(String method, String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build(), HttpResponse.BodyHandlers.ofString());
    }
}
