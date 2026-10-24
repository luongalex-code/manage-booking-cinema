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
import com.example.project_final_cinema.repository.BookingIntentStore;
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
    private final BookingIntentStore intentStore;
    private final SessionManager session;
    private BookingIntentStore.IntentRecord pendingIntent;
    private boolean initialized;
    private final MutableLiveData<String> recoveredBookingId = new MutableLiveData<>();
    private final MutableLiveData<Boolean> hasPendingIntent = new MutableLiveData<>(false);

    private final MutableLiveData<Showtime> showtime = new MutableLiveData<>();
    private final MutableLiveData<List<SeatAvailabilityDTO>> seatList = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Set<String>> myHoldSeatIds = new MutableLiveData<>(Collections.emptySet());
    private final MutableLiveData<List<SeatAvailabilityDTO>> selectedSeats = new MutableLiveData<>(Collections.emptyList());

    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> holdingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<String> ownHoldError = new MutableLiveData<>(null);
    private final MutableLiveData<List<String>> conflictSeats = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<HoldBookingResponseDTO> holdSuccess = new MutableLiveData<>();
    private final MutableLiveData<Boolean> authExpired = new MutableLiveData<>(false);

    private Call<List<Showtime>> activeShowtimeCall;
    private Call<List<SeatAvailabilityDTO>> activeSeatCall;
    private Call<List<String>> activeHoldCall;
    private Call<HoldBookingResponseDTO> activeHoldRequestCall;
    private boolean cleared;

    public SeatSelectionViewModel(BookingRepository bookingRepository, ShowtimeRepository showtimeRepository, BookingIntentStore intentStore, SessionManager session) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository);
        this.showtimeRepository = Objects.requireNonNull(showtimeRepository);
        this.intentStore = intentStore;
        this.session = session;
    }

    public LiveData<Showtime> getShowtime() { return showtime; }
    public LiveData<List<SeatAvailabilityDTO>> getSeatList() { return seatList; }
    public LiveData<Set<String>> getMyHoldSeatIds() { return myHoldSeatIds; }
    public LiveData<List<SeatAvailabilityDTO>> getSelectedSeats() { return selectedSeats; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<Boolean> getHoldingState() { return holdingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<String> getOwnHoldError() { return ownHoldError; }
    public LiveData<List<String>> getConflictSeats() { return conflictSeats; }
    public LiveData<HoldBookingResponseDTO> getHoldSuccess() { return holdSuccess; }
    public LiveData<Boolean> getAuthExpired() { return authExpired; }

    public LiveData<String> getRecoveredBookingId() { return recoveredBookingId; }
    public LiveData<Boolean> getHasPendingIntent() { return hasPendingIntent; }
    public String getBookingShowtimeId() { return pendingIntent == null ? showtimeId : pendingIntent.showtimeId; }
    public void consumeRecoveredBooking() { recoveredBookingId.setValue(null); }

    public void clearPendingIntent() {
        if (pendingIntent != null) {
            try {
                intentStore.clear(pendingIntent);
                pendingIntent = null;
                hasPendingIntent.setValue(false);
                selectedSeats.setValue(Collections.emptyList());
                errorMessage.setValue("Đã dọn dẹp đơn chờ cũ. Bạn có thể chọn ghế mới.");
            } catch (java.io.IOException e) {
                errorMessage.setValue(e.getMessage());
            }
        }
    }

    public void init(String showtimeId) {
        if (cleared || initialized) return;
        initialized = true;
        this.showtimeId = showtimeId;
        try {
            pendingIntent = intentStore.load(session.getUserId());
            if (pendingIntent != null) {
                this.showtimeId = pendingIntent.showtimeId;
                hasPendingIntent.setValue(true);
                if (pendingIntent.bookingId != null) recoveredBookingId.setValue(pendingIntent.bookingId);
                else holdSeats();
            }
        } catch (java.io.IOException e) {
            errorMessage.setValue(e.getMessage());
            hasPendingIntent.setValue(true);
        }
        loadData();
    }

    public void loadData() {
        if (cleared || showtimeId == null) return;
        try {
            pendingIntent = intentStore.load(session.getUserId());
            hasPendingIntent.setValue(pendingIntent != null);
        } catch (java.io.IOException e) { errorMessage.setValue(e.getMessage()); hasPendingIntent.setValue(true); }
        loadShowtimeDetail();
        loadSeatsAndMyHolds();
    }

    public void retry() {
        if (!cleared) {
            loadData();
        }
    }

    public void toggleSeatSelection(SeatAvailabilityDTO seat) {
        if (seat == null || seat.getSeatId() == null || Boolean.TRUE.equals(holdingState.getValue())) return;
        if (Boolean.TRUE.equals(hasPendingIntent.getValue())) {
            errorMessage.setValue("Hãy khôi phục yêu cầu giữ ghế trước khi đổi lựa chọn.");
            return;
        }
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
        if (cleared || Boolean.TRUE.equals(holdingState.getValue())) return;
        try {
            pendingIntent = intentStore.load(session.getUserId());
            if (pendingIntent == null) {
                List<SeatAvailabilityDTO> selected = selectedSeats.getValue();
                if (selected == null || selected.isEmpty()) return;
                List<String> ids = new ArrayList<>();
                for (SeatAvailabilityDTO seat : selected) ids.add(seat.getSeatId());
                pendingIntent = intentStore.create(session.getUserId(), showtimeId, ids);
            }
            hasPendingIntent.setValue(true);
            if (pendingIntent.bookingId != null) {
                recoveredBookingId.setValue(pendingIntent.bookingId);
                return;
            }
        } catch (java.io.IOException e) {
            errorMessage.setValue(e.getMessage());
            return;
        }
        BookingIntentStore.IntentRecord submitted = pendingIntent;
        holdingState.setValue(true);
        errorMessage.setValue(null);
        conflictSeats.setValue(Collections.emptyList());
        activeHoldRequestCall = bookingRepository.holdSeatsAndCreateBooking(submitted.showtimeId,
                submitted.seatIds, submitted.clientRequestId, new HoldBookingCallback() {
            @Override public void onSuccess(HoldBookingResponseDTO data) {
                if (cleared || !submitted.userId.equals(session.getUserId())) return;
                holdingState.setValue(false);
                Set<String> returnedIds = new HashSet<>();
                for (com.example.project_final_cinema.data.dto.BookingSeatDTO seat : data.getSeats()) returnedIds.add(seat.getSeatId());
                if (!submitted.showtimeId.equalsIgnoreCase(data.getShowtimeId())
                        || !returnedIds.equals(new HashSet<>(submitted.seatIds))) {
                    errorMessage.setValue("Phản hồi không khớp yêu cầu giữ ghế. Vui lòng khôi phục lại.");
                    return;
                }
                submitted.bookingId = data.getBookingId();
                try {
                    intentStore.save(submitted);
                    selectedSeats.setValue(Collections.emptyList());
                    holdSuccess.setValue(data);
                } catch (java.io.IOException e) { errorMessage.setValue(e.getMessage()); }
            }
            @Override public void onError(HoldBookingError error) {
                if (cleared || !submitted.userId.equals(session.getUserId())) return;
                holdingState.setValue(false);
                if (error.getHttpStatus() == 401) authExpired.setValue(true);
                else {
                    int status = error.getHttpStatus();
                    boolean isTerminalStatus = (status == 400 || status == 403 || status == 404 || status == 409 || status == 410 || status == 422);
                    boolean isTerminalDomainCode = java.util.Arrays.asList("SEATS_UNAVAILABLE", "INVALID_SEATS", "PRICING_NOT_CONFIGURED",
                            "SHOWTIME_SALES_CLOSED", "SHOWTIME_NOT_FOUND", "REQUEST_EXPIRED",
                            "BOOKING_ALREADY_CONFIRMED", "INVALID_SEAT_COUNT", "DUPLICATE_SEATS_REQUESTED", "INVALID_SHOWTIME")
                            .contains(error.getDomainCode());

                    if (isTerminalStatus || isTerminalDomainCode) {
                        try {
                            intentStore.clear(submitted);
                            pendingIntent = null;
                            hasPendingIntent.setValue(false);
                            selectedSeats.setValue(Collections.emptyList());
                        } catch (java.io.IOException e) { errorMessage.setValue(e.getMessage()); return; }
                    }
                    errorMessage.setValue(error.getUserMessage());
                    conflictSeats.setValue(error.getConflictSeatIds());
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
        activeShowtimeCall = showtimeRepository.getShowtimeById(showtimeId, result -> {
            if (cleared) return;
            if (result.isSuccess() && result.getData() != null) {
                showtime.setValue(result.getData());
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
                List<SeatAvailabilityDTO> retained = new ArrayList<>();
                for (SeatAvailabilityDTO chosen : selectedSeats.getValue()) {
                    for (SeatAvailabilityDTO seat : list) {
                        if (chosen.getSeatId().equals(seat.getSeatId()) && "AVAILABLE".equals(seat.getDisplayState())) retained.add(seat);
                    }
                }
                selectedSeats.setValue(retained);
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
            } else {
                seatList.setValue(Collections.emptyList());
                selectedSeats.setValue(Collections.emptyList());
                errorMessage.setValue(result.getMessage());
            }
        });

        activeHoldCall = bookingRepository.getMyActiveHoldSeats(showtimeId, result -> {
            if (cleared) return;
            if (result.isSuccess() && result.getData() != null) {
                myHoldSeatIds.setValue(new HashSet<>(result.getData()));
                ownHoldError.setValue(null);
            } else {
                myHoldSeatIds.setValue(Collections.emptySet());
                if (result.getHttpStatus() == 401) {
                    authExpired.setValue(true);
                } else {
                    String msg = "Chưa đồng bộ ghế giữ cá nhân (" + result.getHttpStatus() + ")";
                    ownHoldError.setValue(msg);
                }
            }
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
            return modelClass.cast(new SeatSelectionViewModel(bookingRepo, showtimeRepo, new BookingIntentStore(applicationContext), session));
        }
    }
}
