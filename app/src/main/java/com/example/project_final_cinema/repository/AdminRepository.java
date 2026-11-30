package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.network.AdminApi;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class AdminRepository {
    private static final Set<String> ENTITIES = new HashSet<>(Arrays.asList(
            "movies", "cinemas", "rooms", "seats", "showtimes", "bookings"));
    private final AdminApi api;

    public AdminRepository(AdminApi api) { this.api = Objects.requireNonNull(api); }

    public Call<JsonObject> dashboard(RepositoryCallback<JsonObject> callback) {
        Call<JsonObject> call = api.getDashboard(new AdminApi.EmptyBody());
        enqueue(call, callback);
        return call;
    }

    public Call<JsonArray> list(String entity, RepositoryCallback<JsonArray> callback) {
        if (!validEntity(entity)) return invalid(callback, "Nhóm quản trị không hợp lệ.");
        Call<JsonArray> call = api.list(new AdminApi.EntityRequest(entity));
        enqueue(call, callback);
        return call;
    }

    public Call<JsonObject> save(String entity, JsonObject payload,
            RepositoryCallback<JsonObject> callback) {
        if (!validEntity(entity) || "bookings".equals(entity))
            return invalid(callback, "Nhóm dữ liệu không hỗ trợ lưu.");
        if (payload == null) return invalid(callback, "Dữ liệu không được để trống.");
        Call<JsonObject> call = "cinemas".equals(entity)
                ? api.saveCinema(new AdminApi.CinemaSaveRequest(payload))
                : api.save(new AdminApi.SaveRequest(entity, payload));
        enqueue(call, callback);
        return call;
    }

    public Call<JsonObject> archive(String entity, String id,
            RepositoryCallback<JsonObject> callback) {
        if (!validEntity(entity) || !isUuid(id)) return invalid(callback, "Dữ liệu cần vô hiệu hóa không hợp lệ.");
        Call<JsonObject> call = "cinemas".equals(entity)
                ? api.archiveCinema(new AdminApi.CinemaArchiveRequest(id))
                : api.archive(new AdminApi.ArchiveRequest(entity, id));
        enqueue(call, callback);
        return call;
    }

    public Call<JsonObject> cancelBooking(String id, RepositoryCallback<JsonObject> callback) {
        if (!isUuid(id)) return invalid(callback, "Mã booking không hợp lệ.");
        Call<JsonObject> call = api.cancelBooking(new AdminApi.CancelBookingRequest(id, "ADMIN_CANCELLED"));
        enqueue(call, callback);
        return call;
    }

    public Call<JsonObject> checkInBooking(String id, String code,
            RepositoryCallback<JsonObject> callback) {
        if (!isUuid(id) || code == null || !code.trim().matches("CIN-[A-Z0-9]{8,32}"))
            return invalid(callback, "Mã QR vé không hợp lệ.");
        Call<JsonObject> call = api.checkInBooking(
                new AdminApi.CheckInRequest(id, code.trim()));
        enqueue(call, callback);
        return call;
    }

    private static boolean validEntity(String entity) { return entity != null && ENTITIES.contains(entity); }
    private static boolean isUuid(String value) { try { UUID.fromString(value); return true; } catch (Exception e) { return false; } }

    private static <T> Call<T> invalid(RepositoryCallback<T> callback, String message) {
        callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0, message));
        return null;
    }

    private static <T> void enqueue(Call<T> call, RepositoryCallback<T> callback) {
        call.enqueue(new Callback<T>() {
            @Override public void onResponse(Call<T> request, Response<T> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) callback.onResult(readError(response));
                else if (response.body() == null) callback.onResult(ApiErrorHandler.invalidJson());
                else callback.onResult(ApiResult.success(response.body()));
            }
            @Override public void onFailure(Call<T> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
    }

    private static <T> ApiResult<T> readError(Response<?> response) {
        String message = null;
        ResponseBody body = response.errorBody();
        if (body != null) try {
            JsonObject json = JsonParser.parseString(body.string()).getAsJsonObject();
            if (json.has("hint") && !json.get("hint").isJsonNull()) message = json.get("hint").getAsString();
            else if (json.has("message")) message = json.get("message").getAsString();
        } catch (Exception ignored) { } finally { body.close(); }
        return message == null ? ApiErrorHandler.fromHttp(response.code())
                : ApiResult.failure(ApiResult.ErrorType.HTTP, response.code(), message);
    }
}
