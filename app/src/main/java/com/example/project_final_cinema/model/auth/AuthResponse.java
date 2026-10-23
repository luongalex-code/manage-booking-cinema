package com.example.project_final_cinema.model.auth;

import com.google.gson.annotations.SerializedName;

public final class AuthResponse {
    @SerializedName("access_token") private String accessToken;
    @SerializedName("refresh_token") private String refreshToken;
    private String id;
    private User user;

    public String getAccessToken() { return accessToken; }
    public String getRefreshToken() { return refreshToken; }
    public String getUserId() { return user == null ? id : user.getId(); }

    public static final class User {
        private String id;
        public String getId() { return id; }
    }
}
