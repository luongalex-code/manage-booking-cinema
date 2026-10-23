package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

/**
 * DTO yêu cầu cập nhật hồ sơ người dùng gửi lên Supabase PostgREST qua PATCH.
 *
 * <p>Theo schema và chính sách RLS {@code profile_edit_self}:
 * Client authenticated chỉ được phép cập nhật các cột {@code (full_name, phone_e164, avatar_path)}.
 * Không được gửi {@code user_id}, {@code role}, {@code email} hoặc các trường phân quyền khác.
 */
public final class ProfileUpdateRequest {
    @SerializedName("full_name")
    private final String fullName;

    @SerializedName("phone_e164")
    private final String phoneE164;

    @SerializedName("avatar_path")
    private final String avatarPath;

    public ProfileUpdateRequest(String fullName, String phoneE164, String avatarPath) {
        this.fullName = fullName;
        this.phoneE164 = phoneE164;
        this.avatarPath = avatarPath;
    }

    public static ProfileUpdateRequest of(String fullName, String phoneE164) {
        return new ProfileUpdateRequest(fullName, phoneE164, null);
    }

    public String getFullName() { return fullName; }
    public String getPhoneE164() { return phoneE164; }
    public String getAvatarPath() { return avatarPath; }
}
