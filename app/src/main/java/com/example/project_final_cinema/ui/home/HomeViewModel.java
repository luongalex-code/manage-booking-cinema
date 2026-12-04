package com.example.project_final_cinema.ui.home;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.MovieCategory;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.MovieApi;
import com.example.project_final_cinema.repository.MovieRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import retrofit2.Call;

public class HomeViewModel extends ViewModel {
    private final MovieRepository repository;
    private final MutableLiveData<List<Movie>> movies = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> emptyState = new MutableLiveData<>(false);
    private final MutableLiveData<MovieCategory> selectedCategory =
            new MutableLiveData<>(MovieCategory.NOW_SHOWING);
    private final MutableLiveData<String> upcomingShowtimeDate = new MutableLiveData<>("");
    private Call<List<Movie>> activeRequest;
    private String searchQuery = "";
    private boolean hasLoaded;
    private boolean requestInFlight;
    private boolean cleared;
    private int requestVersion;

    public HomeViewModel(MovieRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public LiveData<List<Movie>> getMovies() { return movies; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getEmptyState() { return emptyState; }
    public LiveData<MovieCategory> getSelectedCategory() { return selectedCategory; }
    public String getSearchQuery() { return searchQuery; }
    LiveData<String> getUpcomingShowtimeDate() { return upcomingShowtimeDate; }

    void setUpcomingShowtimeDate(String date) {
        if (cleared || Objects.equals(date, upcomingShowtimeDate.getValue())) return;
        upcomingShowtimeDate.setValue(date);
        movies.setValue(Collections.emptyList());
        requestMovies();
    }

    public void loadMovies() {
        if (!cleared && !hasLoaded && !requestInFlight) requestMovies();
    }

    public void refreshMovies() {
        if (!cleared) requestMovies();
    }

    public void setCategory(MovieCategory category) {
        if (cleared || category == null || category == selectedCategory.getValue()) return;
        cancelRequest();
        selectedCategory.setValue(category);
        hasLoaded = false;
        movies.setValue(Collections.emptyList());
        errorMessage.setValue(null);
        emptyState.setValue(false);
        requestMovies();
    }

    // Cancel immediately while the Activity waits for the user to finish typing.
    public boolean setSearchQuery(String keyword) {
        String query = keyword == null ? "" : keyword.trim();
        if (cleared || searchQuery.equals(query)) return false;
        cancelRequest();
        searchQuery = query;
        hasLoaded = false;
        movies.setValue(Collections.emptyList());
        errorMessage.setValue(null);
        emptyState.setValue(false);
        loadingState.setValue(true);
        return true;
    }

    private void requestMovies() {
        cancelRequest();
        int version = requestVersion;
        requestInFlight = true;
        errorMessage.setValue(null);
        emptyState.setValue(false);
        loadingState.setValue(true);
        MovieCategory category = selectedCategory.getValue();
        if (category == null) category = MovieCategory.NOW_SHOWING;
        String showtimeDate = upcomingShowtimeDate.getValue();
        if (category == MovieCategory.UPCOMING && showtimeDate != null && !showtimeDate.isEmpty()) {
            activeRequest = repository.getUpcomingMoviesOnShowtimeDate(showtimeDate, searchQuery,
                    result -> receiveResult(version, result));
        } else if (searchQuery.isEmpty()) {
            activeRequest = repository.getMoviesByCategory(category,
                    result -> receiveResult(version, result));
        } else {
            activeRequest = repository.searchMoviesByCategory(category, searchQuery,
                    result -> receiveResult(version, result));
        }
    }

    private void receiveResult(int version, ApiResult<List<Movie>> result) {
        if (cleared || version != requestVersion) return;
        requestInFlight = false;
        hasLoaded = true;
        if (result.isSuccess()) {
            List<Movie> data = Collections.unmodifiableList(new ArrayList<>(result.getData()));
            movies.setValue(data);
            errorMessage.setValue(null);
            emptyState.setValue(data.isEmpty());
        } else {
            movies.setValue(Collections.emptyList());
            errorMessage.setValue(result.getMessage());
            emptyState.setValue(false);
        }
        loadingState.setValue(false);
    }

    private void cancelRequest() {
        requestVersion++;
        if (activeRequest != null) activeRequest.cancel();
        activeRequest = null;
        requestInFlight = false;
    }

    @Override
    protected void onCleared() {
        cleared = true;
        cancelRequest();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context applicationContext;

        public Factory(Context context) {
            applicationContext = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass != HomeViewModel.class) {
                throw new IllegalArgumentException("Unsupported ViewModel");
            }
            ApiClient.initialize(applicationContext);
            MovieRepository repository = new MovieRepository(ApiClient.createService(MovieApi.class));
            return modelClass.cast(new HomeViewModel(repository));
        }
    }
}
