package com.example.project_final_cinema.ui.seats;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.model.BookingHold;
import com.example.project_final_cinema.model.Seat;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.BookingApi;
import com.example.project_final_cinema.repository.BookingRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import retrofit2.Call;

public final class SeatSelectionViewModel extends ViewModel {
    private final BookingRepository repository;
    private final MutableLiveData<List<Seat>> seats = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Set<String>> selectedIds = new MutableLiveData<>(Collections.emptySet());
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> submitting = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<String> notice = new MutableLiveData<>();
    private final MutableLiveData<BookingHold> bookingHold = new MutableLiveData<>();
    private final LinkedHashSet<String> selection = new LinkedHashSet<>();
    private String showtimeId;
    private String clientRequestId = BookingRepository.newClientRequestId();
    private long standardPrice;
    private long vipPrice;
    private Call<?> activeLoad;
    private Call<?> activeSubmit;

    SeatSelectionViewModel(BookingRepository repository) { this.repository = repository; }

    public LiveData<List<Seat>> getSeats() { return seats; }
    public LiveData<Set<String>> getSelectedIds() { return selectedIds; }
    public LiveData<Boolean> getLoading() { return loading; }
    public LiveData<Boolean> getSubmitting() { return submitting; }
    public LiveData<String> getError() { return error; }
    public LiveData<String> getNotice() { return notice; }
    public LiveData<BookingHold> getBookingHold() { return bookingHold; }

    public void load(String showtimeId, long standardPrice, long vipPrice) {
        if (showtimeId == null || showtimeId.equals(this.showtimeId) && !seats.getValue().isEmpty()) return;
        this.showtimeId = showtimeId;
        this.standardPrice = Math.max(0L, standardPrice);
        this.vipPrice = Math.max(0L, vipPrice);
        refresh();
    }

    public void refresh() {
        if (showtimeId == null) return;
        if (activeLoad != null) activeLoad.cancel();
        loading.setValue(true);
        error.setValue(null);
        activeLoad = repository.getSeatAvailability(showtimeId, result -> {
            loading.setValue(false);
            if (result.isSuccess()) {
                List<Seat> loaded = result.getData();
                seats.setValue(loaded);
                selection.removeIf(id -> findSeat(loaded, id) == null || !findSeat(loaded, id).isAvailable());
                publishSelection();
                if (loaded.isEmpty()) error.setValue("Suất chiếu này chưa có sơ đồ ghế.");
            } else {
                error.setValue(result.getMessage());
            }
        });
    }

    public void resumeAfterConfirmation() {
        bookingHold.setValue(null);
        selection.clear();
        clientRequestId = BookingRepository.newClientRequestId();
        publishSelection();
        refresh();
    }

    public void toggleSeat(Seat seat) {
        if (seat == null || seat.getId() == null || !seat.isAvailable()
                || Boolean.TRUE.equals(submitting.getValue())) return;
        if (selection.contains(seat.getId())) {
            selection.remove(seat.getId());
        } else if (selection.size() >= 8) {
            notice.setValue("Mỗi lần chỉ được chọn tối đa 8 ghế.");
            return;
        } else {
            selection.add(seat.getId());
        }
        publishSelection();
    }

    public List<Seat> getSelectedSeats() {
        ArrayList<Seat> result = new ArrayList<>();
        List<Seat> all = seats.getValue();
        if (all != null) for (Seat seat : all) if (selection.contains(seat.getId())) result.add(seat);
        return result;
    }

    public long priceOf(Seat seat) {
        return seat != null && "VIP".equalsIgnoreCase(seat.getSeatCategory()) ? vipPrice : standardPrice;
    }

    public long getTotalPrice() {
        long total = 0L;
        for (Seat seat : getSelectedSeats()) total += priceOf(seat);
        return total;
    }

    public void holdSelectedSeats() {
        if (selection.isEmpty() || Boolean.TRUE.equals(submitting.getValue())) return;
        submitting.setValue(true);
        error.setValue(null);
        activeSubmit = repository.holdSeats(showtimeId, new ArrayList<>(selection), clientRequestId,
                result -> {
                    submitting.setValue(false);
                    if (result.isSuccess()) {
                        bookingHold.setValue(result.getData());
                    } else {
                        error.setValue(result.getMessage());
                        if (result.getHttpStatus() == 409 || result.getHttpStatus() == 410) {
                            clientRequestId = BookingRepository.newClientRequestId();
                            refresh();
                        }
                    }
                });
    }

    private void publishSelection() {
        selectedIds.setValue(Collections.unmodifiableSet(new LinkedHashSet<>(selection)));
    }

    private static Seat findSeat(List<Seat> list, String id) {
        if (list == null) return null;
        for (Seat seat : list) if (id.equals(seat.getId())) return seat;
        return null;
    }

    @Override protected void onCleared() {
        if (activeLoad != null) activeLoad.cancel();
        if (activeSubmit != null) activeSubmit.cancel();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context context;
        public Factory(Context context) { this.context = context.getApplicationContext(); }
        @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            ApiClient.initialize(context);
            return modelClass.cast(new SeatSelectionViewModel(new BookingRepository(
                    ApiClient.createService(BookingApi.class))));
        }
    }
}
