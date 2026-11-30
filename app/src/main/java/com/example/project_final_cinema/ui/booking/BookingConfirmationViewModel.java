package com.example.project_final_cinema.ui.booking;

import android.content.Context;
import android.os.CountDownTimer;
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
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import retrofit2.Call;

public final class BookingConfirmationViewModel extends ViewModel {
    private final BookingRepository repository;
    private final MutableLiveData<Long> secondsRemaining = new MutableLiveData<>(0L);
    private final MutableLiveData<Boolean> releasing = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> released = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> expired = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<String> releaseError = new MutableLiveData<>();
    private final MutableLiveData<Boolean> confirming = new MutableLiveData<>(false);
    private final MutableLiveData<BookingConfirmationResult> confirmationResult = new MutableLiveData<>();
    private CountDownTimer timer;
    private Call<?> releaseCall;
    private Call<?> confirmCall;
    private String bookingId;

    BookingConfirmationViewModel(BookingRepository repository) { this.repository = repository; }

    public LiveData<Long> getSecondsRemaining() { return secondsRemaining; }
    public LiveData<Boolean> getReleasing() { return releasing; }
    public LiveData<Boolean> getReleased() { return released; }
    public LiveData<Boolean> getExpired() { return expired; }
    public LiveData<String> getError() { return error; }
    public LiveData<String> getReleaseError() { return releaseError; }
    public LiveData<Boolean> getConfirming() { return confirming; }
    public LiveData<BookingConfirmationResult> getConfirmationResult() { return confirmationResult; }

    public void start(String bookingId, String expiresAt, String serverTime,
            long receivedAtMillis, int durationSeconds) {
        if (this.bookingId != null) return;
        this.bookingId = bookingId;
        long remainingMillis = Math.max(0L, calculateDeadlineMillis(expiresAt, serverTime,
                receivedAtMillis, durationSeconds) - System.currentTimeMillis());
        if (remainingMillis == 0L) {
            expired.setValue(true);
            return;
        }
        secondsRemaining.setValue((remainingMillis + 999L) / 1000L);
        timer = new CountDownTimer(remainingMillis, 1000L) {
            @Override public void onTick(long millisUntilFinished) {
                secondsRemaining.setValue((millisUntilFinished + 999L) / 1000L);
            }

            @Override public void onFinish() {
                secondsRemaining.setValue(0L);
                expired.setValue(true);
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
            if (result.isSuccess() && Boolean.TRUE.equals(result.getData())) {
                released.setValue(true);
                if (timer != null) timer.cancel();
            } else {
                releaseError.setValue(result.getMessage());
            }
        });
    }

    static long calculateDeadlineMillis(String expiresAt, String serverTime,
            long receivedAtMillis, int durationSeconds) {
        long received = receivedAtMillis > 0L ? receivedAtMillis : System.currentTimeMillis();
        long fallback = received + Math.max(1, durationSeconds > 0 ? durationSeconds : 600) * 1000L;
        Long expires = parseTimestamp(expiresAt);
        Long server = parseTimestamp(serverTime);
        return expires != null && server != null && expires > server
                ? received + (expires - server) : fallback;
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

    public void confirmDemoPayment(String provider) {
        if (bookingId == null || Boolean.TRUE.equals(confirming.getValue())
                || confirmationResult.getValue() != null) return;
        confirming.setValue(true);
        error.setValue(null);
        confirmCall = repository.confirmDemoPayment(bookingId, provider, paymentRequestId(bookingId), result -> {
            confirming.setValue(false);
            if (result.isSuccess()) {
                if (timer != null) timer.cancel();
                confirmationResult.setValue(result.getData());
            } else {
                error.setValue(result.getMessage());
            }
        });
    }

    static String paymentRequestId(String bookingId) {
        return UUID.nameUUIDFromBytes(("demo-payment:" + bookingId)
                .getBytes(StandardCharsets.UTF_8)).toString();
    }

    @Override protected void onCleared() {
        if (timer != null) timer.cancel();
        if (releaseCall != null) releaseCall.cancel();
        if (confirmCall != null) confirmCall.cancel();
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
