package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.model.BookingHold;
import com.example.project_final_cinema.model.BookingConfirmationResult;
import com.example.project_final_cinema.model.Seat;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.BookingApi;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class BookingRepository {
    private final BookingApi api;

    public BookingRepository(BookingApi api) {
        this.api = Objects.requireNonNull(api, "BookingApi không được null.");
    }

    public Call<List<Seat>> getSeatAvailability(String showtimeId,
            RepositoryCallback<List<Seat>> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (!isUuid(showtimeId)) {
            callback.onResult(validation("Mã suất chiếu không hợp lệ."));
            return null;
        }
        Call<List<Seat>> call = api.getSeatAvailability("eq." + showtimeId,
                "row_label.asc,seat_number.asc");
        call.enqueue(new Callback<List<Seat>>() {
            @Override public void onResponse(Call<List<Seat>> request, Response<List<Seat>> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    close(response.errorBody());
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else if (response.body() == null || response.body().contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override public void onFailure(Call<List<Seat>> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    public Call<BookingHold> holdSeats(String showtimeId, List<String> seatIds,
            String clientRequestId, RepositoryCallback<BookingHold> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (!isUuid(showtimeId) || !isUuid(clientRequestId)) {
            callback.onResult(validation("Dữ liệu yêu cầu giữ ghế không hợp lệ."));
            return null;
        }
        if (seatIds == null || seatIds.isEmpty() || seatIds.size() > 8) {
            callback.onResult(validation("Vui lòng chọn từ 1 đến 8 ghế."));
            return null;
        }
        ArrayList<String> cleanIds = new ArrayList<>(seatIds.size());
        for (String seatId : seatIds) {
            if (!isUuid(seatId) || cleanIds.contains(seatId)) {
                callback.onResult(validation("Danh sách ghế không hợp lệ."));
                return null;
            }
            cleanIds.add(seatId);
        }

        Call<BookingHold> call = api.holdSeats(
                new BookingApi.HoldSeatsRequest(showtimeId, cleanIds, clientRequestId));
        call.enqueue(new Callback<BookingHold>() {
            @Override public void onResponse(Call<BookingHold> request, Response<BookingHold> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    callback.onResult(readRpcError(response));
                } else if (response.body() == null || response.body().getBookingId() == null) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override public void onFailure(Call<BookingHold> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    public Call<BookingApi.ReleaseHoldResponse> releaseHold(String bookingId,
            RepositoryCallback<Boolean> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (!isUuid(bookingId)) {
            callback.onResult(validation("Mã đơn đặt vé không hợp lệ."));
            return null;
        }
        Call<BookingApi.ReleaseHoldResponse> call = api.releaseHold(
                new BookingApi.ReleaseHoldRequest(bookingId));
        call.enqueue(new Callback<BookingApi.ReleaseHoldResponse>() {
            @Override public void onResponse(Call<BookingApi.ReleaseHoldResponse> request,
                    Response<BookingApi.ReleaseHoldResponse> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    ApiResult<BookingHold> error = readRpcError(response);
                    callback.onResult(ApiResult.failure(error.getErrorType(), error.getHttpStatus(),
                            error.getMessage()));
                } else if (response.body() == null) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body().isSuccess()));
                }
            }

            @Override public void onFailure(Call<BookingApi.ReleaseHoldResponse> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    public Call<BookingConfirmationResult> confirmDemoPayment(String bookingId, String provider,
            String idempotencyKey,
            RepositoryCallback<BookingConfirmationResult> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (!isUuid(bookingId) || !isUuid(idempotencyKey)) {
            callback.onResult(validation("Dữ liệu thanh toán không hợp lệ."));
            return null;
        }
        String cleanProvider = provider != null ? provider.trim().toUpperCase(Locale.ROOT) : "";
        if (!cleanProvider.equals("VNPAY") && !cleanProvider.equals("MOMO")
                && !cleanProvider.equals("ZALOPAY")) {
            callback.onResult(validation("Vui lòng chọn phương thức thanh toán hợp lệ."));
            return null;
        }
        Call<BookingConfirmationResult> call = api.confirmDemoPayment(
                new BookingApi.DemoPaymentRequest(bookingId, cleanProvider, idempotencyKey));
        call.enqueue(new Callback<BookingConfirmationResult>() {
            @Override public void onResponse(Call<BookingConfirmationResult> request,
                    Response<BookingConfirmationResult> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    ApiResult<BookingHold> error = readRpcError(response);
                    callback.onResult(ApiResult.failure(error.getErrorType(), error.getHttpStatus(),
                            error.getMessage()));
                } else if (response.body() == null || !response.body().isSuccess()
                        || response.body().getTicketIds().isEmpty()) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override public void onFailure(Call<BookingConfirmationResult> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    public static String newClientRequestId() { return UUID.randomUUID().toString(); }

    private static boolean isUuid(String value) {
        if (value == null) return false;
        try { UUID.fromString(value); return true; }
        catch (IllegalArgumentException ignored) { return false; }
    }

    private static <T> ApiResult<T> validation(String message) {
        return ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0, message);
    }

    private static ApiResult<BookingHold> readRpcError(Response<?> response) {
        String message = null;
        ResponseBody body = response.errorBody();
        if (body != null) {
            try {
                JsonObject json = JsonParser.parseString(body.string()).getAsJsonObject();
                if (json.has("hint") && !json.get("hint").isJsonNull()) {
                    message = json.get("hint").getAsString();
                } else if (json.has("message") && !json.get("message").isJsonNull()) {
                    message = json.get("message").getAsString();
                }
            } catch (Exception ignored) {
                // Fall through to the stable HTTP error below.
            } finally {
                close(body);
            }
        }
        if (message == null || message.trim().isEmpty()) {
            return ApiErrorHandler.fromHttp(response.code());
        }
        return ApiResult.failure(ApiResult.ErrorType.HTTP, response.code(), message);
    }

    private static void close(ResponseBody body) { if (body != null) body.close(); }
}
