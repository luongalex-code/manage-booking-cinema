package com.example.project_final_cinema.repository;

import android.os.Handler;
import android.os.Looper;
import com.example.project_final_cinema.data.dto.PostgrestErrorEnvelope;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.function.BooleanSupplier;
import okhttp3.Request;
import okhttp3.ResponseBody;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** A single cancellation handle covers the original RPC, delayed retries and every clone. */
final class BookingRetryCall<T> implements Call<T> {
    private final Call<T> original;
    private final BooleanSupplier sameAccount;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final long[] delays = {50, 150, 300};
    private Call<T> active;
    private volatile boolean canceled;
    private boolean executed;
    private int retries;

    BookingRetryCall(Call<T> original, BooleanSupplier sameAccount) {
        this.original = original;
        this.sameAccount = sameAccount;
    }

    @Override public void enqueue(Callback<T> callback) {
        if (executed) throw new IllegalStateException("Already executed");
        executed = true;
        attempt(original, callback);
    }

    private void attempt(Call<T> next, Callback<T> callback) {
        if (canceled) return;
        if (!sameAccount.getAsBoolean()) {
            callback.onFailure(this, new IllegalStateException("Tài khoản đã thay đổi. Vui lòng đăng nhập lại."));
            return;
        }
        active = next;
        next.enqueue(new Callback<T>() {
            @Override public void onResponse(Call<T> call, Response<T> response) {
                if (canceled) return;
                if (!sameAccount.getAsBoolean()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onFailure(BookingRetryCall.this, new IllegalStateException("Account changed"));
                    return;
                }
                boolean retryable = false;
                if (!response.isSuccessful() && response.errorBody() != null) {
                    try (ResponseBody body = response.errorBody()) {
                        String json = body.string();
                        response = Response.error(ResponseBody.create(body.contentType(), json), response.raw());
                        try {
                            PostgrestErrorEnvelope envelope = new Gson().fromJson(json, PostgrestErrorEnvelope.class);
                            retryable = response.code() == 500 && envelope != null
                                    && ("40P01".equals(envelope.getCode()) || "55P03".equals(envelope.getCode()));
                        } catch (RuntimeException ignored) { }
                    } catch (IOException e) {
                        onFailure(call, e);
                        return;
                    }
                }
                if (retryable && retry(callback)) return;
                callback.onResponse(BookingRetryCall.this, response);
            }

            @Override public void onFailure(Call<T> call, Throwable error) {
                if (canceled) return;
                if (error instanceof IOException && retry(callback)) return;
                callback.onFailure(BookingRetryCall.this, error);
            }
        });
    }

    private boolean retry(Callback<T> callback) {
        if (retries >= delays.length) return false;
        handler.postDelayed(() -> attempt(original.clone(), callback), delays[retries++]);
        return true;
    }

    @Override public void cancel() {
        canceled = true;
        handler.removeCallbacksAndMessages(null);
        if (active != null) active.cancel();
    }
    @Override public boolean isCanceled() { return canceled; }
    @Override public boolean isExecuted() { return executed; }
    @Override public Call<T> clone() { return new BookingRetryCall<>(original.clone(), sameAccount); }
    @Override public Request request() { return original.request(); }
    @Override public Timeout timeout() { return original.timeout(); }
    @Override public Response<T> execute() { throw new UnsupportedOperationException("Use enqueue"); }
}
