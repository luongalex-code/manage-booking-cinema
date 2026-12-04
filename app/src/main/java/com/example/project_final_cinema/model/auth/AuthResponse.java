package com.example.project_final_cinema.model.auth;

import com.google.gson.JsonArray;
import com.google.gson.annotations.SerializedName;

public final class AuthResponse {
    @SerializedName("access_token") private String accessToken;
    @SerializedName("refresh_token") private String refreshToken;
    private String id;
    private User user;
    @SerializedName("identities") private JsonArray identities;

    public String getAccessToken() { return accessToken; }
    public String getRefreshToken() { return refreshToken; }
    public String getUserId() { return user == null ? id : user.getId(); }

    public boolean hasEmptyIdentities() {
        JsonArray userIdentities = user == null ? identities : user.identities;
        return userIdentities != null && userIdentities.size() == 0;
    }

    public static final class User {
        private String id;
        @SerializedName("identities") private JsonArray identities;
        public String getId() { return id; }
    }
}
