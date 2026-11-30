package com.example.project_final_cinema.ui.tickets;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.model.Ticket;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.TicketApi;
import com.example.project_final_cinema.repository.TicketRepository;
import com.example.project_final_cinema.session.SessionManager;
import java.util.List;
import java.util.Collections;
import java.util.Objects;
import retrofit2.Call;

public class TicketDetailViewModel extends ViewModel {
    private final TicketRepository repository;

    private final MutableLiveData<Ticket> ticket = new MutableLiveData<>();
    private final MutableLiveData<List<Ticket>> bookingTickets = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> emptyState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> authExpired = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> cancelling = new MutableLiveData<>(false);
    private final MutableLiveData<TicketApi.CancelBookingResponse> cancelResult = new MutableLiveData<>();
    private final MutableLiveData<String> cancelError = new MutableLiveData<>();

    private Call<List<Ticket>> activeCall;
    private Call<?> activeCancelCall;
    private String currentTicketId;
    private String currentBookingId;
    private boolean cleared;

    public TicketDetailViewModel(TicketRepository repository) {
        this.repository = Objects.requireNonNull(repository, "TicketRepository không được null.");
    }

    public LiveData<Ticket> getTicket() { return ticket; }
    public LiveData<List<Ticket>> getBookingTickets() { return bookingTickets; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getEmptyState() { return emptyState; }
    public LiveData<Boolean> getAuthExpired() { return authExpired; }
    public LiveData<Boolean> getCancelling() { return cancelling; }
    public LiveData<TicketApi.CancelBookingResponse> getCancelResult() { return cancelResult; }
    public LiveData<String> getCancelError() { return cancelError; }

    public void loadTicketDetail(String ticketId) {
        if (cleared) return;
        String queryId = ticketId == null ? "" : ticketId.trim();
        if (queryId.equals(currentTicketId) && (ticket.getValue() != null || Boolean.TRUE.equals(loadingState.getValue()))) {
            return;
        }
        this.currentTicketId = queryId;
        requestTicket();
    }

    public void loadBookingDetail(String bookingId) {
        if (cleared) return;
        String queryId = bookingId == null ? "" : bookingId.trim();
        if (queryId.equals(currentBookingId) && (ticket.getValue() != null
                || Boolean.TRUE.equals(loadingState.getValue()))) return;
        currentBookingId = queryId;
        currentTicketId = null;
        requestBooking();
    }

    public void retry() {
        if (!cleared && currentBookingId != null) {
            requestBooking();
        } else if (!cleared && currentTicketId != null) {
            requestTicket();
        }
    }

    public void cancelCurrentBooking() {
        Ticket current = ticket.getValue();
        String bookingId = current != null && current.getBookingItem() != null
                ? current.getBookingItem().getBookingId() : null;
        if (bookingId == null || Boolean.TRUE.equals(cancelling.getValue())) {
            cancelError.setValue("Không tìm thấy đơn đặt vé tương ứng.");
            return;
        }
        cancelling.setValue(true);
        cancelError.setValue(null);
        activeCancelCall = repository.cancelConfirmedBooking(bookingId, result -> {
            if (cleared) return;
            cancelling.setValue(false);
            if (result.isSuccess()) {
                cancelResult.setValue(result.getData());
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
            } else {
                cancelError.setValue(result.getMessage());
            }
        });
    }

    private void requestTicket() {
        if (currentTicketId == null || currentTicketId.trim().isEmpty()) {
            errorMessage.setValue("Mã vé không hợp lệ.");
            loadingState.setValue(false);
            return;
        }

        cancelCall();
        loadingState.setValue(true);
        errorMessage.setValue(null);
        emptyState.setValue(false);

        activeCall = repository.getTicketById(currentTicketId, result -> {
            if (cleared) return;
            loadingState.setValue(false);
            if (result.isSuccess()) {
                Ticket data = result.getData();
                if (data != null) {
                    ticket.setValue(data);
                    bookingTickets.setValue(Collections.singletonList(data));
                    emptyState.setValue(false);
                    errorMessage.setValue(null);
                } else {
                    ticket.setValue(null);
                    emptyState.setValue(true);
                    errorMessage.setValue(null);
                }
            } else if (result.getHttpStatus() == 401) {
                ticket.setValue(null);
                authExpired.setValue(true);
            } else if (result.getHttpStatus() == 404) {
                ticket.setValue(null);
                emptyState.setValue(true);
                errorMessage.setValue(null);
            } else {
                ticket.setValue(null);
                errorMessage.setValue(result.getMessage());
                emptyState.setValue(false);
            }
        });
    }

    private void requestBooking() {
        if (currentBookingId == null || currentBookingId.trim().isEmpty()) {
            errorMessage.setValue("Mã đơn đặt vé không hợp lệ.");
            loadingState.setValue(false);
            return;
        }
        cancelCall();
        loadingState.setValue(true);
        errorMessage.setValue(null);
        emptyState.setValue(false);
        activeCall = repository.getTicketsByBooking(currentBookingId, result -> {
            if (cleared) return;
            loadingState.setValue(false);
            if (result.isSuccess() && result.getData() != null && !result.getData().isEmpty()) {
                bookingTickets.setValue(result.getData());
                ticket.setValue(result.getData().get(0));
                emptyState.setValue(false);
            } else if (result.getHttpStatus() == 401) {
                authExpired.setValue(true);
            } else if (result.getHttpStatus() == 404) {
                ticket.setValue(null);
                bookingTickets.setValue(Collections.emptyList());
                emptyState.setValue(true);
            } else {
                errorMessage.setValue(result.getMessage());
            }
        });
    }

    private void cancelCall() {
        if (activeCall != null) {
            activeCall.cancel();
            activeCall = null;
        }
        if (activeCancelCall != null) {
            activeCancelCall.cancel();
            activeCancelCall = null;
        }
    }

    @Override
    protected void onCleared() {
        cleared = true;
        cancelCall();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context applicationContext;

        public Factory(Context context) {
            applicationContext = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass != TicketDetailViewModel.class) {
                throw new IllegalArgumentException("Unsupported ViewModel");
            }
            ApiClient.initialize(applicationContext);
            SessionManager session = SessionManager.getInstance(applicationContext);
            TicketRepository repo = new TicketRepository(ApiClient.createService(TicketApi.class), session);
            return modelClass.cast(new TicketDetailViewModel(repo));
        }
    }
}
