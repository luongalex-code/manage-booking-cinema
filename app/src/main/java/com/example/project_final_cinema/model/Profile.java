package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;
import java.util.Locale;

/**
 * Model ánh xạ bảng {@code public.profiles} trong Supabase.
 *
 * <p>Theo schema:
 * <ul>
 *   <li>{@code user_id}: Khóa chính, tham chiếu {@code auth.users(id)}</li>
 *   <li>{@code full_name}: Họ và tên, tối đa 120 ký tự (ràng buộc CHECK)</li>
 *   <li>{@code phone_e164}: Số điện thoại chuẩn E.164 (nullable, unique, ràng buộc CHECK)</li>
 *   <li>{@code avatar_path}: Đường dẫn ảnh đại diện (nullable)</li>
 *   <li>{@code created_at}, {@code updated_at}: Dấu thời gian do server duy trì</li>
 * </ul>
 *
 * <p>Các trường bổ trợ phía client (không lưu trong bảng profiles):
 * <ul>
 *   <li>{@code email}: Thuộc Auth, được nạp từ phiên đăng nhập (JWT claim)</li>
 *   <li>{@code role}: Thuộc bảng {@code user_roles}, quyền chỉ đọc (CUSTOMER / ADMIN / STAFF)</li>
 * </ul>
 */
public class Profile {
    public static final int MAX_FULL_NAME_LENGTH = 120;
    public static final String PHONE_E164_REGEX = "^\\+[1-9][0-9]{7,14}$";

    @SerializedName("user_id")
    private String userId;

    @SerializedName("full_name")
    private String fullName;

    @SerializedName("phone_e164")
    private String phoneE164;

    @SerializedName("avatar_path")
    private String avatarPath;

    @SerializedName("created_at")
    private String createdAt;

    @SerializedName("updated_at")
    private String updatedAt;

    // Bổ trợ phía client từ Supabase Auth và user_roles
    private transient String email;
    private transient String role = "CUSTOMER";

    public Profile() {}

    public Profile(String userId, String fullName, String phoneE164, String avatarPath) {
        this.userId = userId;
        this.fullName = fullName;
        this.phoneE164 = phoneE164;
        this.avatarPath = avatarPath;
    }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getFullName() { return fullName != null ? fullName : ""; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getPhoneE164() { return phoneE164; }
    public void setPhoneE164(String phoneE164) { this.phoneE164 = phoneE164; }

    public String getAvatarPath() { return avatarPath; }
    public void setAvatarPath(String avatarPath) { this.avatarPath = avatarPath; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public String getEmail() { return email != null ? email : ""; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role != null ? role : "CUSTOMER"; }
    public void setRole(String role) { this.role = role; }

    // =========================================================================
    // Tiện ích hiển thị giao diện (UI Helpers)
    // =========================================================================

    /**
     * Trả về tên hiển thị chính trên thẻ hồ sơ.
     * Ưu tiên họ tên đầy đủ; nếu trống thì dùng phần tiền tố email hoặc "Người dùng".
     */
    public String getDisplayName() {
        if (fullName != null && !fullName.trim().isEmpty()) {
            return fullName.trim();
        }
        if (email != null && !email.trim().isEmpty()) {
            int atIndex = email.indexOf('@');
            return atIndex > 0 ? email.substring(0, atIndex) : email.trim();
        }
        return "Người dùng";
    }

    /**
     * Trả về username/handle (ví dụ "nguyenvana") để hiển thị trên tv_profile_handle
     * hoặc ô et_profile_username_fixed (chỉ đọc).
     */
    public String getHandle() {
        if (email != null && !email.trim().isEmpty()) {
            int atIndex = email.indexOf('@');
            return atIndex > 0 ? email.substring(0, atIndex) : email.trim();
        }
        return "user";
    }

    /**
     * Trả về số điện thoại dạng hiển thị thân thiện tại Việt Nam.
     * Nếu là +84987654321 thì trả về 0987654321, ngược lại trả về nguyên chuỗi E.164.
     */
    public String getPhoneDisplay() {
        if (phoneE164 == null || phoneE164.trim().isEmpty()) return "";
        String trimmed = phoneE164.trim();
        if (trimmed.startsWith("+84") && trimmed.length() == 12) {
            return "0" + trimmed.substring(3);
        }
        return trimmed;
    }

    /**
     * Nhãn hiển thị vai trò người dùng (phục vụ badge VIP / Thành viên).
     */
    public String getRoleBadge() {
        String r = getRole().toUpperCase(Locale.ROOT);
        switch (r) {
            case "ADMIN": return "Quản trị viên";
            case "STAFF": return "Nhân viên";
            default: return "Thành viên";
        }
    }

    // =========================================================================
    // Tiện ích chuẩn hóa & kiểm tra tính hợp lệ dữ liệu (Validation Helpers)
    // =========================================================================

    /**
     * Chuẩn hóa số điện thoại người dùng nhập sang định dạng E.164 quốc tế.
     *
     * <p>Ví dụ:
     * <ul>
     *   <li>"0987654321" (số nội địa VN 10 chữ số) → "+84987654321"</li>
     *   <li>"+84987654321" → giữ nguyên "+84987654321"</li>
     *   <li>Chuỗi rỗng / null → trả về null (schema cho phép phone_e164 null)</li>
     * </ul>
     */
    public static String normalizePhoneE164(String rawPhone) {
        if (rawPhone == null) return null;
        String cleaned = rawPhone.trim().replaceAll("[\\s.-]", "");
        if (cleaned.isEmpty()) return null;
        if (cleaned.startsWith("0") && cleaned.length() == 10) {
            return "+84" + cleaned.substring(1);
        }
        if (cleaned.startsWith("+")) {
            return cleaned;
        }
        return cleaned;
    }

    /**
     * Kiểm tra số điện thoại có đúng chuẩn E.164 hay không.
     * Null được coi là hợp lệ (schema cho phép phone_e164 là NULL).
     */
    public static boolean isValidPhoneE164(String phone) {
        if (phone == null) return true;
        return phone.matches(PHONE_E164_REGEX);
    }

    /**
     * Kiểm tra họ và tên hợp lệ theo schema (không được trống, tối đa 120 ký tự).
     */
    public static boolean isValidFullName(String name) {
        if (name == null) return false;
        String trimmed = name.trim();
        return !trimmed.isEmpty() && trimmed.length() <= MAX_FULL_NAME_LENGTH;
    }
}
