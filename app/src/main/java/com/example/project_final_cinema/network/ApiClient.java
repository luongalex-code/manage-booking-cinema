package com.example.project_final_cinema.network;

import android.content.Context;
import com.example.project_final_cinema.BuildConfig;
import com.example.project_final_cinema.model.auth.AuthRequest;
import com.example.project_final_cinema.model.auth.AuthResponse;
import com.example.project_final_cinema.session.SessionManager;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.ResponseBody;
import retrofit2.Retrofit;
import retrofit2.Response;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {
    private static volatile SessionManager sessionManager;
    private static final Object REFRESH_LOCK = new Object();
    private ApiClient() {}

    public static void initialize(Context context) {
        sessionManager = SessionManager.getInstance(context);
    }

    private static class ClientHolder {
        private static final Retrofit RETROFIT = createRetrofit(false);
        private static final Retrofit AUTH_RETROFIT = createRetrofit(true);
    }

    private static Retrofit createRetrofit(boolean auth) {
        String url = BuildConfig.SUPABASE_URL.trim().replaceAll("/+$", "");
        String key = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim();
        if (!url.startsWith("https://") || !key.startsWith("sb_publishable_")) {
            throw new IllegalStateException("Cần cấu hình HTTPS URL và Supabase publishable key.");
        }
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    Request.Builder request = chain.request().newBuilder().header("apikey", key);
                    if (auth) return chain.proceed(request.build());
                    request.removeHeader("Authorization");
                    SessionManager session = sessionManager;
                    String token = refreshAccessToken(session, null, false);
                    if (token != null) request.header("Authorization", "Bearer " + token);
                    return chain.proceed(request.build());
                });
        if (!auth) {
            builder.authenticator((route, response) -> {
                if (responseCount(response) > 1) return null;
                String authorization = response.request().header("Authorization");
                String failedToken = authorization != null && authorization.startsWith("Bearer ")
                        ? authorization.substring(7) : null;
                String refreshed = refreshAccessToken(sessionManager, failedToken, true);
                if (refreshed == null || refreshed.equals(failedToken)) return null;
                return response.request().newBuilder()
                        .header("Authorization", "Bearer " + refreshed).build();
            });
        }
        OkHttpClient client = builder.build();
        return new Retrofit.Builder().baseUrl(url + (auth ? "/auth/v1/" : "/rest/v1/")).client(client)
                .addConverterFactory(GsonConverterFactory.create()).build();
    }

    public static <T> T createService(Class<T> serviceClass) {
        return ClientHolder.RETROFIT.create(serviceClass);
    }

    public static <T> T createAuthService(Class<T> serviceClass) {
        return ClientHolder.AUTH_RETROFIT.create(serviceClass);
    }

    private static String refreshAccessToken(SessionManager session, String failedToken, boolean force) {
        if (session == null) return null;
        synchronized (REFRESH_LOCK) {
            String current = session.getAccessToken();
            if (failedToken != null && current != null && !failedToken.equals(current)) return current;
            if (!force && !session.needsRefresh()) return current;
            String refreshToken = session.getRefreshToken();
            if (refreshToken == null || refreshToken.isEmpty()) return current;
            try {
                Response<AuthResponse> response = createAuthService(AuthApi.class)
                        .refresh(AuthRequest.refresh(refreshToken)).execute();
                if (response.isSuccessful() && response.body() != null
                        && response.body().getAccessToken() != null
                        && response.body().getRefreshToken() != null) {
                    session.updateSession(response.body().getAccessToken(), response.body().getRefreshToken());
                    return session.getAccessToken();
                }
                close(response.errorBody());
                if (response.code() == 400 || response.code() == 401 || response.code() == 403
                        || response.code() == 422) session.clearSession();
            } catch (Exception ignored) {
                // A temporary network failure must keep the refresh token for a later retry.
            }
            return session.getAccessToken();
        }
    }

    private static int responseCount(okhttp3.Response response) {
        int count = 1;
        while ((response = response.priorResponse()) != null) count++;
        return count;
    }

    private static void close(ResponseBody body) {
        if (body != null) body.close();
    }
}
