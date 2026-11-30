package com.example.project_final_cinema.ui.showtimes;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.data.ServerClock;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.model.ShowtimeDate;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.MovieApi;
import com.example.project_final_cinema.network.ShowtimeApi;
import com.example.project_final_cinema.repository.MovieRepository;
import com.example.project_final_cinema.repository.ShowtimeRepository;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import retrofit2.Call;

public class ShowtimesViewModel extends ViewModel {
    private final MovieRepository movieRepository;
    private final ShowtimeRepository showtimeRepository;

    private final MutableLiveData<Movie> movie = new MutableLiveData<>();
    private final MutableLiveData<List<ShowtimeDate>> dateList = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<ShowtimeDate> selectedDate = new MutableLiveData<>();
    private final MutableLiveData<List<Showtime>> showtimesForDate = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<Showtime> selectedShowtime = new MutableLiveData<>();

    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> emptyState = new MutableLiveData<>(false);

    private Call<List<Movie>> activeMovieRequest;
    private Call<List<Showtime>> activeShowtimesRequest;
    private String currentMovieId;
    private boolean cleared;
    private boolean movieRequestFinished;
    private boolean showtimesRequestFinished;
    private boolean movieLoadFailed;
    private boolean showtimesLoadFailed;
    private int requestVersion;

    public ShowtimesViewModel(MovieRepository movieRepository, ShowtimeRepository showtimeRepository) {
        this.movieRepository = Objects.requireNonNull(movieRepository);
        this.showtimeRepository = Objects.requireNonNull(showtimeRepository);
        initDateList();
    }

    public LiveData<Movie> getMovie() { return movie; }
    public LiveData<List<ShowtimeDate>> getDateList() { return dateList; }
    public LiveData<ShowtimeDate> getSelectedDate() { return selectedDate; }
    public LiveData<List<Showtime>> getShowtimesForDate() { return showtimesForDate; }
    public LiveData<Showtime> getSelectedShowtime() { return selectedShowtime; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getEmptyState() { return emptyState; }

    public void loadShowtimes(String movieId) {
        if (cleared) return;
        String queryId = movieId == null ? "" : movieId.trim();
        if (queryId.equals(currentMovieId) && (movie.getValue() != null || Boolean.TRUE.equals(loadingState.getValue()))) {
            return;
        }
        this.currentMovieId = queryId;
        this.selectedShowtime.setValue(null);
        requestData();
    }

    public void retry() {
        if (!cleared && currentMovieId != null) {
            this.selectedShowtime.setValue(null);
            requestData();
        }
    }

    public void selectDate(ShowtimeDate dateModel) {
        if (dateModel == null) return;
        selectedDate.setValue(dateModel);
        selectedShowtime.setValue(null);
        fetchShowtimesForSelectedDate();
    }

    public void selectShowtime(Showtime showtime) {
        long now = ServerClock.now();
        if (showtime != null && showtime.isEligibleForSelection(now)) {
            List<Showtime> currentList = showtimesForDate.getValue();
            boolean inCurrentList = false;
            if (currentList != null) {
                for (Showtime st : currentList) {
                    if (st.getId() != null && st.getId().equalsIgnoreCase(showtime.getId())) {
                        inCurrentList = true;
                        break;
                    }
                }
            }
            if (inCurrentList) {
                selectedShowtime.setValue(showtime);
            } else {
                selectedShowtime.setValue(null);
            }
        } else {
            selectedShowtime.setValue(null);
        }
    }

    public void revalidateSelection() {
        Showtime current = selectedShowtime.getValue();
        if (current != null && !current.isEligibleForSelection(ServerClock.now())) {
            selectedShowtime.setValue(null);
        } else if (current != null) {
            List<Showtime> currentList = showtimesForDate.getValue();
            if (currentList != null && !currentList.isEmpty()) {
                validateSelectedShowtime(currentList);
            } else {
                selectedShowtime.setValue(null);
            }
        }
    }

    private void initDateList() {
        List<ShowtimeDate> dates = ShowtimeRepository.generateDates(7);
        dateList.setValue(dates);
        if (!dates.isEmpty()) {
            selectedDate.setValue(dates.get(0));
        }
    }

    private void requestData() {
        if (currentMovieId == null || currentMovieId.trim().isEmpty()) {
            errorMessage.setValue("Mã phim không hợp lệ.");
            loadingState.setValue(false);
            return;
        }

        cancelRequests();
        int version = ++requestVersion;
        errorMessage.setValue(null);
        emptyState.setValue(false);
        loadingState.setValue(true);
        movie.setValue(null);
        movieRequestFinished = false;
        showtimesRequestFinished = false;
        movieLoadFailed = false;
        showtimesLoadFailed = false;

        activeMovieRequest = movieRepository.getMovieById(currentMovieId, result -> {
            if (cleared || version != requestVersion) return;
            movieRequestFinished = true;
            if (result.isSuccess() && result.getData() != null) {
                Movie loadedMovie = result.getData();
                movie.setValue(loadedMovie);
                selectReleaseDateIfUpcoming(loadedMovie);
            } else {
                movie.setValue(null);
                movieLoadFailed = true;
                errorMessage.setValue(result.getMessage() != null ? result.getMessage()
                        : "Không tải được thông tin phim.");
                showtimesForDate.setValue(Collections.emptyList());
                selectedShowtime.setValue(null);
                if (activeShowtimesRequest != null) activeShowtimesRequest.cancel();
            }
            finishLoadingIfReady();
        });

        fetchShowtimesForSelectedDate();
    }

    private void selectReleaseDateIfUpcoming(Movie loadedMovie) {
        String releaseDate = loadedMovie.getReleaseDate();
        List<ShowtimeDate> currentDates = dateList.getValue();
        if (releaseDate == null || currentDates == null || currentDates.isEmpty()
                || releaseDate.compareTo(currentDates.get(0).getDateYmd()) <= 0) return;
        List<ShowtimeDate> releaseDates = ShowtimeRepository.generateDatesFrom(
                releaseDate, 7, ShowtimeRepository.DEFAULT_TIMEZONE);
        if (releaseDates.isEmpty()) return;
        dateList.setValue(releaseDates);
        selectedDate.setValue(releaseDates.get(0));
        selectedShowtime.setValue(null);
        fetchShowtimesForSelectedDate();
    }

    private void fetchShowtimesForSelectedDate() {
        if (currentMovieId == null || currentMovieId.trim().isEmpty()) return;
        ShowtimeDate date = selectedDate.getValue();
        if (date == null || date.getDateYmd() == null) return;

        if (activeShowtimesRequest != null) {
            activeShowtimesRequest.cancel();
            activeShowtimesRequest = null;
        }

        int version = requestVersion;
        loadingState.setValue(true);
        errorMessage.setValue(null);
        showtimesRequestFinished = false;
        showtimesLoadFailed = false;

        activeShowtimesRequest = showtimeRepository.getShowtimesByDate(currentMovieId, date.getDateYmd(), result -> {
            if (cleared || version != requestVersion) return;
            showtimesRequestFinished = true;
            if (result.isSuccess()) {
                List<Showtime> list = result.getData() != null ? result.getData() : Collections.emptyList();
                showtimesForDate.setValue(list);
                emptyState.setValue(list.isEmpty());
                errorMessage.setValue(null);
                validateSelectedShowtime(list);
            } else if (result.getHttpStatus() == 404) {
                showtimesForDate.setValue(Collections.emptyList());
                emptyState.setValue(true);
                errorMessage.setValue(null);
                selectedShowtime.setValue(null);
            } else {
                showtimesForDate.setValue(Collections.emptyList());
                errorMessage.setValue(result.getMessage());
                showtimesLoadFailed = true;
                emptyState.setValue(false);
                selectedShowtime.setValue(null);
            }
            finishLoadingIfReady();
        });
    }

    private void finishLoadingIfReady() {
        if (movieLoadFailed || showtimesLoadFailed
                || movieRequestFinished && showtimesRequestFinished) {
            loadingState.setValue(false);
        }
    }

    private void validateSelectedShowtime(List<Showtime> newShowtimes) {
        Showtime currentSelected = selectedShowtime.getValue();
        if (currentSelected == null) return;

        boolean stillValid = false;
        long now = ServerClock.now();
        for (Showtime st : newShowtimes) {
            if (st.getId() != null && st.getId().equalsIgnoreCase(currentSelected.getId())
                    && st.isEligibleForSelection(now)) {
                stillValid = true;
                selectedShowtime.setValue(st);
                break;
            }
        }
        if (!stillValid) {
            selectedShowtime.setValue(null);
        }
    }

    private void cancelRequests() {
        requestVersion++;
        if (activeMovieRequest != null) {
            activeMovieRequest.cancel();
            activeMovieRequest = null;
        }
        if (activeShowtimesRequest != null) {
            activeShowtimesRequest.cancel();
            activeShowtimesRequest = null;
        }
    }

    @Override
    protected void onCleared() {
        cleared = true;
        cancelRequests();
    }

    public static final class Factory implements ViewModelProvider.Factory {
        private final Context applicationContext;

        public Factory(Context context) {
            applicationContext = context.getApplicationContext();
        }

        @NonNull
        @Override
        public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
            if (modelClass != ShowtimesViewModel.class) {
                throw new IllegalArgumentException("Unsupported ViewModel");
            }
            ApiClient.initialize(applicationContext);
            MovieRepository movieRepo = new MovieRepository(ApiClient.createService(MovieApi.class));
            ShowtimeRepository showtimeRepo = new ShowtimeRepository(ApiClient.createService(ShowtimeApi.class));
            return modelClass.cast(new ShowtimesViewModel(movieRepo, showtimeRepo));
        }
    }
}
