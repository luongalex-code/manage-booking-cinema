package com.example.project_final_cinema.ui.admin;

import android.content.Intent;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.project_final_cinema.repository.ProfileRepository;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.home.HomeActivity;

final class AdminAccessGuard {
    private AdminAccessGuard() {}

    static void verify(AppCompatActivity activity, Runnable onAuthorized) {
        if (!SessionManager.getInstance(activity).hasSession()) {
            redirect(activity, LoginActivity.class, "Vui lòng đăng nhập lại.");
            return;
        }
        ProfileRepository.getInstance(activity).fetchCurrentUserRole(result -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (!result.isSuccess() && result.getHttpStatus() == 401) {
                redirect(activity, LoginActivity.class, "Phiên đăng nhập đã hết hạn.");
            } else if ((!result.isSuccess() && result.getHttpStatus() == 403)
                    || (result.isSuccess() && !"ADMIN".equalsIgnoreCase(result.getData()))) {
                redirect(activity, HomeActivity.class, "Tài khoản không có quyền quản trị.");
            } else if (!result.isSuccess()) {
                Toast.makeText(activity, "Không thể xác minh quyền quản trị. Vui lòng thử lại.",
                        Toast.LENGTH_LONG).show();
            } else {
                onAuthorized.run();
            }
        });
    }

    static boolean handleStatus(AppCompatActivity activity, int status) {
        if (status == 401) {
            redirect(activity, LoginActivity.class, "Phiên đăng nhập đã hết hạn.");
            return true;
        }
        if (status == 403) {
            redirect(activity, HomeActivity.class, "Tài khoản không có quyền quản trị.");
            return true;
        }
        return false;
    }

    private static void redirect(AppCompatActivity activity, Class<?> destination, String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        activity.startActivity(new Intent(activity, destination)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        activity.finish();
    }
}
