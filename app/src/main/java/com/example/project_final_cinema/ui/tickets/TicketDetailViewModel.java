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
import java.util.Objects;
import retrofit2.Call;

public class TicketDetailViewModel extends ViewModel {
    private final TicketRepository repository;

    private final MutableLiveData<Ticket> ticket = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> emptyState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> authExpired = new MutableLiveData<>(false);

    private Call<List<Ticket>> activeCall;
    private String currentTicketId;
    private boolean cleared;

    public TicketDetailViewModel(TicketRepository repository) {
        this.repository = Objects.requireNonNull(repository, "TicketRepository không được null.");
    }

    public LiveData<Ticket> getTicket() { return ticket; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getEmptyState() { return emptyState; }
    public LiveData<Boolean> getAuthExpired() { return authExpired; }

    public void loadTicketDetail(String ticketId) {
        if (cleared) return;
        String queryId = ticketId == null ? "" : ticketId.trim();
        if (queryId.equals(currentTicketId) && (ticket.getValue() != null || Boolean.TRUE.equals(loadingState.getValue()))) {
            return;
        }
        this.currentTicketId = queryId;
        requestTicket();
    }

    public void retry() {
        if (!cleared && currentTicketId != null) {
            requestTicket();
        }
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

    private void cancelCall() {
        if (activeCall != null) {
            activeCall.cancel();
            activeCall = null;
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
