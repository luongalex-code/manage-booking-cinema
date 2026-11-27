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
import retrofit2.Call;

public final class BookingConfirmationViewModel extends ViewModel {
    private final BookingRepository repository;
    private final MutableLiveData<Long> secondsRemaining = new MutableLiveData<>(0L);
    private final MutableLiveData<Boolean> releasing = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> released = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> expired = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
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
    public LiveData<Boolean> getConfirming() { return confirming; }
    public LiveData<BookingConfirmationResult> getConfirmationResult() { return confirmationResult; }

    public void start(String bookingId, int durationSeconds) {
        if (this.bookingId != null) return;
        this.bookingId = bookingId;
        int safeSeconds = durationSeconds > 0 ? durationSeconds : 600;
        secondsRemaining.setValue((long) safeSeconds);
        timer = new CountDownTimer(safeSeconds * 1000L, 1000L) {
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
        error.setValue(null);
        releaseCall = repository.releaseHold(bookingId, result -> {
            releasing.setValue(false);
            if (result.isSuccess() && Boolean.TRUE.equals(result.getData())) {
                released.setValue(true);
                if (timer != null) timer.cancel();
            } else {
                error.setValue(result.getMessage());
            }
        });
    }

    public void confirmBooking() {
        if (bookingId == null || Boolean.TRUE.equals(confirming.getValue())
                || confirmationResult.getValue() != null) return;
        confirming.setValue(true);
        error.setValue(null);
        confirmCall = repository.confirmBooking(bookingId, result -> {
            confirming.setValue(false);
            if (result.isSuccess()) {
                if (timer != null) timer.cancel();
                confirmationResult.setValue(result.getData());
            } else {
                error.setValue(result.getMessage());
            }
        });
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
