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
import com.example.project_final_cinema.repository.ShowtimeRepository;
import com.example.project_final_cinema.session.SessionManager;
import java.util.Objects;
import retrofit2.Call;

public class BookingConfirmationViewModel extends ViewModel {
    private final BookingRepository bookingRepository;
    private final ShowtimeRepository showtimeRepository;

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

    public BookingConfirmationViewModel(BookingRepository bookingRepository, ShowtimeRepository showtimeRepository) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository);
        this.showtimeRepository = Objects.requireNonNull(showtimeRepository);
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
        this.bookingId = bookingId;
        this.showtimeId = showtimeId;
        loadData();
    }

    public void loadData() {
        if (cleared || bookingId == null) return;
        loadBookingHoldStatus();
        if (showtimeId != null) {
            loadShowtimeDetail();
        }
    }

    public void retry() {
        if (!cleared) {
            loadData();
        }
    }

    public void releaseHold() {
        if (cleared || bookingId == null || Boolean.TRUE.equals(releasingState.getValue())) return;
        cancelReleaseCall();
        releasingState.setValue(true);

        activeReleaseCall = bookingRepository.releaseSeatHold(bookingId, result -> {
            if (cleared) return;
            releasingState.setValue(false);
            if (result.isSuccess() && Boolean.TRUE.equals(result.getData().getSuccess())) {
                releaseSuccess.setValue(true);
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
            } else {
                errorMessage.setValue(result.getMessage());
            }
        });
    }

    private void loadBookingHoldStatus() {
        cancelStatusCall();
        loadingState.setValue(true);
        errorMessage.setValue(null);

        activeStatusCall = bookingRepository.getBookingHoldStatus(bookingId, result -> {
            if (cleared) return;
            loadingState.setValue(false);
            if (result.isSuccess() && result.getData() != null) {
                BookingHoldStatusDTO data = result.getData();
                if (data.getIsExpired() || "EXPIRED".equalsIgnoreCase(data.getStatus())) {
                    bookingExpired.setValue(true);
                } else {
                    holdStatus.setValue(data);
                }
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
            } else if (result.getHttpStatus() == 404 || result.getHttpStatus() == 410) {
                bookingExpired.setValue(true);
            } else {
                errorMessage.setValue(result.getMessage());
            }
        });
    }

    private void loadShowtimeDetail() {
        cancelShowtimeCall();
        activeShowtimeCall = showtimeRepository.getShowtimeById(showtimeId, result -> {
            if (cleared || !result.isSuccess() || result.getData() == null) return;
            showtime.setValue(result.getData());
        });
    }

    private void cancelStatusCall() {
        if (activeStatusCall != null) { activeStatusCall.cancel(); activeStatusCall = null; }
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
            return modelClass.cast(new BookingConfirmationViewModel(bookingRepo, showtimeRepo));
        }
    }
}
