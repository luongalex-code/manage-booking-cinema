package com.example.project_final_cinema.repository;

import android.content.Context;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.data.ServerClock;
import com.example.project_final_cinema.model.Ticket;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.TicketApi;
import com.example.project_final_cinema.session.SessionManager;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Objects;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Repository quản lý dữ liệu vé xem phim của người dùng.
 *
 * <p>Nguyên tắc bảo mật và phân quyền:
 * <ul>
 *   <li>Đọc vé qua RLS và chỉ hủy vé thông qua RPC transaction phía server.</li>
 *   <li>RLS phía Supabase (chính sách {@code tickets_read_self}) là ranh giới phân quyền bảo mật duy nhất,
 *       kết hợp kiểm tra phiên đăng nhập hợp lệ (JWT) tại client trước khi gửi request.</li>
 *   <li>Không thao tác thanh toán và không tạo QR code giả.</li>
 * </ul>
 */
public final class TicketRepository {
    private static final String UUID_REGEX =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private static volatile TicketRepository instance;

    private final TicketApi ticketApi;
    private final SessionManager sessionManager;

    public TicketRepository(TicketApi ticketApi, SessionManager sessionManager) {
        this.ticketApi = Objects.requireNonNull(ticketApi, "TicketApi không được null.");
        this.sessionManager = Objects.requireNonNull(sessionManager, "SessionManager không được null.");
    }

    public TicketRepository(Context context) {
        Context appContext = Objects.requireNonNull(context, "Context không được null.").getApplicationContext();
        ApiClient.initialize(appContext);
        this.ticketApi = ApiClient.createService(TicketApi.class);
        this.sessionManager = SessionManager.getInstance(appContext);
    }

    public static TicketRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (TicketRepository.class) {
                if (instance == null) {
                    instance = new TicketRepository(context);
                }
            }
        }
        return instance;
    }

    /**
     * Lấy danh sách vé đã đặt của tài khoản hiện tại trong phiên đăng nhập.
     *
     * <p>Xử lý các trường hợp:
     * <ul>
     *   <li>Chưa đăng nhập / phiên hết hạn → trả về lỗi HTTP 401.</li>
     *   <li>Danh sách rỗng (chưa mua vé) → trả về {@link ApiResult#success(Object)} với danh sách rỗng để UI hiển thị Empty State.</li>
     *   <li>Lỗi quyền RLS → trả về lỗi HTTP 403.</li>
     *   <li>Lỗi mạng / timeout / parse JSON → trả về typed error tương ứng từ {@link ApiErrorHandler}.</li>
     * </ul>
     *
     * @param callback Callback nhận kết quả danh sách vé
     * @return Call handle để hỗ trợ hủy request khi ViewModel onCleared
     */
    public Call<List<Ticket>> getMyTickets(RepositoryCallback<List<Ticket>> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");

        String userId = sessionManager.getUserId();

        if (!sessionManager.hasSession() || userId == null || !userId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                    "Phiên đăng nhập đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại."));
            return null;
        }

        Call<List<Ticket>> call = ticketApi.getMyTickets();
        call.enqueue(new Callback<List<Ticket>>() {
            @Override
            public void onResponse(Call<List<Ticket>> request, Response<List<Ticket>> response) {
                if (request.isCanceled()) return;
                ServerClock.update(response.headers().get("Date"));

                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    if (response.code() == 401) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                                "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."));
                    } else if (response.code() == 403) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 403,
                                "Bạn không có quyền truy cập danh sách vé này."));
                    } else {
                        callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                    }
                    return;
                }

                List<Ticket> body = response.body();
                if (body == null || body.contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                    return;
                }

                callback.onResult(ApiResult.success(body));
            }

            @Override
            public void onFailure(Call<List<Ticket>> request, Throwable error) {
                if (!request.isCanceled()) {
                    callback.onResult(ApiErrorHandler.fromThrowable(error));
                }
            }
        });

        return call;
    }

    /**
     * Lấy thông tin chi tiết một vé theo ID.
     *
     * <p>Xử lý các trường hợp:
     * <ul>
     *   <li>Chưa đăng nhập / phiên hết hạn → trả về lỗi HTTP 401.</li>
     *   <li>Mã vé không đúng chuẩn UUID → trả về lỗi VALIDATION.</li>
     *   <li>Vé không tồn tại hoặc không thuộc tài khoản hiện tại (RLS chặn) → trả về lỗi HTTP 404.</li>
     *   <li>Lỗi quyền RLS → trả về lỗi HTTP 403.</li>
     *   <li>Lỗi mạng / timeout / parse JSON → trả về typed error tương ứng.</li>
     * </ul>
     *
     * @param ticketId UUID của vé cần lấy chi tiết
     * @param callback Callback nhận kết quả chi tiết vé
     * @return Call handle để hỗ trợ hủy request khi ViewModel onCleared
     */
    public Call<List<Ticket>> getTicketById(String ticketId, RepositoryCallback<Ticket> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");

        String userId = sessionManager.getUserId();

        if (!sessionManager.hasSession() || userId == null || !userId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                    "Phiên đăng nhập đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại."));
            return null;
        }

        if (ticketId == null || !ticketId.trim().matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Mã vé phải là định dạng UUID hợp lệ."));
            return null;
        }

        Call<List<Ticket>> call = ticketApi.getTicketById("eq." + ticketId.trim());
        call.enqueue(new Callback<List<Ticket>>() {
            @Override
            public void onResponse(Call<List<Ticket>> request, Response<List<Ticket>> response) {
                if (request.isCanceled()) return;
                ServerClock.update(response.headers().get("Date"));

                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    if (response.code() == 401) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                                "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."));
                    } else if (response.code() == 403) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 403,
                                "Bạn không có quyền truy cập thông tin vé này."));
                    } else {
                        callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                    }
                    return;
                }

                List<Ticket> body = response.body();
                if (body == null || body.contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                    return;
                }

                if (body.isEmpty()) {
                    callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 404,
                            "Không tìm thấy vé hoặc bạn không có quyền xem vé này."));
                    return;
                }

                callback.onResult(ApiResult.success(body.get(0)));
            }

            @Override
            public void onFailure(Call<List<Ticket>> request, Throwable error) {
                if (!request.isCanceled()) {
                    callback.onResult(ApiErrorHandler.fromThrowable(error));
                }
            }
        });

        return call;
    }

    public Call<List<Ticket>> getTicketsByBooking(String bookingId,
            RepositoryCallback<List<Ticket>> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (bookingId == null || !bookingId.trim().matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Mã đơn đặt vé không hợp lệ."));
            return null;
        }
        Call<List<Ticket>> call = ticketApi.getTicketsByBooking("eq." + bookingId.trim());
        call.enqueue(new Callback<List<Ticket>>() {
            @Override public void onResponse(Call<List<Ticket>> request, Response<List<Ticket>> response) {
                if (request.isCanceled()) return;
                ServerClock.update(response.headers().get("Date"));
                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else if (response.body() == null || response.body().contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else if (response.body().isEmpty()) {
                    callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 404,
                            "Không tìm thấy đơn vé hoặc bạn không có quyền xem."));
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override public void onFailure(Call<List<Ticket>> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    public Call<TicketApi.CancelBookingResponse> cancelConfirmedBooking(String bookingId,
            RepositoryCallback<TicketApi.CancelBookingResponse> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        String userId = sessionManager.getUserId();
        if (!sessionManager.hasSession() || userId == null || !userId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                    "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."));
            return null;
        }
        if (bookingId == null || !bookingId.trim().matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Mã đơn đặt vé không hợp lệ."));
            return null;
        }
        Call<TicketApi.CancelBookingResponse> call = ticketApi.cancelConfirmedBooking(
                new TicketApi.CancelBookingRequest(bookingId.trim()));
        call.enqueue(new Callback<TicketApi.CancelBookingResponse>() {
            @Override public void onResponse(Call<TicketApi.CancelBookingResponse> request,
                    Response<TicketApi.CancelBookingResponse> response) {
                if (request.isCanceled()) return;
                ServerClock.update(response.headers().get("Date"));
                if (!response.isSuccessful()) {
                    callback.onResult(rpcError(response));
                } else if (response.body() == null || !response.body().isSuccess()) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override public void onFailure(Call<TicketApi.CancelBookingResponse> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
        return call;
    }

    private static <T> ApiResult<T> rpcError(Response<?> response) {
        String message = null;
        ResponseBody body = response.errorBody();
        if (body != null) {
            try {
                JsonObject json = JsonParser.parseString(body.string()).getAsJsonObject();
                if (json.has("hint") && !json.get("hint").isJsonNull()) message = json.get("hint").getAsString();
                else if (json.has("message") && !json.get("message").isJsonNull()) message = json.get("message").getAsString();
            } catch (Exception ignored) {
                // Use generic HTTP message below.
            } finally {
                body.close();
            }
        }
        if (message == null || message.trim().isEmpty()) return ApiErrorHandler.fromHttp(response.code());
        return ApiResult.failure(ApiResult.ErrorType.HTTP, response.code(), message);
    }
}
