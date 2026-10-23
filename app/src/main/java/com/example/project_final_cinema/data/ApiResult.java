package com.example.project_final_cinema.data;

public final class ApiResult<T> {
    public enum ErrorType { HTTP, NETWORK, TIMEOUT, PARSE, VALIDATION, UNKNOWN }
    private final T data;
    private final ErrorType errorType;
    private final int httpStatus;
    private final String message;

    private ApiResult(T data, ErrorType errorType, int httpStatus, String message) {
        this.data = data;
        this.errorType = errorType;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public static <T> ApiResult<T> success(T data) {
        return new ApiResult<>(data, null, 0, null);
    }

    public static <T> ApiResult<T> failure(ErrorType type, int status, String message) {
        if (type == null) throw new IllegalArgumentException("ErrorType không được null.");
        return new ApiResult<>(null, type, status, message);
    }

    public boolean isSuccess() { return errorType == null; }
    public T getData() { return data; }
    public ErrorType getErrorType() { return errorType; }
    public int getHttpStatus() { return httpStatus; }
    public String getMessage() { return message; }
}
