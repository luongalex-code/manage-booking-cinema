package com.example.project_final_cinema.ui.moviedetail;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.network.MovieApi;
import com.example.project_final_cinema.repository.MovieRepository;
import java.util.List;
import java.util.Objects;
import retrofit2.Call;

public class MovieDetailViewModel extends ViewModel {
    private final MovieRepository repository;
    private final MutableLiveData<Movie> movie = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loadingState = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> emptyState = new MutableLiveData<>(false);
    private Call<List<Movie>> activeRequest;
    private String currentMovieId;
    private boolean cleared;
    private int requestVersion;

    public MovieDetailViewModel(MovieRepository repository) {
        this.repository = Objects.requireNonNull(repository, "Repository không được null.");
    }

    public LiveData<Movie> getMovie() { return movie; }
    public LiveData<Boolean> getLoadingState() { return loadingState; }
    public LiveData<String> getErrorMessage() { return errorMessage; }
    public LiveData<Boolean> getEmptyState() { return emptyState; }

    public void loadMovie(String movieId) {
        if (cleared) return;
        String queryId = movieId == null ? "" : movieId.trim();
        if (queryId.equals(currentMovieId) && (movie.getValue() != null || Boolean.TRUE.equals(loadingState.getValue()))) {
            return;
        }
        this.currentMovieId = queryId;
        requestMovie();
    }

    public void retry() {
        if (!cleared && currentMovieId != null) {
            requestMovie();
        }
    }

    private void requestMovie() {
        cancelRequest();
        if (currentMovieId == null || currentMovieId.trim().isEmpty()) {
            movie.setValue(null);
            errorMessage.setValue("Mã phim không hợp lệ.");
            emptyState.setValue(false);
            loadingState.setValue(false);
            return;
        }

        int version = requestVersion;
        errorMessage.setValue(null);
        emptyState.setValue(false);
        loadingState.setValue(true);

        activeRequest = repository.getMovieById(currentMovieId, result -> receiveResult(version, result));
    }

    private void receiveResult(int version, ApiResult<Movie> result) {
        if (cleared || version != requestVersion) return;
        if (result.isSuccess()) {
            Movie data = result.getData();
            if (data != null) {
                movie.setValue(data);
                errorMessage.setValue(null);
                emptyState.setValue(false);
            } else {
                movie.setValue(null);
                errorMessage.setValue(null);
                emptyState.setValue(true);
            }
        } else if (result.getHttpStatus() == 404) {
            movie.setValue(null);
            errorMessage.setValue(null);
            emptyState.setValue(true);
        } else {
            movie.setValue(null);
            errorMessage.setValue(result.getMessage());
            emptyState.setValue(false);
        }
        loadingState.setValue(false);
    }

    private void cancelRequest() {
        requestVersion++;
        if (activeRequest != null) activeRequest.cancel();
        activeRequest = null;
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
            if (modelClass != MovieDetailViewModel.class) {
                throw new IllegalArgumentException("Unsupported ViewModel");
            }
            ApiClient.initialize(applicationContext);
            MovieRepository repository = new MovieRepository(ApiClient.createService(MovieApi.class));
            return modelClass.cast(new MovieDetailViewModel(repository));
        }
    }
}
