package com.example.project_final_cinema.repository;

import android.content.Context;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.model.Ticket;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.TicketApi;
import com.example.project_final_cinema.session.SessionManager;
import java.util.List;
import java.util.Objects;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Repository quản lý dữ liệu vé xem phim của người dùng (Task T05 — My Tickets & Ticket Detail).
 *
 * <p>Nguyên tắc bảo mật và phân quyền:
 * <ul>
 *   <li>T05 chỉ READ-ONLY: Không thực hiện INSERT/UPDATE trên bảng bookings, tickets, payments hay check-ins.</li>
 *   <li>RLS phía Supabase (chính sách {@code tickets_read_self}) là ranh giới phân quyền bảo mật duy nhất,
 *       kết hợp kiểm tra phiên đăng nhập hợp lệ (JWT) tại client trước khi gửi request.</li>
 *   <li>Không tạo dữ liệu vé giả, QR code giả hay trạng thái thanh toán giả.</li>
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

        String token = sessionManager.getAccessToken();
        String userId = sessionManager.getUserId();

        if (token == null || token.trim().isEmpty() || userId == null || !userId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                    "Phiên đăng nhập đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại."));
            return null;
        }

        Call<List<Ticket>> call = ticketApi.getMyTickets();
        call.enqueue(new Callback<List<Ticket>>() {
            @Override
            public void onResponse(Call<List<Ticket>> request, Response<List<Ticket>> response) {
                if (request.isCanceled()) return;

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

        String token = sessionManager.getAccessToken();
        String userId = sessionManager.getUserId();

        if (token == null || token.trim().isEmpty() || userId == null || !userId.matches(UUID_REGEX)) {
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
}
