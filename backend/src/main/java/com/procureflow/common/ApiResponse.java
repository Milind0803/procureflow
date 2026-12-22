package com.procureflow.common;

import java.time.Instant;
import java.util.Map;

/** One response shape for success and failure. */
public record ApiResponse<T>(boolean success, T data, String code, String message,
                             Map<String, String> errors, Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, null, null, Instant.now());
    }

    public static <T> ApiResponse<T> error(String code, String message, Map<String, String> errors) {
        return new ApiResponse<>(false, null, code, message, errors, Instant.now());
    }
}
