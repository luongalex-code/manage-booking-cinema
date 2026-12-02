package com.example.project_final_cinema.model.auth;

import com.google.gson.annotations.SerializedName;

public final class AuthRequest {
    private String email;
    private String password;
    @SerializedName("current_password") private String currentPassword;
    @SerializedName("refresh_token") private String refreshToken;
    private Metadata data;

    private AuthRequest() {}

    public static AuthRequest credentials(String email, String password) {
        AuthRequest request = new AuthRequest();
        request.email = email;
        request.password = password;
        return request;
    }

    public static AuthRequest registration(String fullName, String email, String password) {
        AuthRequest request = credentials(email, password);
        request.data = new Metadata(fullName);
        return request;
    }

    public static AuthRequest refresh(String refreshToken) {
        AuthRequest request = new AuthRequest();
        request.refreshToken = refreshToken;
        return request;
    }

    public static AuthRequest emailOnly(String email) {
        AuthRequest request = new AuthRequest();
        request.email = email;
        return request;
    }

    public static AuthRequest passwordChange(String currentPassword, String newPassword) {
        AuthRequest request = new AuthRequest();
        request.currentPassword = currentPassword;
        request.password = newPassword;
        return request;
    }

    // Release password references once the request has completed.
    public void clearPassword() {
        password = null;
        currentPassword = null;
    }

    private static final class Metadata {
        @SerializedName("full_name") private final String fullName;
        Metadata(String fullName) { this.fullName = fullName; }
    }
}
