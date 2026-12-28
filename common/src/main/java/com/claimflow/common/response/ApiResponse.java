package com.claimflow.common.response;

import java.util.UUID;

/**
 * DESIGN.md 5절의 공통 응답 형식. 모든 API가 이 포맷으로 응답한다.
 */
public class ApiResponse<T> {

    private final boolean success;
    private final T data;
    private final ErrorDetail error;
    private final String traceId;

    private ApiResponse(boolean success, T data, ErrorDetail error, String traceId) {
        this.success = success;
        this.data = data;
        this.error = error;
        this.traceId = traceId;
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, data, null, newTraceId());
    }

    public static ApiResponse<Void> error(String code, String message) {
        return new ApiResponse<>(false, null, new ErrorDetail(code, message), newTraceId());
    }

    private static String newTraceId() {
        return UUID.randomUUID().toString();
    }

    public boolean isSuccess() {
        return success;
    }

    public T getData() {
        return data;
    }

    public ErrorDetail getError() {
        return error;
    }

    public String getTraceId() {
        return traceId;
    }

    public record ErrorDetail(String code, String message) {
    }
}
