package com.example.project_final_cinema.network;

import android.content.Context;
import com.example.project_final_cinema.BuildConfig;
import com.example.project_final_cinema.session.SessionManager;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {
    private static volatile SessionManager sessionManager;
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
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    Request.Builder request = chain.request().newBuilder().header("apikey", key);
                    if (auth) return chain.proceed(request.build());
                    request.removeHeader("Authorization");
                    SessionManager session = sessionManager;
                    String token = session == null ? null : session.getAccessToken();
                    if (token != null) request.header("Authorization", "Bearer " + token);
                    return chain.proceed(request.build());
                }).build();
        return new Retrofit.Builder().baseUrl(url + (auth ? "/auth/v1/" : "/rest/v1/")).client(client)
                .addConverterFactory(GsonConverterFactory.create()).build();
    }

    public static <T> T createService(Class<T> serviceClass) {
        return ClientHolder.RETROFIT.create(serviceClass);
    }

    public static <T> T createAuthService(Class<T> serviceClass) {
        return ClientHolder.AUTH_RETROFIT.create(serviceClass);
    }
}
