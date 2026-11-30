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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import retrofit2.Call;

public class MyTicketsViewModel extends ViewModel {
    public enum FilterType {
        ALL,
        BOOKED,
        WATCHED
    }

    private final TicketRepository repository;

    private final MutableLiveData<List<Ticket>> allTickets = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<List<Ticket>> filteredTickets = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<FilterType> currentFilter = new MutableLiveData<>(FilterType.ALL);

    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> emptyState = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> authExpired = new MutableLiveData<>(false);

    private Call<List<Ticket>> activeCall;
    private boolean cleared;

    public MyTicketsViewModel(TicketRepository repository) {
        this.repository = Objects.requireNonNull(repository, "TicketRepository không được null.");
    }

    public LiveData<List<Ticket>> getFilteredTickets() { return filteredTickets; }
    public LiveData<FilterType> getCurrentFilter() { return currentFilter; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getEmptyState() { return emptyState; }
    public LiveData<Boolean> getAuthExpired() { return authExpired; }

    public void loadTickets() {
        if (cleared) return;
        if (!allTickets.getValue().isEmpty() || Boolean.TRUE.equals(loadingState.getValue())) return;
        requestTickets();
    }

    public void retry() {
        if (!cleared) {
            requestTickets();
        }
    }

    public void setFilter(FilterType filter) {
        if (filter == null || currentFilter.getValue() == filter) return;
        currentFilter.setValue(filter);
        applyFilter(allTickets.getValue(), filter);
    }

    private void requestTickets() {
        cancelCall();
        loadingState.setValue(true);
        errorMessage.setValue(null);
        emptyState.setValue(false);

        activeCall = repository.getMyTickets(result -> {
            if (cleared) return;
            loadingState.setValue(false);
            if (result.isSuccess()) {
                List<Ticket> list = result.getData() != null ? result.getData() : Collections.emptyList();
                allTickets.setValue(list);
                applyFilter(list, currentFilter.getValue());
            } else if (result.getHttpStatus() == 401) {
                allTickets.setValue(Collections.emptyList());
                filteredTickets.setValue(Collections.emptyList());
                authExpired.setValue(true);
            } else if (result.getHttpStatus() == 404) {
                allTickets.setValue(Collections.emptyList());
                filteredTickets.setValue(Collections.emptyList());
                emptyState.setValue(true);
            } else {
                allTickets.setValue(Collections.emptyList());
                filteredTickets.setValue(Collections.emptyList());
                emptyState.setValue(false);
                errorMessage.setValue(result.getMessage());
            }
        });
    }

    private void applyFilter(List<Ticket> tickets, FilterType filter) {
        if (Boolean.TRUE.equals(loadingState.getValue()) || errorMessage.getValue() != null) {
            filteredTickets.setValue(Collections.emptyList());
            emptyState.setValue(false);
            return;
        }

        if (tickets == null || tickets.isEmpty()) {
            filteredTickets.setValue(Collections.emptyList());
            emptyState.setValue(true);
            return;
        }

        if (filter == null || filter == FilterType.ALL) {
            filteredTickets.setValue(tickets);
            emptyState.setValue(false);
            return;
        }

        List<Ticket> filtered = new ArrayList<>();
        for (Ticket t : tickets) {
            if (matchesFilter(t, filter)) filtered.add(t);
        }

        filteredTickets.setValue(filtered);
        emptyState.setValue(filtered.isEmpty());
    }

    static boolean matchesFilter(Ticket ticket, FilterType filter) {
        if (ticket == null) return false;
        if (filter == null || filter == FilterType.ALL) return true;
        String status = ticket.getStatus().trim().toUpperCase(Locale.ROOT);
        if (filter == FilterType.BOOKED) {
            return "ISSUED".equals(status) || "BOOKED".equals(status) || "UPCOMING".equals(status);
        }
        return "USED".equals(status) || "COMPLETED".equals(status);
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
            if (modelClass != MyTicketsViewModel.class) {
                throw new IllegalArgumentException("Unsupported ViewModel");
            }
            ApiClient.initialize(applicationContext);
            SessionManager session = SessionManager.getInstance(applicationContext);
            TicketRepository repo = new TicketRepository(ApiClient.createService(TicketApi.class), session);
            return modelClass.cast(new MyTicketsViewModel(repo));
        }
    }
}
