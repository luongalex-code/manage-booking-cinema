package com.example.project_final_cinema.network;

import com.example.project_final_cinema.model.Profile;
import com.example.project_final_cinema.model.ProfileUpdateRequest;
import com.example.project_final_cinema.model.UserRole;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.PATCH;
import retrofit2.http.Query;

/**
 * Retrofit interface truy vấn bảng {@code profiles} và {@code user_roles}
 * qua PostgREST của Supabase.
 *
 * <p>Mọi request đều được {@link ApiClient} tự động đính kèm {@code apikey}
 * và {@code Authorization: Bearer <access_token>} để server thực thi RLS.
 */
public interface ProfileApi {
    String PROFILE_COLUMNS = "user_id,full_name,phone_e164,avatar_path,created_at,updated_at";

    /**
     * Lấy thông tin hồ sơ của người dùng.
     *
     * @param userIdFilter Điều kiện lọc PostgREST, ví dụ: "eq.b2c8a706-..."
     * @return Danh sách chứa bản ghi Profile tương ứng
     */
    @GET("profiles?select=" + PROFILE_COLUMNS)
    Call<List<Profile>> getProfile(
            @Query("user_id") String userIdFilter
    );

    /**
     * Cập nhật các trường hồ sơ được phép chỉnh sửa (full_name, phone_e164, avatar_path).
     *
     * <p>Header {@code Prefer: return=representation} yêu cầu PostgREST trả về
     * bản ghi sau khi đã cập nhật thành công.
     *
     * @param userIdFilter Điều kiện lọc, ví dụ: "eq.b2c8a706-..."
     * @param prefer       "return=representation"
     * @param body         DTO chứa các trường được phép sửa
     * @return Danh sách chứa bản ghi Profile sau khi cập nhật
     */
    @PATCH("profiles")
    Call<List<Profile>> updateProfile(
            @Query("user_id") String userIdFilter,
            @Header("Prefer") String prefer,
            @Body ProfileUpdateRequest body
    );

    /**
     * Lấy danh sách vai trò của người dùng từ bảng {@code user_roles} (quyền chỉ đọc).
     *
     * @param userIdFilter Điều kiện lọc, ví dụ: "eq.b2c8a706-..."
     * @return Danh sách vai trò (CUSTOMER, ADMIN, STAFF)
     */
    @GET("user_roles?select=user_id,role,granted_at")
    Call<List<UserRole>> getUserRoles(
            @Query("user_id") String userIdFilter
    );
}
