package com.example.project_final_cinema.repository;

import android.content.Context;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.data.dto.BookingHoldStatusDTO;
import com.example.project_final_cinema.data.dto.HoldBookingRequestDTO;
import com.example.project_final_cinema.data.dto.HoldBookingResponseDTO;
import com.example.project_final_cinema.data.dto.PostgrestErrorEnvelope;
import com.example.project_final_cinema.data.dto.ReleaseHoldResponseDTO;
import com.example.project_final_cinema.data.dto.SeatAvailabilityDTO;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.BookingApi;
import com.example.project_final_cinema.session.SessionManager;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class BookingRepository {
    private static final String UUID_REGEX =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private static volatile BookingRepository instance;

    private final BookingApi bookingApi;
    private final SessionManager sessionManager;
    private final Gson gson = new Gson();

    public BookingRepository(BookingApi bookingApi, SessionManager sessionManager) {
        this.bookingApi = Objects.requireNonNull(bookingApi, "BookingApi không được null.");
        this.sessionManager = Objects.requireNonNull(sessionManager, "SessionManager không được null.");
    }

    public BookingRepository(Context context) {
        Context appContext = Objects.requireNonNull(context, "Context không được null.").getApplicationContext();
        ApiClient.initialize(appContext);
        this.bookingApi = ApiClient.createService(BookingApi.class);
        this.sessionManager = SessionManager.getInstance(appContext);
    }

    public static BookingRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (BookingRepository.class) {
                if (instance == null) {
                    instance = new BookingRepository(context);
                }
            }
        }
        return instance;
    }

    public Call<List<SeatAvailabilityDTO>> getSeatAvailability(String showtimeId, RepositoryCallback<List<SeatAvailabilityDTO>> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (showtimeId == null || !showtimeId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0, "Mã suất chiếu phải là UUID hợp lệ."));
            return null;
        }

        String token = sessionManager.getAccessToken();
        String authHeader = (token != null && !token.trim().isEmpty()) ? "Bearer " + token : null;

        Call<List<SeatAvailabilityDTO>> call = bookingApi.getSeatAvailability(authHeader, "eq." + showtimeId, "row_label.asc,seat_number.asc");
        call.enqueue(new Callback<List<SeatAvailabilityDTO>>() {
            @Override
            public void onResponse(Call<List<SeatAvailabilityDTO>> request, Response<List<SeatAvailabilityDTO>> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else if (response.body() == null || response.body().contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override
            public void onFailure(Call<List<SeatAvailabilityDTO>> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    public Call<List<String>> getMyActiveHoldSeats(String showtimeId, RepositoryCallback<List<String>> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        String token = sessionManager.getAccessToken();
        if (token == null || token.trim().isEmpty()) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401, "Chưa đăng nhập."));
            return null;
        }

        Map<String, String> body = new HashMap<>();
        body.put("p_showtime_id", showtimeId);

        Call<List<String>> call = bookingApi.getMyActiveHoldSeats("Bearer " + token, body);
        call.enqueue(new Callback<List<String>>() {
            @Override
            public void onResponse(Call<List<String>> request, Response<List<String>> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else {
                    callback.onResult(response.body() == null || response.body().contains(null) ? ApiErrorHandler.invalidJson() : ApiResult.success(response.body()));
                }
            }

            @Override
            public void onFailure(Call<List<String>> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    public Call<HoldBookingResponseDTO> holdSeatsAndCreateBooking(String showtimeId, List<String> seatIds, String clientRequestId, HoldBookingCallback callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        String token = sessionManager.getAccessToken();
        if (token == null || token.trim().isEmpty()) {
            callback.onError(new HoldBookingError(401, "AUTH_REQUIRED", "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", null, false));
            return null;
        }

        HoldBookingRequestDTO requestDto = new HoldBookingRequestDTO(showtimeId, seatIds, clientRequestId);
        Call<HoldBookingResponseDTO> call = retryCall(bookingApi.holdSeatsAndCreateBooking("Bearer " + token, requestDto));

        enqueueHoldCall(call, callback);
        return call;
    }

    private void enqueueHoldCall(Call<HoldBookingResponseDTO> call, HoldBookingCallback callback) {
        call.enqueue(new Callback<HoldBookingResponseDTO>() {
            @Override public void onResponse(Call<HoldBookingResponseDTO> request, Response<HoldBookingResponseDTO> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    callback.onError(readHoldError(response));
                } else if (response.body() == null || !response.body().isValid()) {
                    callback.onError(new HoldBookingError(200, "INVALID_RESPONSE", "Phản hồi giữ ghế không hợp lệ. Hãy khôi phục yêu cầu cũ.", null, false));
                } else {
                    callback.onSuccess(response.body());
                }
            }
            @Override public void onFailure(Call<HoldBookingResponseDTO> request, Throwable error) {
                if (!request.isCanceled()) callback.onError(new HoldBookingError(0,
                        error instanceof java.io.IOException ? "NETWORK_ERROR" : "INVALID_RESPONSE",
                        "Chưa xác định được kết quả giữ ghế. Vui lòng thử lại cùng yêu cầu.", null,
                        error instanceof java.io.IOException));
            }
        });
    }

    private <T> Call<T> retryCall(Call<T> call) {
        String userId = sessionManager.getUserId();
        return new BookingRetryCall<>(call, () -> userId != null && userId.equals(sessionManager.getUserId()));
    }

    private HoldBookingError readHoldError(Response<?> response) {
        String json = "";
        try (okhttp3.ResponseBody body = response.errorBody()) {
            if (body != null) json = body.string();
        } catch (java.io.IOException ignored) { }
        PostgrestErrorEnvelope envelope = parseErrorEnvelope(json);
        String code = envelope == null ? "" : envelope.getCode();
        boolean retryable = response.code() == 500 && ("40P01".equals(code) || "55P03".equals(code));
        String domain = retryable ? code : envelope == null ? "HTTP_ERROR" : envelope.getMessage();
        String message;
        if (envelope != null && envelope.getHint() != null && !envelope.getHint().trim().isEmpty()) {
            message = envelope.getHint();
        } else if (response.code() == 404) {
            message = "Chức năng giữ ghế chưa được triển khai trên máy chủ (HTTP 404).";
        } else {
            message = ApiErrorHandler.fromHttp(response.code()).getMessage();
        }
        return new HoldBookingError(response.code(), domain, message,
                extractConflictSeats(envelope == null ? null : envelope.getDetails()), retryable);
    }

    public Call<BookingHoldStatusDTO> getBookingHoldStatus(String bookingId, RepositoryCallback<BookingHoldStatusDTO> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        String token = sessionManager.getAccessToken();
        if (token == null || token.trim().isEmpty()) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401, "Chưa đăng nhập."));
            return null;
        }

        Call<BookingHoldStatusDTO> call = bookingApi.getBookingHoldStatus("Bearer " + token, bookingId);
        call.enqueue(new Callback<BookingHoldStatusDTO>() {
            @Override
            public void onResponse(Call<BookingHoldStatusDTO> request, Response<BookingHoldStatusDTO> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else if (response.body() == null || !response.body().isValid() || !bookingId.equalsIgnoreCase(response.body().getBookingId())) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override
            public void onFailure(Call<BookingHoldStatusDTO> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    public Call<ReleaseHoldResponseDTO> releaseSeatHold(String bookingId, RepositoryCallback<ReleaseHoldResponseDTO> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        String token = sessionManager.getAccessToken();
        if (token == null || token.trim().isEmpty()) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401, "Chưa đăng nhập."));
            return null;
        }

        Map<String, String> body = new HashMap<>();
        body.put("p_booking_id", bookingId);

        Call<ReleaseHoldResponseDTO> call = retryCall(bookingApi.releaseSeatHold("Bearer " + token, body));
        call.enqueue(new Callback<ReleaseHoldResponseDTO>() {
            @Override
            public void onResponse(Call<ReleaseHoldResponseDTO> request, Response<ReleaseHoldResponseDTO> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else if (response.body() == null) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override
            public void onFailure(Call<ReleaseHoldResponseDTO> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    private PostgrestErrorEnvelope parseErrorEnvelope(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            return gson.fromJson(json, PostgrestErrorEnvelope.class);
        } catch (Exception e) {
            return null;
        }
    }

    private List<String> extractConflictSeats(String details) {
        if (details == null || details.trim().isEmpty()) return Collections.emptyList();
        try {
            Map<String, Object> map = gson.fromJson(details, new TypeToken<Map<String, Object>>(){}.getType());
            if (map != null && map.containsKey("conflict_seat_ids")) {
                Object listObj = map.get("conflict_seat_ids");
                if (listObj instanceof List) {
                    List<?> rawList = (List<?>) listObj;
                    List<String> res = new ArrayList<>();
                    for (Object item : rawList) {
                        if (item != null) res.add(item.toString());
                    }
                    return res;
                }
            }
        } catch (Exception ignored) {}
        return Collections.emptyList();
    }
}
