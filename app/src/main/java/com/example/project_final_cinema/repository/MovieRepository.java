
package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.MovieOverrideProvider;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.MovieCategory;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.MovieApi;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class MovieRepository {

    private static final String NOW_SHOWING_ORDER =
            "release_date.desc.nullslast,id.asc";

    private static final String UPCOMING_ORDER =
            "release_date.asc.nullslast,id.asc";

    private static final String CINEMA_TIME_ZONE =
            "Asia/Ho_Chi_Minh";

    // shortcut: the demo catalog is capped at 100 movies; add paging when it grows beyond that.
    private static final int DEFAULT_LIMIT = 100;
    private static final int MAX_LIMIT = 100;

    // true: Hiển thị toàn bộ phim đã công bố.
    // false: Sử dụng bộ lọc chính thức.
    private static final boolean DEFAULT_DEMO_MODE = false;

    private final MovieApi movieApi;
    private final TimeProvider timeProvider;
    private final boolean demoMode;


    public MovieRepository(MovieApi movieApi) {
        this(movieApi, System::currentTimeMillis, DEFAULT_DEMO_MODE);
    }

    public MovieRepository(MovieApi movieApi, boolean demoMode) {
        this(movieApi, System::currentTimeMillis, demoMode);
    }

    MovieRepository(MovieApi movieApi, TimeProvider timeProvider) {
        this(movieApi, timeProvider, DEFAULT_DEMO_MODE);
    }

    MovieRepository(MovieApi movieApi, TimeProvider timeProvider,
                    boolean demoMode) {

        this.movieApi = Objects.requireNonNull(
                movieApi, "MovieApi không được null.");

        this.timeProvider = Objects.requireNonNull(
                timeProvider, "TimeProvider không được null.");

        this.demoMode = demoMode;
    }


    public Call<List<Movie>> getMoviesByCategory(
            MovieCategory category,
            RepositoryCallback<List<Movie>> callback) {

        return getMoviesByCategory(
                category, DEFAULT_LIMIT, 0, callback);
    }

    public Call<List<Movie>> getMoviesByCategory(
            MovieCategory category, int limit, int offset,
            RepositoryCallback<List<Movie>> callback) {

        Objects.requireNonNull(callback, "Callback không được null.");

        if (category == null) return invalidCategory(callback);
        if (!validPage(limit, offset)) return invalidPage(callback);

        Call<List<Movie>> call;

        if (demoMode) {

            // Hiển thị toàn bộ phim PUBLISHED.
            call = movieApi.getAllPublishedMovies(
                    limit, offset, NOW_SHOWING_ORDER);

        } else {

            QueryClock clock = queryClock();

            if (category == MovieCategory.NOW_SHOWING) {

                call = movieApi.getNowShowingMovies(
                        "lte." + clock.cinemaDate,
                        "eq.SCHEDULED",
                        "gt." + clock.utcInstant,
                        limit, offset, NOW_SHOWING_ORDER);

            } else {

                call = movieApi.getUpcomingMovies(
                        "gt." + clock.cinemaDate,
                        limit, offset, UPCOMING_ORDER);
            }
        }

        enqueueCategorizedList(call, category, callback);
        return call;
    }

    public Call<List<Movie>> getMovieById(
            String movieId,
            RepositoryCallback<Movie> callback) {

        Objects.requireNonNull(callback, "Callback không được null.");

        if (movieId == null || !movieId.matches(
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) {

            callback.onResult(ApiResult.failure(
                    ApiResult.ErrorType.VALIDATION, 0,
                    "Mã phim phải là UUID hợp lệ."));

            return null;
        }

        Call<List<Movie>> call =
                movieApi.getMovieById("eq." + movieId);

        enqueueList(call, result -> {

            if (!result.isSuccess()) {

                callback.onResult(ApiResult.failure(
                        result.getErrorType(),
                        result.getHttpStatus(),
                        result.getMessage()));

            } else if (result.getData().isEmpty()) {

                callback.onResult(ApiErrorHandler.fromHttp(404));

            } else {

                callback.onResult(ApiResult.success(
                        result.getData().get(0)));
            }
        });

        return call;
    }

    public Call<List<Movie>> searchMoviesByCategory(
            MovieCategory category, String keyword,
            RepositoryCallback<List<Movie>> callback) {

        return searchMoviesByCategory(
                category, keyword, DEFAULT_LIMIT, 0, callback);
    }

    public Call<List<Movie>> searchMoviesByCategory(
            MovieCategory category, String keyword,
            int limit, int offset,
            RepositoryCallback<List<Movie>> callback) {

        Objects.requireNonNull(callback, "Callback không được null.");

        if (category == null) return invalidCategory(callback);
        if (!validPage(limit, offset)) return invalidPage(callback);

        if (keyword == null
                || keyword.trim().isEmpty()
                || keyword.trim().length() > 200) {

            callback.onResult(ApiResult.failure(
                    ApiResult.ErrorType.VALIDATION, 0,
                    "Từ khóa tìm kiếm phải có từ 1 đến 200 ký tự."));

            return null;
        }

        String titleFilter = "ilike.*" + keyword.trim() + "*";

        Call<List<Movie>> call;

        if (demoMode) {

            // Tìm kiếm trên toàn bộ phim PUBLISHED.
            call = movieApi.searchAllPublishedMovies(
                    titleFilter,
                    limit,
                    offset,
                    NOW_SHOWING_ORDER);

        } else {

            QueryClock clock = queryClock();

            if (category == MovieCategory.NOW_SHOWING) {

                call = movieApi.searchNowShowingMovies(
                        titleFilter,
                        "lte." + clock.cinemaDate,
                        "eq.SCHEDULED",
                        "gt." + clock.utcInstant,
                        limit, offset, NOW_SHOWING_ORDER);

            } else {

                call = movieApi.searchUpcomingMovies(
                        titleFilter,
                        "gt." + clock.cinemaDate,
                        limit, offset, UPCOMING_ORDER);
            }
        }

        enqueueCategorizedList(call, category, callback);
        return call;
    }

    public Call<List<Movie>> getUpcomingMoviesOnShowtimeDate(String showtimeDate, String keyword,
            RepositoryCallback<List<Movie>> callback) {
        Objects.requireNonNull(callback, "Callback không được null.");
        String[] bounds = showtimeDate != null && showtimeDate.matches("\\d{4}-\\d{2}-\\d{2}")
                ? ShowtimeRepository.computeUtcDateBounds(showtimeDate, CINEMA_TIME_ZONE) : null;
        if (bounds == null) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Ngày chiếu không hợp lệ."));
            return null;
        }
        QueryClock clock = queryClock();
        if (showtimeDate.compareTo(clock.cinemaDate) < 0) {
            callback.onResult(ApiResult.success(Collections.emptyList()));
            return null;
        }

        String query = keyword == null ? "" : keyword.trim();
        if (query.length() > 200) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Từ khóa tìm kiếm phải có từ 1 đến 200 ký tự."));
            return null;
        }
        String from = showtimeDate.equals(clock.cinemaDate) ? "gt." + clock.utcInstant : "gte." + bounds[0];
        Call<List<Movie>> call = movieApi.getUpcomingMoviesOnShowtimeDate("gt." + clock.cinemaDate,
                query.isEmpty() ? null : "ilike.*" + query + "*",
                Arrays.asList(from, "lt." + bounds[1]), DEFAULT_LIMIT, UPCOMING_ORDER);
        enqueueCategorizedList(call, MovieCategory.UPCOMING, callback);
        return call;
    }

    private QueryClock queryClock() {

        Date now = new Date(timeProvider.currentTimeMillis());

        SimpleDateFormat dateFormat =
                new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        dateFormat.setTimeZone(
                TimeZone.getTimeZone(CINEMA_TIME_ZONE));

        SimpleDateFormat instantFormat =
                new SimpleDateFormat(
                        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);

        instantFormat.setTimeZone(TimeZone.getTimeZone("UTC"));

        return new QueryClock(
                dateFormat.format(now),
                instantFormat.format(now));
    }

    private boolean validPage(int limit, int offset) {
        return limit > 0 && limit <= MAX_LIMIT && offset >= 0;
    }

    private Call<List<Movie>> invalidPage(
            RepositoryCallback<List<Movie>> callback) {

        callback.onResult(ApiResult.failure(
                ApiResult.ErrorType.VALIDATION, 0,
                "Giới hạn phải từ 1 đến 100 và vị trí bắt đầu không được âm."));

        return null;
    }

    private Call<List<Movie>> invalidCategory(
            RepositoryCallback<List<Movie>> callback) {

        callback.onResult(ApiResult.failure(
                ApiResult.ErrorType.VALIDATION, 0,
                "Danh mục phim không hợp lệ."));

        return null;
    }

    private void enqueueCategorizedList(
            Call<List<Movie>> call,
            MovieCategory category,
            RepositoryCallback<List<Movie>> callback) {

        enqueueList(call, result -> {

            if (result.isSuccess()) {

                for (Movie movie : result.getData()) {
                    movie.setCatalogCategory(category);
                }
            }

            callback.onResult(result);
        });
    }

    private void enqueueList(
            Call<List<Movie>> call,
            RepositoryCallback<List<Movie>> callback) {

        call.enqueue(new Callback<List<Movie>>() {

            @Override
            public void onResponse(
                    Call<List<Movie>> request,
                    Response<List<Movie>> response) {

                if (request.isCanceled()) return;

                if (!response.isSuccessful()) {

                    if (response.errorBody() != null) {
                        response.errorBody().close();
                    }

                    callback.onResult(
                            ApiErrorHandler.fromHttp(response.code()));

                } else if (response.body() == null
                        || response.body().contains(null)) {

                    callback.onResult(ApiErrorHandler.invalidJson());

                } else {

                    List<Movie> movies = response.body();

                    // Giữ nguyên cơ chế Cloudinary và JSON.
                    for (Movie movie : movies) {
                        MovieOverrideProvider.apply(movie);
                    }

                    callback.onResult(ApiResult.success(movies));
                }
            }

            @Override
            public void onFailure(
                    Call<List<Movie>> request,
                    Throwable error) {

                if (!request.isCanceled()) {
                    callback.onResult(
                            ApiErrorHandler.fromThrowable(error));
                }
            }
        });
    }

    interface TimeProvider {
        long currentTimeMillis();
    }

    private static final class QueryClock {

        private final String cinemaDate;
        private final String utcInstant;

        private QueryClock(String cinemaDate, String utcInstant) {
            this.cinemaDate = cinemaDate;
            this.utcInstant = utcInstant;
        }
    }
}
