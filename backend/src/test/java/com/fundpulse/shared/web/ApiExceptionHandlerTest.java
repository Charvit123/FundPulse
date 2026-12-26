package com.fundpulse.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fundpulse.shared.api.ApiResponse.Meta;
import com.fundpulse.shared.api.ApiResponse.Source;
import com.fundpulse.shared.api.ApiResponse;
import com.fundpulse.shared.api.PageInfo;
import com.fundpulse.shared.api.ResourceNotFoundException;
import java.sql.SQLException;
import java.util.List;
import org.hibernate.TransactionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Rules for errors, request IDs and the response body, checked without a database or the full application. */
class ApiExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Example())
            .setControllerAdvice(new ApiExceptionHandler())
            .addFilters(new RequestIdFilter())
            .build();

    @Test
    void reportsAMissingResource() throws Exception {
        mvc.perform(get("/fail/missing").header("X-Request-Id", "abc-12345"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(header().string("X-Request-Id", "abc-12345"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("No fund has this code."))
                .andExpect(jsonPath("$.requestId").value("abc-12345"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bug", "query"})
    void hidesTheCauseOfAnUnexpectedError(String kind) throws Exception {
        mvc.perform(get("/fail/" + kind))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"connection", "transaction", "timeout", "restart", "rollback"})
    void saysThatTheDataIsUnavailableWhenTheDatabaseIs(String kind) throws Exception {
        mvc.perform(get("/fail/" + kind))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void usesTheSameFormatForErrorsRaisedBySpring() throws Exception {
        mvc.perform(post("/fail/missing"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET"))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void replacesAnUnsafeRequestIdAndLeavesNothingBehindOnTheThread() throws Exception {
        String id = mvc.perform(get("/list").header("X-Request-Id", "forged\nline 12345"))
                .andReturn().getResponse().getHeader("X-Request-Id");

        assertThat(id).matches("[0-9a-f-]{36}");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void wrapsDataWithItsSourceAndOnlyListsHaveAPage() throws Exception {
        mvc.perform(get("/list")).andExpect(content().json("""
                {
                  "data": ["a"],
                  "page": {"number": 0, "size": 50, "totalElements": 1},
                  "meta": {
                    "demo": true,
                    "sources": [{"name": "Test", "attribution": null, "delayMinutes": 15}],
                    "disclaimerCode": null
                  }
                }
                """, JsonCompareMode.STRICT));
        mvc.perform(get("/single"))
                .andExpect(jsonPath("$.data").value("a"))
                .andExpect(jsonPath("$.page").doesNotExist());
    }

    /** An inner class, which component scanning skips, so the application tests do not pick it up. */
    @RestController
    class Example {

        private static final Meta META = new Meta(true, List.of(new Source("Test", null, 15L)), null);

        @GetMapping("/list")
        ApiResponse<List<String>> list() {
            return ApiResponse.page(List.of("a"), new PageInfo(0, 50, 1), META);
        }

        @GetMapping("/single")
        ApiResponse<String> single() {
            return ApiResponse.of("a", META);
        }

        @GetMapping("/fail/{kind}")
        String fail(@PathVariable("kind") String kind) {
            throw switch (kind) {
                case "missing" -> new ResourceNotFoundException("No fund has this code.");
                case "connection" -> new CannotGetJdbcConnectionException("secret host");
                case "transaction" -> new CannotCreateTransactionException("secret host");
                case "timeout" -> new QueryTimeoutException("secret query");
                case "restart" -> new UncategorizedSQLException("task", "secret query",
                        new SQLException("terminating connection due to administrator command", "57P01"));
                case "rollback" -> new JpaSystemException(new TransactionException("secret host",
                        new SQLException("Connection is closed")));
                case "query" -> new BadSqlGrammarException("task", "secret query", new SQLException("x", "42601"));
                default -> new IllegalStateException("secret internals");
            };
        }
    }
}
