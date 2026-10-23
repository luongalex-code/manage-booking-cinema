package com.example.project_final_cinema.repository;

import android.content.Context;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.model.Profile;
import com.example.project_final_cinema.model.ProfileUpdateRequest;
import com.example.project_final_cinema.model.UserRole;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.ProfileApi;
import com.example.project_final_cinema.session.SessionManager;
import java.util.List;
import java.util.Objects;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Repository quản lý dữ liệu hồ sơ cá nhân (Task T04 — Profile).
 *
 * <p>Nguyên tắc bảo mật và phân quyền:
 * <ul>
 *   <li>JWT / RLS phía Supabase là ranh giới phân quyền duy nhất (chính sách {@code profile_read_self}
 *       và {@code profile_edit_self}). Không tin cậy UUID truyền từ Intent.</li>
 *   <li>Chỉ được phép cập nhật các cột {@code (full_name, phone_e164, avatar_path)}.
 *       Email và vai trò (role) là chỉ đọc, không được phép chỉnh sửa từ client.</li>
 *   <li>Không sử dụng service_role key hoặc secret key trên ứng dụng Android.</li>
 * </ul>
 */
public final class ProfileRepository {
    private static final String UUID_REGEX =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private static volatile ProfileRepository instance;

    private final ProfileApi profileApi;
    private final SessionManager sessionManager;
    private final AuthRepository authRepository;

    public ProfileRepository(ProfileApi profileApi, SessionManager sessionManager, AuthRepository authRepository) {
        this.profileApi = Objects.requireNonNull(profileApi, "ProfileApi không được null.");
        this.sessionManager = Objects.requireNonNull(sessionManager, "SessionManager không được null.");
        this.authRepository = Objects.requireNonNull(authRepository, "AuthRepository không được null.");
    }

    public ProfileRepository(ProfileApi profileApi, SessionManager sessionManager) {
        this.profileApi = Objects.requireNonNull(profileApi, "ProfileApi không được null.");
        this.sessionManager = Objects.requireNonNull(sessionManager, "SessionManager không được null.");
        this.authRepository = null;
    }

    public ProfileRepository(Context context) {
        Context appContext = Objects.requireNonNull(context, "Context không được null.").getApplicationContext();
        ApiClient.initialize(appContext);
        this.profileApi = ApiClient.createService(ProfileApi.class);
        this.sessionManager = SessionManager.getInstance(appContext);
        this.authRepository = AuthRepository.getInstance(appContext);
    }

    public static ProfileRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (ProfileRepository.class) {
                if (instance == null) {
                    instance = new ProfileRepository(context);
                }
            }
        }
        return instance;
    }

    /**
     * Lấy thông tin hồ sơ của tài khoản đang đăng nhập trong phiên hiện tại.
     *
     * <p>Xử lý các trường hợp:
     * <ul>
     *   <li>Chưa đăng nhập / Phiên hết hạn → trả về lỗi {@link ApiResult.ErrorType#HTTP} (HTTP 401).</li>
     *   <li>Hồ sơ không tồn tại trên server → trả về lỗi {@link ApiResult.ErrorType#HTTP} (HTTP 404).</li>
     *   <li>Lỗi quyền truy cập RLS → trả về lỗi {@link ApiResult.ErrorType#HTTP} (HTTP 403).</li>
     *   <li>Lỗi mạng / timeout / parse → phân loại typed error qua {@link ApiErrorHandler}.</li>
     * </ul>
     *
     * <p>Vòng đời & Hủy request (P08):
     * Phương thức trả về trực tiếp {@link Call} của thao tác nạp hồ sơ. Gọi {@link Call#cancel()}
     * sẽ hủy chính xác request đang gửi và không phát sinh bất kỳ callback nào.
     * Thao tác nạp hồ sơ không bị phụ thuộc vào bảng vai trò (user_roles).
     *
     * @param callback Callback nhận kết quả Profile
     * @return Call handle để hỗ trợ hủy request khi ViewModel onCleared
     */
    public Call<List<Profile>> getCurrentProfile(RepositoryCallback<Profile> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");

        String userId = sessionManager.getUserId();
        String token = sessionManager.getAccessToken();

        if (userId == null || token == null || !userId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                    "Phiên đăng nhập đã hết hạn hoặc không tồn tại. Vui lòng đăng nhập lại."));
            return null;
        }

        Call<List<Profile>> call = profileApi.getProfile("eq." + userId);
        call.enqueue(new Callback<List<Profile>>() {
            @Override
            public void onResponse(Call<List<Profile>> request, Response<List<Profile>> response) {
                if (request.isCanceled()) return;

                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    if (response.code() == 401) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                                "Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại."));
                    } else if (response.code() == 403) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 403,
                                "Bạn không có quyền truy cập hồ sơ này."));
                    } else {
                        callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                    }
                    return;
                }

                List<Profile> body = response.body();
                if (body == null || body.contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                    return;
                }

                if (body.isEmpty()) {
                    callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 404,
                            "Chưa có thông tin hồ sơ người dùng trên hệ thống."));
                    return;
                }

                Profile profile = body.get(0);
                // Bổ sung email từ phiên Auth hiện tại (chỉ đọc)
                profile.setEmail(sessionManager.getUserEmail());

                callback.onResult(ApiResult.success(profile));
            }

            @Override
            public void onFailure(Call<List<Profile>> request, Throwable error) {
                if (!request.isCanceled()) {
                    callback.onResult(ApiErrorHandler.fromThrowable(error));
                }
            }
        });

        return call;
    }

    /**
     * Cập nhật thông tin hồ sơ của tài khoản hiện tại.
     *
     * <p>Chỉ cho phép cập nhật các trường được RLS cấp quyền: {@code full_name} và {@code phone_e164}.
     * Dữ liệu được kiểm tra tính hợp lệ trước khi gửi:
     * <ul>
     *   <li>{@code fullName}: Không được để trống, tối đa 120 ký tự (chuẩn hóa trim).</li>
     *   <li>{@code phone}: Chuẩn hóa sang định dạng E.164 (+84...); kiểm tra khớp {@code ^\+[1-9][0-9]{7,14}$}.</li>
     *   <li>Nếu {@code phone} rỗng hoặc null: Được gửi dưới dạng {@code "phone_e164": null} trong PATCH JSON
     *       để PostgREST xóa số điện thoại trong DB mà không vô tình xóa ảnh đại diện (P05).</li>
     * </ul>
     *
     * @param fullName Họ và tên mới
     * @param phone    Số điện thoại mới (chấp nhận định dạng 098..., +84... hoặc chuỗi rỗng để xóa)
     * @param callback Callback nhận kết quả Profile sau khi cập nhật thành công từ database
     * @return Call handle để hỗ trợ hủy request khi ViewModel onCleared
     */
    public Call<List<Profile>> updateCurrentProfile(String fullName, String phone,
            RepositoryCallback<Profile> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");

        String userId = sessionManager.getUserId();
        String token = sessionManager.getAccessToken();

        if (userId == null || token == null || !userId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                    "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại để cập nhật."));
            return null;
        }

        // Kiểm tra hợp lệ họ và tên
        if (!Profile.isValidFullName(fullName)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Họ và tên không được để trống và tối đa 120 ký tự."));
            return null;
        }

        // Chuẩn hóa và kiểm tra số điện thoại
        String normalizedPhone = Profile.normalizePhoneE164(phone);
        if (normalizedPhone != null && !Profile.isValidPhoneE164(normalizedPhone)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Số điện thoại không đúng định dạng (ví dụ: 0987654321 hoặc +84987654321)."));
            return null;
        }

        ProfileUpdateRequest updateRequest = ProfileUpdateRequest.of(fullName.trim(), normalizedPhone);
        Call<List<Profile>> call = profileApi.updateProfile("eq." + userId, "return=representation", updateRequest);

        call.enqueue(new Callback<List<Profile>>() {
            @Override
            public void onResponse(Call<List<Profile>> request, Response<List<Profile>> response) {
                if (request.isCanceled()) return;

                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    if (response.code() == 401) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                                "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại để cập nhật."));
                    } else if (response.code() == 403) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 403,
                                "Bạn không có quyền cập nhật hồ sơ này."));
                    } else {
                        callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                    }
                    return;
                }

                List<Profile> body = response.body();
                if (body == null || body.isEmpty() || body.get(0) == null) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                    return;
                }

                Profile updatedProfile = body.get(0);
                updatedProfile.setEmail(sessionManager.getUserEmail());
                callback.onResult(ApiResult.success(updatedProfile));
            }

            @Override
            public void onFailure(Call<List<Profile>> request, Throwable error) {
                if (!request.isCanceled()) {
                    callback.onResult(ApiErrorHandler.fromThrowable(error));
                }
            }
        });

        return call;
    }

    /**
     * Lấy vai trò của người dùng trong phiên hiện tại từ bảng {@code user_roles} (nếu cần).
     *
     * <p>Phương thức này hoàn toàn độc lập với {@link #getCurrentProfile(RepositoryCallback)},
     * không làm chậm hoặc gây lỗi cho luồng tải hồ sơ chính (P08).
     * Không che lỗi xác thực 401 và luôn đóng error body khi gặp lỗi HTTP.
     *
     * @param callback Callback nhận kết quả chuỗi vai trò (CUSTOMER, ADMIN, STAFF)
     * @return Call handle để hỗ trợ hủy request khi ViewModel onCleared
     */
    public Call<List<UserRole>> fetchCurrentUserRole(RepositoryCallback<String> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");

        String userId = sessionManager.getUserId();
        String token = sessionManager.getAccessToken();

        if (userId == null || token == null || !userId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                    "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."));
            return null;
        }

        Call<List<UserRole>> call = profileApi.getUserRoles("eq." + userId);
        call.enqueue(new Callback<List<UserRole>>() {
            @Override
            public void onResponse(Call<List<UserRole>> request, Response<List<UserRole>> response) {
                if (request.isCanceled()) return;

                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    if (response.code() == 401) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                                "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."));
                    } else if (response.code() == 403) {
                        callback.onResult(ApiResult.failure(ApiResult.ErrorType.HTTP, 403,
                                "Không có quyền truy cập thông tin vai trò."));
                    } else {
                        // Fallback vai trò mặc định nếu server gặp lỗi khác (ví dụ chưa có bảng user_roles)
                        callback.onResult(ApiResult.success("CUSTOMER"));
                    }
                    return;
                }

                List<UserRole> body = response.body();
                if (body != null && !body.isEmpty() && body.get(0) != null && body.get(0).getRole() != null) {
                    callback.onResult(ApiResult.success(body.get(0).getRole()));
                } else {
                    callback.onResult(ApiResult.success("CUSTOMER"));
                }
            }

            @Override
            public void onFailure(Call<List<UserRole>> request, Throwable t) {
                if (!request.isCanceled()) {
                    callback.onResult(ApiResult.success("CUSTOMER"));
                }
            }
        });

        return call;
    }

    /**
     * Đăng xuất tài khoản hiện tại, hủy phiên trên máy và thu hồi token trên server.
     *
     * @param callback Callback nhận thông báo kết quả đăng xuất
     */
    public void logout(RepositoryCallback<String> callback) {
        if (authRepository != null) {
            authRepository.logout(callback);
        } else {
            sessionManager.clearSession();
            if (callback != null) {
                callback.onResult(ApiResult.success("Đã đăng xuất."));
            }
        }
    }

    /**
     * Kiểm tra xem người dùng hiện tại có phiên đăng nhập hợp lệ hay không.
     */
    public boolean isLoggedIn() {
        return sessionManager.getAccessToken() != null && sessionManager.getUserId() != null;
    }

    /**
     * Lấy email của tài khoản đang đăng nhập từ SessionManager.
     */
    public String getCurrentUserEmail() {
        return sessionManager.getUserEmail();
    }

    /**
     * Lấy user ID của tài khoản đang đăng nhập từ SessionManager.
     */
    public String getCurrentUserId() {
        return sessionManager.getUserId();
    }
}
