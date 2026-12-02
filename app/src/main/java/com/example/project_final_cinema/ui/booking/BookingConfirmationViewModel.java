package com.example.project_final_cinema.ui.booking;

import android.content.Context;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.BookingApi;
import com.example.project_final_cinema.model.BookingConfirmationResult;
import com.example.project_final_cinema.repository.BookingRepository;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import retrofit2.Call;

public final class BookingConfirmationViewModel extends ViewModel {
    static final int HOLD_SECONDS = 300;
    private static final long POLL_DELAY_MS = 4000;
    private final BookingRepository repository;
    private final MutableLiveData<Long> secondsRemaining = new MutableLiveData<>(0L);
    private final MutableLiveData<Boolean> releasing = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> released = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> expired = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> expiryComplete = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<String> releaseError = new MutableLiveData<>();
    private final MutableLiveData<BookingConfirmationResult> payment = new MutableLiveData<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refreshPayment;
    private CountDownTimer timer;
    private Call<?> releaseCall;
    private Call<?> paymentCall;
    private Call<?> expiryCheckCall;
    private boolean polling;
    private String bookingId;

    BookingConfirmationViewModel(BookingRepository repository) { this.repository = repository; }

    public LiveData<Long> getSecondsRemaining() { return secondsRemaining; }
    public LiveData<Boolean> getReleasing() { return releasing; }
    public LiveData<Boolean> getReleased() { return released; }
    public LiveData<Boolean> getExpired() { return expired; }
    public LiveData<Boolean> getExpiryComplete() { return expiryComplete; }
    public LiveData<String> getError() { return error; }
    public LiveData<String> getReleaseError() { return releaseError; }
    public LiveData<BookingConfirmationResult> getPayment() { return payment; }

    public void start(String bookingId, String expiresAt, String serverTime,
            long receivedAtMillis, int durationSeconds) {
        if (this.bookingId != null || bookingId == null) return;
        this.bookingId = bookingId;
        long remainingMillis = Math.max(0L, calculateDeadlineMillis(expiresAt, serverTime,
                receivedAtMillis, durationSeconds) - System.currentTimeMillis());
        if (remainingMillis == 0L) {
            expireCheckout();
            return;
        }
        secondsRemaining.setValue((remainingMillis + 999L) / 1000L);
        timer = new CountDownTimer(remainingMillis, 1000L) {
            @Override public void onTick(long millisUntilFinished) {
                secondsRemaining.setValue((millisUntilFinished + 999L) / 1000L);
            }

            @Override public void onFinish() {
                expireCheckout();
            }
        }.start();
    }

    public void releaseHold() {
        if (bookingId == null || Boolean.TRUE.equals(releasing.getValue())
                || Boolean.TRUE.equals(released.getValue())) return;
        releasing.setValue(true);
        releaseError.setValue(null);
        releaseCall = repository.releaseHold(bookingId, result -> {
            releasing.setValue(false);
            if (Boolean.TRUE.equals(expired.getValue())) {
                if (result.isSuccess() && Boolean.TRUE.equals(result.getData())) {
                    expiryComplete.setValue(true);
                } else {
                    // Payment may have won the race with the expiry request.
                    expiryCheckCall = repository.getSepayPayment(bookingId, check -> {
                        if (check.isSuccess() && check.getData().isSuccess()) {
                            payment.setValue(check.getData());
                        } else {
                            expiryComplete.setValue(true);
                        }
                    });
                }
                return;
            }
            if (result.isSuccess() && Boolean.TRUE.equals(result.getData())) {
                released.setValue(true);
                if (timer != null) timer.cancel();
                stopPolling();
            } else if (!result.isSuccess() && result.getHttpStatus() == 409) {
                refreshPayment();
            } else {
                releaseError.setValue(result.getMessage());
            }
        });
    }

    static long calculateDeadlineMillis(String expiresAt, String serverTime,
            long receivedAtMillis, int durationSeconds) {
        long received = receivedAtMillis > 0L ? receivedAtMillis : System.currentTimeMillis();
        long fallback = received + (durationSeconds > 0 ? durationSeconds : HOLD_SECONDS) * 1000L;
        Long expires = parseTimestamp(expiresAt);
        Long server = parseTimestamp(serverTime);
        return expires != null && server != null
                ? received + Math.max(0L, expires - server) : fallback;
    }

    private static Long parseTimestamp(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try {
            String normalized = normalizeFraction(value.trim());
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US);
            format.setLenient(false);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date parsed = format.parse(normalized);
            return parsed != null ? parsed.getTime() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String normalizeFraction(String value) {
        int timeStart = value.indexOf('T');
        int zoneStart = value.endsWith("Z") ? value.length() - 1 : -1;
        if (zoneStart < 0 && timeStart >= 0) {
            int plus = value.indexOf('+', timeStart);
            int minus = value.indexOf('-', timeStart);
            zoneStart = plus >= 0 ? plus : minus >= 0 ? minus : value.length();
        }
        if (zoneStart < 0) zoneStart = value.length();
        int dot = value.indexOf('.', Math.max(0, timeStart));
        if (dot < 0 || dot > zoneStart) {
            return value.substring(0, zoneStart) + ".000" + value.substring(zoneStart);
        }
        String fraction = value.substring(dot + 1, zoneStart) + "000";
        return value.substring(0, dot + 1) + fraction.substring(0, 3) + value.substring(zoneStart);
    }

    public void startPolling() {
        if (Boolean.TRUE.equals(expired.getValue()) || Boolean.TRUE.equals(released.getValue())) return;
        polling = true;
        refreshPayment();
    }

    public void stopPolling() {
        polling = false;
        handler.removeCallbacks(poll);
        if (paymentCall != null) paymentCall.cancel();
        paymentCall = null;
    }

    public void refreshPayment() {
        if (!polling || bookingId == null || paymentCall != null) return;
        handler.removeCallbacks(poll);
        paymentCall = repository.getSepayPayment(bookingId, result -> {
            paymentCall = null;
            if (result.isSuccess()) {
                error.setValue(null);
                BookingConfirmationResult status = result.getData();
                if ("EXPIRED".equals(status.getStatus())) {
                    expireCheckout();
                    return;
                }
                payment.setValue(status);
                if (!"PENDING".equals(status.getStatus()) && timer != null) timer.cancel();
                if (polling && "PENDING".equals(status.getStatus())) {
                    handler.postDelayed(poll, POLL_DELAY_MS);
                }
            } else {
                error.setValue(result.getMessage());
                if (polling && (result.getHttpStatus() == 0 || result.getHttpStatus() >= 500)) {
                    handler.postDelayed(poll, POLL_DELAY_MS);
                }
            }
        });
    }

    private void expireCheckout() {
        if (Boolean.TRUE.equals(expired.getValue())) return;
        if (timer != null) timer.cancel();
        stopPolling();
        secondsRemaining.setValue(0L);
        expired.setValue(true);
        releaseHold();
    }

    @Override protected void onCleared() {
        if (timer != null) timer.cancel();
        if (releaseCall != null) releaseCall.cancel();
        if (expiryCheckCall != null) expiryCheckCall.cancel();
        stopPolling();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context context;
        public Factory(Context context) { this.context = context.getApplicationContext(); }
        @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            ApiClient.initialize(context);
            return modelClass.cast(new BookingConfirmationViewModel(new BookingRepository(
                    ApiClient.createService(BookingApi.class))));
        }
    }
}
