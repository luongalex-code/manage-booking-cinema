package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

/**
 * Model ánh xạ bảng {@code user_roles} trong Supabase.
 * Bảng này chỉ đọc đối với client (không được phép sửa vai trò từ client).
 */
public class UserRole {
    @SerializedName("user_id")
    private String userId;

    @SerializedName("role")
    private String role;

    @SerializedName("granted_at")
    private String grantedAt;

    public UserRole() {}

    public UserRole(String userId, String role, String grantedAt) {
        this.userId = userId;
        this.role = role;
        this.grantedAt = grantedAt;
    }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getGrantedAt() { return grantedAt; }
    public void setGrantedAt(String grantedAt) { this.grantedAt = grantedAt; }
}
