package com.fundpulse.shared.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * The body of a successful public response.
 *
 * @param page left out when the data is not a list
 */
public record ApiResponse<T>(T data, @JsonInclude(JsonInclude.Include.NON_NULL) PageInfo page, Meta meta) {

    public static <T> ApiResponse<T> of(T data, Meta meta) {
        return new ApiResponse<>(data, null, meta);
    }

    public static <T> ApiResponse<List<T>> page(List<T> data, PageInfo page, Meta meta) {
        return new ApiResponse<>(data, page, meta);
    }

    /**
     * @param demo           true when any of the data is invented; clients must then show a demo banner
     * @param disclaimerCode the disclaimer that clients must show with the data, or null
     */
    public record Meta(boolean demo, List<Source> sources, String disclaimerCode) {
    }

    /**
     * @param attribution  the credit that must be shown, or null
     * @param delayMinutes the provider's stated delay, or null when it does not apply
     */
    public record Source(String name, String attribution, Long delayMinutes) {
    }
}
