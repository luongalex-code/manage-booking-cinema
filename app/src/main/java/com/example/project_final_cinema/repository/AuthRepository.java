package com.example.project_final_cinema.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.model.auth.AuthRequest;
import com.example.project_final_cinema.model.auth.AuthResponse;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.AuthApi;
import com.example.project_final_cinema.session.SessionManager;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import retrofit2.Response;

public final class AuthRepository {
    private static final String EMAIL_ALREADY_REGISTERED = "Email này đã được đăng ký. Vui lòng đăng nhập hoặc dùng email khác.";
    private static volatile AuthRepository instance;
    // Serialize refresh-token rotation, sign-in and logout for the whole application.
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AuthApi api;
    private final SessionManager session;

    private AuthRepository(Context context) {
        ApiClient.initialize(context);
        session = SessionManager.getInstance(context);
        api = ApiClient.createAuthService(AuthApi.class);
    }

    public static AuthRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (AuthRepository.class) {
                if (instance == null) instance = new AuthRepository(context.getApplicationContext());
            }
        }
        return instance;
    }

    public void login(String email, String password, RepositoryCallback<Boolean> callback) {
        AuthRequest request = AuthRequest.credentials(email.trim(), password);
        worker.execute(() -> {
            ApiResult<Boolean> result;
            try {
                Response<AuthResponse> response = api.login(request).execute();
                result = response.isSuccessful() ? saveSession(response.body()) : authError(response);
            } catch (Exception error) {
                result = mapException(error);
            } finally {
                request.clearPassword();
            }
            deliver(callback, result);
        });
    }

    public void register(String fullName, String email, String password,
            RepositoryCallback<Boolean> callback) {
        AuthRequest request = AuthRequest.registration(fullName.trim(), email.trim(), password);
        worker.execute(() -> {
            ApiResult<Boolean> result;
            try {
                Response<AuthResponse> response = api.register(request).execute();
                if (!response.isSuccessful()) {
                    result = authError(response);
                } else {
                    AuthResponse body = response.body();
                    if (body == null || body.getUserId() == null || body.getUserId().isEmpty()) {
                        result = ApiErrorHandler.invalidJson();
                    } else if (body.getAccessToken() != null) {
                        result = saveSession(body);
                    } else if (body.hasEmptyIdentities()) {
                        result = ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0, EMAIL_ALREADY_REGISTERED);
                    } else {
                        // Supabase returns a user without tokens when email confirmation is required.
                        session.clearSession();
                        result = ApiResult.success(false);
                    }
                }
            } catch (Exception error) {
                result = mapException(error);
            } finally {
                request.clearPassword();
            }
            deliver(callback, result);
        });
    }

    public void restoreSession(RepositoryCallback<Boolean> callback) {
        worker.execute(() -> {
            ApiResult<Boolean> result;
            try {
                String token = session.getAccessToken();
                if (session.needsRefresh() && session.getRefreshToken() != null) {
                    result = refreshSession();
                } else if (token == null) {
                    result = ApiResult.success(false);
                } else {
                    Response<AuthResponse.User> response = api.getUser("Bearer " + token).execute();
                    if (response.isSuccessful()) {
                        result = response.body() != null && response.body().getId() != null
                                && !response.body().getId().isEmpty()
                                ? ApiResult.success(true) : ApiErrorHandler.invalidJson();
                    } else if ((response.code() == 401 || response.code() == 403)
                            && session.getRefreshToken() != null) {
                        closeErrorBody(response);
                        result = refreshSession();
                    } else {
                        if (response.code() == 401 || response.code() == 403) session.clearSession();
                        result = authError(response);
                    }
                }
            } catch (Exception error) {
                // A temporary network failure must not destroy a usable refresh token.
                result = mapException(error);
            }
            deliver(callback, result);
        });
    }

    private ApiResult<Boolean> refreshSession() throws Exception {
        String token = session.getRefreshToken();
        if (token == null || token.isEmpty()) return ApiResult.success(false);
        Response<AuthResponse> response = api.refresh(AuthRequest.refresh(token)).execute();
        if (response.isSuccessful()) return saveSession(response.body());
        if (response.code() == 400 || response.code() == 401 || response.code() == 403
                || response.code() == 422) session.clearSession();
        return authError(response);
    }

    public void logout(RepositoryCallback<String> callback) {
        worker.execute(() -> {
            boolean revoked = false;
            boolean hadSession = session.getAccessToken() != null || session.getRefreshToken() != null;
            try {
                if (session.needsRefresh() && session.getRefreshToken() != null) refreshSession();
                String token = session.getAccessToken();
                if (token != null) {
                    Response<Void> response = api.logout("Bearer " + token).execute();
                    revoked = response.isSuccessful();
                    closeErrorBody(response);
                }
            } catch (Exception ignored) {
                // Offline logout still removes both local tokens.
            } finally {
                session.clearSession();
            }
            String message = revoked || !hadSession ? "Đã đăng xuất."
                    : "Đã đăng xuất trên máy. Chưa xác nhận thu hồi phiên trên máy chủ.";
            deliver(callback, ApiResult.success(message));
        });
    }

    public void recoverPassword(String email, RepositoryCallback<String> callback) {
        worker.execute(() -> {
            ApiResult<String> result;
            try {
                Response<Void> response = api.recoverPassword(
                        AuthRequest.emailOnly(email.trim())).execute();
                if (response.isSuccessful()) {
                    result = ApiResult.success("Nếu email tồn tại, hệ thống đã gửi liên kết đặt lại mật khẩu.");
                } else {
                    result = authError(response);
                }
            } catch (Exception error) {
                result = mapException(error);
            }
            deliver(callback, result);
        });
    }

    public void changePassword(String currentPassword, String newPassword, RepositoryCallback<Boolean> callback) {
        String userId = session.getUserId();
        String email = session.getUserEmail();
        AuthRequest credentials = AuthRequest.credentials(email, currentPassword);
        AuthRequest update = AuthRequest.passwordChange(currentPassword, newPassword);
        worker.execute(() -> {
            String temporaryToken = null;
            ApiResult<Boolean> result;
            try {
                if (userId == null || email == null || !userId.equals(session.getUserId()) || !session.hasSession()) {
                    result = ApiResult.failure(ApiResult.ErrorType.HTTP, 401,
                            "Phiên đăng nhập đã hết. Vui lòng đăng nhập lại để đổi mật khẩu.");
                } else {
                    // The password grant verifies the current password even when the project's
                    // optional current_password setting is disabled. Use the verified session for PUT.
                    Response<AuthResponse> verification = api.login(credentials).execute();
                    AuthResponse verified = verification.body();
                    if (!verification.isSuccessful()) {
                        result = authError(verification, true);
                    } else if (verified == null || verified.getAccessToken() == null
                            || verified.getRefreshToken() == null || verified.getRefreshToken().isEmpty()
                            || !userId.equals(verified.getUserId())) {
                        result = ApiErrorHandler.invalidJson();
                    } else {
                        temporaryToken = verified.getAccessToken();
                        Response<AuthResponse.User> response = api.changePassword("Bearer " + temporaryToken, update).execute();
                        if (response.isSuccessful()) {
                            // Password updates preserve the session that performed the update.
                            result = saveSession(verified);
                            if (result.isSuccess()) temporaryToken = null;
                        } else {
                            result = authError(response);
                        }
                    }
                }
            } catch (Exception error) {
                result = mapException(error);
            } finally {
                credentials.clearPassword();
                update.clearPassword();
                if (temporaryToken != null) {
                    try { closeErrorBody(api.logout("Bearer " + temporaryToken).execute()); }
                    catch (Exception ignored) { /* The temporary session was never stored on the device. */ }
                }
            }
            deliver(callback, result);
        });
    }

    private ApiResult<Boolean> saveSession(AuthResponse response) {
        if (response == null || response.getAccessToken() == null
                || response.getRefreshToken() == null || response.getRefreshToken().isEmpty()
                || response.getUserId() == null || response.getUserId().isEmpty()) {
            return ApiErrorHandler.invalidJson();
        }
        try {
            session.updateSession(response.getAccessToken(), response.getRefreshToken());
            return ApiResult.success(true);
        } catch (IllegalArgumentException | IllegalStateException error) {
            return ApiResult.failure(ApiResult.ErrorType.UNKNOWN, 0,
                    "Không lưu được phiên an toàn. Vui lòng đăng nhập lại.");
        }
    }

    private <T> ApiResult<T> authError(Response<?> response) {
        return authError(response, false);
    }

    private <T> ApiResult<T> authError(Response<?> response, boolean checkingCurrentPassword) {
        String code = "";
        if (response.errorBody() != null) {
            try {
                JsonObject body = JsonParser.parseString(response.errorBody().string()).getAsJsonObject();
                if (body.has("error_code") && !body.get("error_code").isJsonNull()) {
                    code = body.get("error_code").getAsString();
                } else if (body.has("error") && !body.get("error").isJsonNull()) {
                    code = body.get("error").getAsString();
                } else if (body.has("msg") && body.get("msg").isJsonPrimitive()
                        && "User already registered".equalsIgnoreCase(body.get("msg").getAsString())) {
                    code = "user_already_exists";
                }
                if ("invalid_grant".equals(code) && body.has("error_description")) {
                    String desc = body.get("error_description").getAsString().toLowerCase(Locale.ROOT);
                    if (desc.contains("email not confirmed")) {
                        code = "email_not_confirmed";
                    }
                }
            } catch (Exception ignored) {
                // Never expose arbitrary server text, tokens or request details to the UI.
            } finally {
                closeErrorBody(response);
            }
        }
        String message;
        switch (code) {
            case "invalid_credentials":
            case "invalid_grant":
                message = checkingCurrentPassword ? "Mật khẩu hiện tại không đúng." : "Email hoặc mật khẩu không đúng.";
                break;
            case "current_password_mismatch": message = "Mật khẩu hiện tại không đúng."; break;
            case "same_password": message = "Mật khẩu mới phải khác mật khẩu hiện tại."; break;
            case "reauthentication_needed":
                message = "Vui lòng đăng nhập lại trước khi đổi mật khẩu."; break;
            case "email_not_confirmed": message = "Email chưa được xác minh. Hãy mở email xác minh rồi đăng nhập lại."; break;
            case "user_already_exists": case "email_exists": message = EMAIL_ALREADY_REGISTERED; break;
            case "weak_password": message = "Mật khẩu chưa đáp ứng chính sách bảo mật của hệ thống."; break;
            case "email_address_invalid": case "validation_failed": message = "Thông tin đăng ký chưa hợp lệ. Kiểm tra email và mật khẩu."; break;
            case "signup_disabled": case "email_provider_disabled": message = "Đăng ký bằng email chưa được bật trên Supabase."; break;
            case "over_email_send_rate_limit": case "over_request_rate_limit": message = "Bạn thao tác quá nhanh. Vui lòng chờ rồi thử lại."; break;
            case "refresh_token_not_found": case "refresh_token_already_used": case "session_not_found":
            case "session_expired": case "bad_jwt":
                message = "Phiên đăng nhập đã hết hiệu lực. Vui lòng đăng nhập lại."; break;
            case "user_banned": message = "Tài khoản đã bị khóa. Vui lòng liên hệ người quản trị."; break;
            case "captcha_failed": message = "Máy chủ yêu cầu CAPTCHA. Cần cấu hình CAPTCHA tương thích trước khi tiếp tục."; break;
            default: return ApiErrorHandler.fromHttp(response.code());
        }
        return ApiResult.failure(ApiResult.ErrorType.HTTP, response.code(), message);
    }

    private <T> ApiResult<T> mapException(Exception error) {
        return ApiErrorHandler.fromThrowable(error);
    }

    private void closeErrorBody(Response<?> response) {
        if (response.errorBody() != null) response.errorBody().close();
    }

    private <T> void deliver(RepositoryCallback<T> callback, ApiResult<T> result) {
        mainHandler.post(() -> callback.onResult(result));
    }
}
