package com.example.project_final_cinema.ui.booking;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.data.dto.HoldBookingResponseDTO;
import com.example.project_final_cinema.data.dto.SeatAvailabilityDTO;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.BookingApi;
import com.example.project_final_cinema.network.ShowtimeApi;
import com.example.project_final_cinema.repository.BookingRepository;
import com.example.project_final_cinema.repository.HoldBookingCallback;
import com.example.project_final_cinema.repository.HoldBookingError;
import com.example.project_final_cinema.repository.ShowtimeRepository;
import com.example.project_final_cinema.session.SessionManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import retrofit2.Call;

public class SeatSelectionViewModel extends ViewModel {
    public static final int MAX_SEATS_PER_HOLD = 8;

    private final BookingRepository bookingRepository;
    private final ShowtimeRepository showtimeRepository;

    private String showtimeId;
    private String clientRequestId;

    private final MutableLiveData<Showtime> showtime = new MutableLiveData<>();
    private final MutableLiveData<List<SeatAvailabilityDTO>> seatList = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Set<String>> myHoldSeatIds = new MutableLiveData<>(Collections.emptySet());
    private final MutableLiveData<List<SeatAvailabilityDTO>> selectedSeats = new MutableLiveData<>(Collections.emptyList());

    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> holdingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<List<String>> conflictSeats = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<HoldBookingResponseDTO> holdSuccess = new MutableLiveData<>();
    private final MutableLiveData<Boolean> authExpired = new MutableLiveData<>(false);

    private Call<List<Showtime>> activeShowtimeCall;
    private Call<List<SeatAvailabilityDTO>> activeSeatCall;
    private Call<List<String>> activeHoldCall;
    private Call<HoldBookingResponseDTO> activeHoldRequestCall;
    private boolean cleared;

    public SeatSelectionViewModel(BookingRepository bookingRepository, ShowtimeRepository showtimeRepository) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository);
        this.showtimeRepository = Objects.requireNonNull(showtimeRepository);
    }

    public LiveData<Showtime> getShowtime() { return showtime; }
    public LiveData<List<SeatAvailabilityDTO>> getSeatList() { return seatList; }
    public LiveData<Set<String>> getMyHoldSeatIds() { return myHoldSeatIds; }
    public LiveData<List<SeatAvailabilityDTO>> getSelectedSeats() { return selectedSeats; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<Boolean> getHoldingState() { return holdingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<List<String>> getConflictSeats() { return conflictSeats; }
    public LiveData<HoldBookingResponseDTO> getHoldSuccess() { return holdSuccess; }
    public LiveData<Boolean> getAuthExpired() { return authExpired; }

    public void init(String showtimeId) {
        if (cleared) return;
        this.showtimeId = showtimeId;
        if (this.clientRequestId == null) {
            this.clientRequestId = UUID.randomUUID().toString();
        }
        loadData();
    }

    public void loadData() {
        if (cleared || showtimeId == null) return;
        loadShowtimeDetail();
        loadSeatsAndMyHolds();
    }

    public void retry() {
        if (!cleared) {
            loadData();
        }
    }

    public void toggleSeatSelection(SeatAvailabilityDTO seat) {
        if (seat == null || Boolean.TRUE.equals(holdingState.getValue())) return;
        String state = seat.getDisplayState();
        if (!"AVAILABLE".equalsIgnoreCase(state)) {
            // Cannot select held/booked seats
            return;
        }

        List<SeatAvailabilityDTO> current = new ArrayList<>(selectedSeats.getValue() != null ? selectedSeats.getValue() : Collections.emptyList());
        boolean exists = false;
        for (int i = 0; i < current.size(); i++) {
            if (current.get(i).getSeatId().equalsIgnoreCase(seat.getSeatId())) {
                current.remove(i);
                exists = true;
                break;
            }
        }

        if (!exists) {
            if (current.size() >= MAX_SEATS_PER_HOLD) {
                errorMessage.setValue("Chỉ được chọn tối đa " + MAX_SEATS_PER_HOLD + " ghế.");
                return;
            }
            current.add(seat);
        }

        selectedSeats.setValue(current);
    }

    public void holdSeats() {
        List<SeatAvailabilityDTO> currentSelected = selectedSeats.getValue();
        if (cleared || currentSelected == null || currentSelected.isEmpty() || Boolean.TRUE.equals(holdingState.getValue())) {
            return;
        }

        List<String> seatIds = new ArrayList<>();
        for (SeatAvailabilityDTO s : currentSelected) {
            seatIds.add(s.getSeatId());
        }

        cancelHoldRequestCall();
        holdingState.setValue(true);
        errorMessage.setValue(null);
        conflictSeats.setValue(Collections.emptyList());

        activeHoldRequestCall = bookingRepository.holdSeatsAndCreateBooking(showtimeId, seatIds, clientRequestId, new HoldBookingCallback() {
            @Override
            public void onSuccess(HoldBookingResponseDTO data) {
                if (cleared) return;
                holdingState.setValue(false);
                holdSuccess.setValue(data);
            }

            @Override
            public void onError(HoldBookingError error) {
                if (cleared) return;
                holdingState.setValue(false);
                if (error.getHttpStatus() == 401) {
                    authExpired.setValue(true);
                } else {
                    errorMessage.setValue(error.getUserMessage());
                    if (error.getConflictSeatIds() != null && !error.getConflictSeatIds().isEmpty()) {
                        conflictSeats.setValue(error.getConflictSeatIds());
                    }
                    loadSeatsAndMyHolds();
                }
            }
        });
    }

    public void consumeHoldSuccess() {
        holdSuccess.setValue(null);
    }

    private void loadShowtimeDetail() {
        cancelShowtimeCall();
        activeShowtimeCall = showtimeRepository.getShowtimesByDate(null, result -> {
            if (cleared || !result.isSuccess() || result.getData() == null) return;
            for (Showtime st : result.getData()) {
                if (st != null && st.getId() != null && st.getId().equalsIgnoreCase(showtimeId)) {
                    showtime.setValue(st);
                    break;
                }
            }
        });
    }

    private void loadSeatsAndMyHolds() {
        cancelSeatCalls();
        loadingState.setValue(true);

        activeSeatCall = bookingRepository.getSeatAvailability(showtimeId, result -> {
            if (cleared) return;
            loadingState.setValue(false);
            if (result.isSuccess()) {
                List<SeatAvailabilityDTO> list = result.getData() != null ? result.getData() : Collections.emptyList();
                seatList.setValue(list);
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
            } else {
                errorMessage.setValue(result.getMessage());
            }
        });

        activeHoldCall = bookingRepository.getMyActiveHoldSeats(showtimeId, result -> {
            if (cleared || !result.isSuccess() || result.getData() == null) return;
            myHoldSeatIds.setValue(new HashSet<>(result.getData()));
        });
    }

    private void cancelShowtimeCall() {
        if (activeShowtimeCall != null) { activeShowtimeCall.cancel(); activeShowtimeCall = null; }
    }

    private void cancelSeatCalls() {
        if (activeSeatCall != null) { activeSeatCall.cancel(); activeSeatCall = null; }
        if (activeHoldCall != null) { activeHoldCall.cancel(); activeHoldCall = null; }
    }

    private void cancelHoldRequestCall() {
        if (activeHoldRequestCall != null) { activeHoldRequestCall.cancel(); activeHoldRequestCall = null; }
    }

    @Override
    protected void onCleared() {
        cleared = true;
        cancelShowtimeCall();
        cancelSeatCalls();
        cancelHoldRequestCall();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context applicationContext;

        public Factory(Context context) {
            applicationContext = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass != SeatSelectionViewModel.class) {
                throw new IllegalArgumentException("Unsupported ViewModel");
            }
            ApiClient.initialize(applicationContext);
            SessionManager session = SessionManager.getInstance(applicationContext);
            BookingRepository bookingRepo = new BookingRepository(ApiClient.createService(BookingApi.class), session);
            ShowtimeRepository showtimeRepo = new ShowtimeRepository(ApiClient.createService(ShowtimeApi.class));
            return modelClass.cast(new SeatSelectionViewModel(bookingRepo, showtimeRepo));
        }
    }
}
