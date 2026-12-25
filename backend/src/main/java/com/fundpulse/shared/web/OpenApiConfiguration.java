package com.fundpulse.shared.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.Arrays;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Describes the API, and adds the standard error response to every operation. */
@Configuration
class OpenApiConfiguration {

    private static final String PROBLEM = "Problem";

    @Bean
    OpenAPI apiDescription() {
        return new OpenAPI().info(new Info().title("FundPulse API").version("v1").description("""
                Public, read-only research data on Indian mutual funds. No account is needed.

                Decimals are strings. Times are UTC instants, and dates are in Indian Standard Time.

                Indicative NAV is an estimate, not the official NAV published by the AMC. It is not a transaction \
                price or a guarantee of the NAV applicable to any purchase or redemption."""));
    }

    @Bean
    OpenApiCustomizer standardErrors() {
        return api -> {
            api.getComponents().addSchemas(PROBLEM, problemSchema());
            if (api.getPaths() == null) {
                return;
            }
            api.getPaths().values().stream()
                    .flatMap(path -> path.readOperations().stream())
                    .forEach(operation -> operation.getResponses().addApiResponse("default", new ApiResponse()
                            .description("Any error")
                            .content(new Content().addMediaType("application/problem+json",
                                    new MediaType().schema(new Schema<>().$ref(PROBLEM))))));
        };
    }

    private static Schema<?> problemSchema() {
        StringSchema code = new StringSchema();
        code.setEnum(Arrays.stream(ErrorCode.values()).map(Enum::name).toList());
        code.setDescription("Stable. The title and detail may be reworded.");
        ObjectSchema field = new ObjectSchema();
        field.addProperty("field", new StringSchema());
        field.addProperty("message", new StringSchema());
        ObjectSchema problem = new ObjectSchema();
        problem.setDescription("RFC 9457 problem details");
        problem.addProperty("title", new StringSchema());
        problem.addProperty("status", new IntegerSchema());
        problem.addProperty("detail", new StringSchema());
        problem.addProperty("code", code);
        problem.addProperty("requestId", new StringSchema().description("Also in the X-Request-Id header"));
        problem.addProperty("errors", new ArraySchema().items(field)
                .description("Only with VALIDATION_FAILED: one entry for each invalid input"));
        problem.setRequired(List.of("status", "code", "requestId"));
        return problem;
    }
}
