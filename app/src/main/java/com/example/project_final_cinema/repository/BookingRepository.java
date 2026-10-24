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
            callback.onResult(ApiResult.success(Collections.emptyList()));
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
                    callback.onResult(ApiResult.success(Collections.emptyList()));
                } else {
                    callback.onResult(ApiResult.success(response.body() != null ? response.body() : Collections.emptyList()));
                }
            }

            @Override
            public void onFailure(Call<List<String>> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiResult.success(Collections.emptyList()));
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
        Call<HoldBookingResponseDTO> call = bookingApi.holdSeatsAndCreateBooking("Bearer " + token, requestDto);

        enqueueHoldCall(call, callback, 1);
        return call;
    }

    private void enqueueHoldCall(Call<HoldBookingResponseDTO> call, HoldBookingCallback callback, int attempt) {
        call.enqueue(new Callback<HoldBookingResponseDTO>() {
            @Override
            public void onResponse(Call<HoldBookingResponseDTO> request, Response<HoldBookingResponseDTO> response) {
                if (request.isCanceled()) return;

                if (!response.isSuccessful()) {
                    String errorJson = "";
                    try {
                        if (response.errorBody() != null) {
                            errorJson = response.errorBody().string();
                        }
                    } catch (Exception ignored) {}

                    PostgrestErrorEnvelope envelope = parseErrorEnvelope(errorJson);
                    int status = response.code();
                    String code = envelope != null && envelope.getCode() != null ? envelope.getCode() : "";
                    String domainMessage = envelope != null && envelope.getMessage() != null ? envelope.getMessage() : "";
                    String hint = envelope != null && envelope.getHint() != null ? envelope.getHint() : "Đã có lỗi xảy ra. Vui lòng thử lại.";
                    List<String> conflictSeatIds = extractConflictSeats(envelope != null ? envelope.getDetails() : null);

                    boolean retryable = "40P01".equalsIgnoreCase(code) || "55P03".equalsIgnoreCase(code);

                    if (retryable && attempt < 3) {
                        try {
                            Thread.sleep(attempt == 1 ? 50 : 150);
                        } catch (InterruptedException ignored) {}
                        enqueueHoldCall(call.clone(), callback, attempt + 1);
                        return;
                    }

                    callback.onError(new HoldBookingError(status, domainMessage, hint, conflictSeatIds, retryable));
                } else {
                    HoldBookingResponseDTO body = response.body();
                    if (body == null) {
                        callback.onError(new HoldBookingError(200, "INVALID_RESPONSE", "Phản hồi từ máy chủ không hợp lệ.", null, false));
                    } else {
                        callback.onSuccess(body);
                    }
                }
            }

            @Override
            public void onFailure(Call<HoldBookingResponseDTO> request, Throwable error) {
                if (request.isCanceled()) return;
                if (attempt < 3) {
                    try {
                        Thread.sleep(attempt == 1 ? 50 : 150);
                    } catch (InterruptedException ignored) {}
                    enqueueHoldCall(call.clone(), callback, attempt + 1);
                } else {
                    callback.onError(new HoldBookingError(0, "NETWORK_ERROR", "Lỗi kết nối mạng. Vui lòng kiểm tra đường truyền và thử lại.", null, true));
                }
            }
        });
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
                } else if (response.body() == null) {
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

        Call<ReleaseHoldResponseDTO> call = bookingApi.releaseSeatHold("Bearer " + token, body);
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
