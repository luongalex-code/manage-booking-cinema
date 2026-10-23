package com.example.project_final_cinema.network;

import com.example.project_final_cinema.data.ApiResult;
import com.google.gson.JsonParseException;
import com.google.gson.stream.MalformedJsonException;
import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeoutException;

public final class ApiErrorHandler {
    private ApiErrorHandler() {}

    public static <T> ApiResult<T> fromHttp(int status) {
        String message;
        switch (status) {
            case 400: message = "Yêu cầu không hợp lệ. Kiểm tra tham số và cấu trúc dữ liệu."; break;
            case 401: message = "Không xác thực được. Kiểm tra phiên đăng nhập hoặc API key."; break;
            case 403: message = "Không có quyền truy cập. Kiểm tra quyền và RLS trên Supabase."; break;
            case 404: message = "Không tìm thấy dữ liệu yêu cầu."; break;
            case 429: message = "Quá nhiều yêu cầu. Vui lòng thử lại sau."; break;
            default: message = status >= 500 ? "Máy chủ gặp lỗi. Vui lòng thử lại sau."
                    : "Yêu cầu thất bại (HTTP " + status + ").";
        }
        return ApiResult.failure(ApiResult.ErrorType.HTTP, status, message);
    }

    public static <T> ApiResult<T> fromThrowable(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof JsonParseException || cause instanceof MalformedJsonException
                    || cause instanceof EOFException || cause instanceof IllegalStateException
                    || cause instanceof NumberFormatException) return invalidJson();
            if (cause instanceof SocketTimeoutException || cause instanceof InterruptedIOException
                    || cause instanceof TimeoutException) {
                return ApiResult.failure(ApiResult.ErrorType.TIMEOUT, 0,
                        "Kết nối quá thời gian chờ. Vui lòng thử lại.");
            }
        }
        if (error instanceof IOException) {
            return ApiResult.failure(ApiResult.ErrorType.NETWORK, 0,
                    "Không kết nối được máy chủ. Kiểm tra Internet và thử lại.");
        }
        return ApiResult.failure(ApiResult.ErrorType.UNKNOWN, 0,
                "Không thể xử lý yêu cầu. Vui lòng thử lại.");
    }

    public static <T> ApiResult<T> invalidJson() {
        return ApiResult.failure(ApiResult.ErrorType.PARSE, 0,
                "Dữ liệu máy chủ trả về không đúng định dạng.");
    }
}
