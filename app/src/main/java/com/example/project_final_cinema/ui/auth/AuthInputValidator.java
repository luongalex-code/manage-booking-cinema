package com.example.project_final_cinema.ui.auth;

import android.util.Patterns;
import java.nio.charset.StandardCharsets;

public final class AuthInputValidator {
    private AuthInputValidator() {}

    public static String validateLogin(String email, String password) {
        if (email == null || email.trim().length() > 254
                || !Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            return "Vui lòng nhập địa chỉ email hợp lệ.";
        }
        if (password == null || password.isEmpty()) return "Vui lòng nhập mật khẩu.";
        return null;
    }

    public static String validateRegistration(String fullName, String email,
            String password, String confirmation) {
        if (fullName == null || fullName.trim().isEmpty() || fullName.trim().length() > 120) {
            return "Họ tên phải có từ 1 đến 120 ký tự.";
        }
        String error = validateLogin(email, password);
        if (error != null) return error;
        if (password.length() < 6) return "Mật khẩu cần ít nhất 6 ký tự. Chính sách máy chủ có thể yêu cầu mạnh hơn.";
        if (!password.equals(confirmation)) return "Mật khẩu xác nhận không khớp.";
        return null;
    }

    public static String validatePasswordChange(String current, String password, String confirmation) {
        if (current == null || current.isEmpty()) return "Vui lòng nhập mật khẩu hiện tại.";
        if (password == null || password.length() < 6 || password.trim().isEmpty()) {
            return "Mật khẩu mới cần ít nhất 6 ký tự.";
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) return "Mật khẩu mới quá dài.";
        if (current.equals(password)) return "Mật khẩu mới phải khác mật khẩu hiện tại.";
        if (!password.equals(confirmation)) return "Mật khẩu xác nhận không khớp.";
        return null;
    }
}
