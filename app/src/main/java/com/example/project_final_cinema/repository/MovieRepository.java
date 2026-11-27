package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.MovieOverrideProvider;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.MovieApi;

import java.util.List;
import java.util.Objects;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class MovieRepository {
    private static final String DEFAULT_ORDER = "release_date.desc.nullslast,id.asc";
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;
    private final MovieApi movieApi;

    public MovieRepository(MovieApi movieApi) {
        this.movieApi = Objects.requireNonNull(movieApi, "MovieApi không được null.");
    }

    public Call<List<Movie>> getPublishedMovies(RepositoryCallback<List<Movie>> callback) {
        return getPublishedMovies(DEFAULT_LIMIT, 0, callback);
    }

    public Call<List<Movie>> getPublishedMovies(int limit, int offset,
                                                RepositoryCallback<List<Movie>> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (!validPage(limit, offset)) return invalidPage(callback);
        Call<List<Movie>> call = movieApi.getPublishedMovies(limit, offset, DEFAULT_ORDER);
        enqueueList(call, callback);
        return call;
    }

    public Call<List<Movie>> getMovieById(String movieId, RepositoryCallback<Movie> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (movieId == null || !movieId.matches(
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Mã phim phải là UUID hợp lệ."));
            return null;
        }
        Call<List<Movie>> call = movieApi.getMovieById("eq." + movieId);
        enqueueList(call, result -> {
            if (!result.isSuccess()) {
                callback.onResult(ApiResult.failure(result.getErrorType(), result.getHttpStatus(),
                        result.getMessage()));
            } else if (result.getData().isEmpty()) {
                callback.onResult(ApiErrorHandler.fromHttp(404));
            } else {
                callback.onResult(ApiResult.success(result.getData().get(0)));
            }
        });
        return call;
    }

    public Call<List<Movie>> searchMovies(String keyword, RepositoryCallback<List<Movie>> callback) {
        return searchMovies(keyword, DEFAULT_LIMIT, 0, callback);
    }

    public Call<List<Movie>> searchMovies(String keyword, int limit, int offset,
                                          RepositoryCallback<List<Movie>> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        if (!validPage(limit, offset)) return invalidPage(callback);
        if (keyword == null || keyword.trim().isEmpty() || keyword.trim().length() > 200) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Từ khóa tìm kiếm phải có từ 1 đến 200 ký tự."));
            return null;
        }
        // Retrofit encodes the query value; PostgREST handles the case-insensitive pattern.
        Call<List<Movie>> call = movieApi.searchMovies("ilike.*" + keyword.trim() + "*",
                limit, offset, DEFAULT_ORDER);
        enqueueList(call, callback);
        return call;
    }

    private boolean validPage(int limit, int offset) {
        return limit > 0 && limit <= MAX_LIMIT && offset >= 0;
    }

    private Call<List<Movie>> invalidPage(RepositoryCallback<List<Movie>> callback) {
        callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                "Giới hạn phải từ 1 đến 100 và vị trí bắt đầu không được âm."));
        return null;
    }

    private void enqueueList(Call<List<Movie>> call, RepositoryCallback<List<Movie>> callback) {
        call.enqueue(new Callback<List<Movie>>() {
            @Override
            public void onResponse(Call<List<Movie>> request, Response<List<Movie>> response) {
                if (request.isCanceled()) return;
                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else if (response.body() == null || response.body().contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    List<Movie> movies = response.body();

                    for (Movie movie : movies) {
                        MovieOverrideProvider.apply(movie);
                    }

                    callback.onResult(ApiResult.success(movies));
                }
            }

            @Override
            public void onFailure(Call<List<Movie>> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
    }
}
