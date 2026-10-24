package com.example.project_final_cinema.ui.booking;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.data.dto.BookingHoldStatusDTO;
import com.example.project_final_cinema.data.dto.ReleaseHoldResponseDTO;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.BookingApi;
import com.example.project_final_cinema.network.ShowtimeApi;
import com.example.project_final_cinema.repository.BookingRepository;
import com.example.project_final_cinema.repository.BookingIntentStore;
import com.example.project_final_cinema.data.dto.BookingTime;
import android.os.SystemClock;
import com.example.project_final_cinema.repository.ShowtimeRepository;
import com.example.project_final_cinema.session.SessionManager;
import java.util.List;
import java.util.Objects;
import retrofit2.Call;

public class BookingConfirmationViewModel extends ViewModel {
    private final BookingRepository bookingRepository;
    private final ShowtimeRepository showtimeRepository;

    private final BookingIntentStore intentStore;
    private final SessionManager session;
    private final String ownerId;
    private boolean resumeCancellation;
    private long deadlineRealtime;
    private String bookingId;
    private String showtimeId;

    private final MutableLiveData<BookingHoldStatusDTO> holdStatus = new MutableLiveData<>();
    private final MutableLiveData<Showtime> showtime = new MutableLiveData<>();

    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> releasingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> releaseSuccess = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> bookingExpired = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> authExpired = new MutableLiveData<>(false);

    private Call<BookingHoldStatusDTO> activeStatusCall;
    private Call<List<Showtime>> activeShowtimeCall;
    private Call<ReleaseHoldResponseDTO> activeReleaseCall;
    private boolean cleared;

    public BookingConfirmationViewModel(BookingRepository bookingRepository, ShowtimeRepository showtimeRepository, BookingIntentStore intentStore, SessionManager session) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository);
        this.showtimeRepository = Objects.requireNonNull(showtimeRepository);
        this.intentStore = intentStore;
        this.session = session;
        this.ownerId = session.getUserId();
    }

    public LiveData<BookingHoldStatusDTO> getHoldStatus() { return holdStatus; }
    public LiveData<Showtime> getShowtime() { return showtime; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<Boolean> getReleasingState() { return releasingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getReleaseSuccess() { return releaseSuccess; }
    public LiveData<Boolean> getBookingExpired() { return bookingExpired; }
    public LiveData<Boolean> getAuthExpired() { return authExpired; }

    public void init(String bookingId, String showtimeId) {
        if (cleared) return;
        if (this.bookingId != null) return;
        this.bookingId = bookingId;
        try {
            BookingIntentStore.IntentRecord record = intentStore.load(session.getUserId());
            resumeCancellation = record != null && bookingId != null && bookingId.equals(record.bookingId) && record.cancelPending;
        } catch (java.io.IOException e) { errorMessage.setValue(e.getMessage()); }
        loadData();
    }

    public void loadData() {
        if (cleared || bookingId == null || !sameAccount()) return;
        if (!Boolean.TRUE.equals(releasingState.getValue())) loadBookingHoldStatus();
    }

    public void retry() {
        if (!cleared) {
            loadData();
        }
    }

    public long getRemainingMillis() {
        return Math.max(0, deadlineRealtime - SystemClock.elapsedRealtime());
    }

    public void releaseHold() {
        BookingHoldStatusDTO snapshot = holdStatus.getValue();
        if (cleared || !sameAccount() || bookingId == null || snapshot == null
                || !"PENDING_PAYMENT".equals(snapshot.getStatus()) || Boolean.TRUE.equals(releasingState.getValue())) return;
        try {
            BookingIntentStore.IntentRecord record = intentStore.load(session.getUserId());
            if (record == null || !bookingId.equals(record.bookingId)) {
                errorMessage.setValue("Không tìm thấy yêu cầu gốc. Hãy tải lại trạng thái đơn.");
                return;
            }
            record.cancelPending = true;
            intentStore.save(record);
        } catch (java.io.IOException e) { errorMessage.setValue(e.getMessage()); return; }
        cancelStatusCall();
        loadingState.setValue(false);
        releasingState.setValue(true);
        activeReleaseCall = bookingRepository.releaseSeatHold(bookingId, result -> {
            if (cleared || !sameAccount()) return;
            releasingState.setValue(false);
            if (result.isSuccess() && result.getData() != null && Boolean.TRUE.equals(result.getData().getSuccess())
                    && bookingId.equals(result.getData().getBookingId())) {
                if (clearStoredIntent()) releaseSuccess.setValue(true);
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
            } else {
                errorMessage.setValue("Chưa xác nhận được kết quả hủy. Đang kiểm tra trạng thái từ máy chủ.");
                loadBookingHoldStatus();
            }
        });
    }

    private boolean clearStoredIntent() {
        if (!sameAccount()) return false;
        try {
            BookingIntentStore.IntentRecord record = intentStore.load(session.getUserId());
            if (record != null && bookingId.equals(record.bookingId)) intentStore.clear(record);
            return true;
        } catch (java.io.IOException e) { errorMessage.setValue(e.getMessage()); return false; }
    }

    private void loadBookingHoldStatus() {
        cancelStatusCall();
        loadingState.setValue(true);
        holdStatus.setValue(null);
        errorMessage.setValue(null);
        long requestStarted = SystemClock.elapsedRealtime();
        activeStatusCall = bookingRepository.getBookingHoldStatus(bookingId, result -> {
            if (cleared || !sameAccount()) return;
            loadingState.setValue(false);
            if (result.isSuccess() && result.getData() != null) {
                BookingHoldStatusDTO data = result.getData();
                long remaining = Math.max(0, BookingTime.parse(data.getExpiresAt()) - BookingTime.parse(data.getServerTime()));
                // Use a single monotonic deadline; LiveData replay must never restart the original TTL.
                deadlineRealtime = SystemClock.elapsedRealtime() + Math.max(0, remaining - (SystemClock.elapsedRealtime() - requestStarted));
                showtimeId = data.getShowtimeId(); // Intent showtime/amount/expiry is never authoritative.
                holdStatus.setValue(data);
                loadShowtimeDetail();
                if (!"PENDING_PAYMENT".equals(data.getStatus())) {
                    clearStoredIntent();
                    bookingExpired.setValue("EXPIRED".equals(data.getStatus()));
                } else if (resumeCancellation) {
                    resumeCancellation = false;
                    releaseHold();
                }
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
            } else {
                deadlineRealtime = 0;
                errorMessage.setValue(result.getMessage());
            }
        });
    }

    private void loadShowtimeDetail() {
        cancelShowtimeCall();
        activeShowtimeCall = showtimeRepository.getShowtimeById(showtimeId, result -> {
            if (cleared || !sameAccount() || !result.isSuccess() || result.getData() == null) return;
            showtime.setValue(result.getData());
        });
    }

    private void cancelStatusCall() {
        if (activeStatusCall != null) { activeStatusCall.cancel(); activeStatusCall = null; }
    }

    private boolean sameAccount() {
        if (ownerId != null && ownerId.equals(session.getUserId())) return true;
        authExpired.setValue(true);
        return false;
    }

    private void cancelShowtimeCall() {
        if (activeShowtimeCall != null) { activeShowtimeCall.cancel(); activeShowtimeCall = null; }
    }

    private void cancelReleaseCall() {
        if (activeReleaseCall != null) { activeReleaseCall.cancel(); activeReleaseCall = null; }
    }

    @Override
    protected void onCleared() {
        cleared = true;
        cancelStatusCall();
        cancelShowtimeCall();
        cancelReleaseCall();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context applicationContext;

        public Factory(Context context) {
            applicationContext = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass != BookingConfirmationViewModel.class) {
                throw new IllegalArgumentException("Unsupported ViewModel");
            }
            ApiClient.initialize(applicationContext);
            SessionManager session = SessionManager.getInstance(applicationContext);
            BookingRepository bookingRepo = new BookingRepository(ApiClient.createService(BookingApi.class), session);
            ShowtimeRepository showtimeRepo = new ShowtimeRepository(ApiClient.createService(ShowtimeApi.class));
            return modelClass.cast(new BookingConfirmationViewModel(bookingRepo, showtimeRepo, new BookingIntentStore(applicationContext), session));
        }
    }
}
