package com.moglix.gateway.common;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        String code,
        String message,
        T data,
        Instant timestamp,
        String requestId
) {
    public static <T> ApiResponse<T> ok(String code, String message, T data, String requestId) {
        return new ApiResponse<>(true, code, message, data, Instant.now(), requestId);
    }

    public static <T> ApiResponse<T> error(String code, String message, T data, String requestId) {
        return new ApiResponse<>(false, code, message, data, Instant.now(), requestId);
    }
}
