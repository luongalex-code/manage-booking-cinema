package com.example.project_final_cinema.network;

import com.example.project_final_cinema.model.auth.AuthRequest;
import com.example.project_final_cinema.model.auth.AuthResponse;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;

public interface AuthApi {
    @POST("token?grant_type=password")
    Call<AuthResponse> login(@Body AuthRequest request);

    @POST("signup")
    Call<AuthResponse> register(@Body AuthRequest request);

    @POST("token?grant_type=refresh_token")
    Call<AuthResponse> refresh(@Body AuthRequest request);

    @GET("user")
    Call<AuthResponse.User> getUser(@Header("Authorization") String authorization);

    @POST("logout?scope=local")
    Call<Void> logout(@Header("Authorization") String authorization);

    @POST("recover")
    Call<Void> recoverPassword(@Body AuthRequest request);
}
