package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.MovieCategory;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.MovieApi;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.ResponseBody;
import org.junit.Before;
import org.junit.Test;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import static org.junit.Assert.*;

public class MovieRepositoryTest {
    private static final String MOVIE_ID = "4cc04dfd-6ae3-426d-812d-c886b531090e";
    private MovieRepository repository;
    private int status;
    private String json;
    private IOException networkError;
    private Request capturedRequest;

    @Before
    public void setUp() {
        status = 200;
        json = "[]";
        networkError = null;
        capturedRequest = null;
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            capturedRequest = chain.request();
            if (networkError != null) throw networkError;
            return new okhttp3.Response.Builder().request(capturedRequest)
                    .protocol(Protocol.HTTP_1_1).code(status).message("Test response")
                    .body(ResponseBody.create(MediaType.get("application/json"), json)).build();
        }).build();
        MovieApi api = new Retrofit.Builder().baseUrl("https://test.invalid/rest/v1/")
                .client(client).callbackExecutor(Runnable::run)
                .addConverterFactory(GsonConverterFactory.create()).build().create(MovieApi.class);
        repository = new MovieRepository(api, () -> 1793923200000L, false);
    }

    @Test
    public void nowShowingMapsJsonAndUsesScheduleAndDateFilters() throws Exception {
        json = "[{\"id\":\"" + MOVIE_ID + "\",\"title\":\"Mai\","
                + "\"original_title\":\"Original\",\"duration_minutes\":131,"
                + "\"release_date\":\"2026-10-21\",\"publication_status\":\"PUBLISHED\","
                + "\"poster_path\":null,\"created_at\":\"2026-10-21T01:00:00Z\","
                + "\"movie_genres\":[{\"genres\":{\"id\":\"genre-1\","
                + "\"name\":\"Chính kịch\",\"slug\":\"drama\"}},{\"genres\":{"
                + "\"id\":\"genre-2\",\"name\":\"Lãng mạn\",\"slug\":\"romance\"}}]}]";
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.getMoviesByCategory(MovieCategory.NOW_SHOWING, 10, 5, callback);
        ApiResult<List<Movie>> result = callback.await();
        assertTrue(result.isSuccess());
        Movie movie = result.getData().get(0);
        assertEquals(MOVIE_ID, movie.getId());
        assertEquals("Original", movie.getOriginalTitle());
        assertEquals(Integer.valueOf(131), movie.getDurationMinutes());
        assertEquals("2026-10-21", movie.getReleaseDate());
        assertNull(movie.getPosterPath());
        assertEquals("Chính kịch • Lãng mạn", movie.getGenreDisplayText());
        assertEquals(MovieCategory.NOW_SHOWING, movie.getCatalogCategory());
        assertEquals("eq.PUBLISHED", capturedRequest.url().queryParameter("publication_status"));
        assertEquals("lte.2026-11-06", capturedRequest.url().queryParameter("release_date"));
        assertEquals("eq.SCHEDULED", capturedRequest.url().queryParameter("showtimes.status"));
        assertEquals("gt.2026-11-06T00:00:00.000Z",
                capturedRequest.url().queryParameter("showtimes.ends_at"));
        assertEquals("10", capturedRequest.url().queryParameter("limit"));
        assertEquals("5", capturedRequest.url().queryParameter("offset"));
        assertEquals("release_date.desc.nullslast,id.asc", capturedRequest.url().queryParameter("order"));
    }

    @Test
    public void emptyListIsSuccess() throws Exception {
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.getMoviesByCategory(MovieCategory.NOW_SHOWING, callback);
        assertTrue(callback.await().isSuccess());
        assertTrue(callback.result.getData().isEmpty());
    }

    @Test
    public void upcomingUsesFutureReleaseDateAndAscendingOrder() throws Exception {
        json = "[{\"id\":\"" + MOVIE_ID + "\",\"title\":\"Future\","
                + "\"release_date\":\"2026-12-01\"}]";
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.getMoviesByCategory(MovieCategory.UPCOMING, callback);
        Movie movie = callback.await().getData().get(0);
        assertEquals(MovieCategory.UPCOMING, movie.getCatalogCategory());
        assertEquals("gt.2026-11-06", capturedRequest.url().queryParameter("release_date"));
        assertEquals("release_date.asc.nullslast,id.asc",
                capturedRequest.url().queryParameter("order"));
        assertNull(capturedRequest.url().queryParameter("showtimes.status"));
    }

    @Test
    public void missingMovieIsNotFound() throws Exception {
        AwaitResult<Movie> callback = new AwaitResult<>();
        repository.getMovieById(MOVIE_ID, callback);
        assertEquals(404, callback.await().getHttpStatus());
        assertEquals("eq." + MOVIE_ID, capturedRequest.url().queryParameter("id"));
    }

    @Test
    public void upcomingDateUsesShowtimeBoundsAndOptionalTitle() throws Exception {
        AwaitResult<List<Movie>> dateOnly = new AwaitResult<>();
        repository.getUpcomingMoviesOnShowtimeDate("2026-12-06", "", dateOnly);
        assertTrue(dateOnly.await().isSuccess());
        assertEquals("gt.2026-11-06", capturedRequest.url().queryParameter("release_date"));
        assertEquals(java.util.Arrays.asList("gte.2026-12-05T17:00:00Z", "lt.2026-12-06T17:00:00Z"),
                capturedRequest.url().queryParameterValues("showtimes.starts_at"));
        assertNull(capturedRequest.url().queryParameter("title"));

        AwaitResult<List<Movie>> dateAndTitle = new AwaitResult<>();
        repository.getUpcomingMoviesOnShowtimeDate("2026-12-07", "  Mai  ", dateAndTitle);
        assertTrue(dateAndTitle.await().isSuccess());
        assertEquals(java.util.Arrays.asList("gte.2026-12-06T17:00:00Z", "lt.2026-12-07T17:00:00Z"),
                capturedRequest.url().queryParameterValues("showtimes.starts_at"));
        assertEquals("ilike.*Mai*", capturedRequest.url().queryParameter("title"));
        assertEquals("eq.PUBLISHED", capturedRequest.url().queryParameter("publication_status"));
        assertEquals("eq.SCHEDULED", capturedRequest.url().queryParameter("showtimes.status"));
        assertTrue(capturedRequest.url().queryParameter("select").contains("showtimes!inner"));
    }

    @Test
    public void todayOnlyQueriesShowtimesThatHaveNotStarted() throws Exception {
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.getUpcomingMoviesOnShowtimeDate("2026-11-06", "", callback);
        assertTrue(callback.await().isSuccess());
        assertEquals(java.util.Arrays.asList("gt.2026-11-06T00:00:00.000Z", "lt.2026-11-06T17:00:00Z"),
                capturedRequest.url().queryParameterValues("showtimes.starts_at"));
    }

    @Test
    public void pastAndInvalidDatesDoNotQueryUpcomingMovies() throws Exception {
        AwaitResult<List<Movie>> past = new AwaitResult<>();
        repository.getUpcomingMoviesOnShowtimeDate("2026-11-05", "", past);
        assertTrue(past.await().getData().isEmpty());

        AwaitResult<List<Movie>> invalid = new AwaitResult<>();
        repository.getUpcomingMoviesOnShowtimeDate("2026-11-31", "", invalid);
        assertEquals(ApiResult.ErrorType.VALIDATION, invalid.await().getErrorType());
        assertNull(capturedRequest);
    }

    @Test
    public void detailReturnsOneMovie() throws Exception {
        json = "[{\"id\":\"" + MOVIE_ID + "\",\"title\":\"Mai\"}]";
        AwaitResult<Movie> callback = new AwaitResult<>();
        repository.getMovieById(MOVIE_ID, callback);
        assertEquals("Mai", callback.await().getData().getTitle());
        assertEquals("eq.PUBLISHED", capturedRequest.url().queryParameter("publication_status"));
    }

    @Test
    public void searchEncodesKeywordAndRestrictsCategory() throws Exception {
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.searchMoviesByCategory(MovieCategory.UPCOMING,
                "  Mai & Me,(2026)  ", callback);
        assertTrue(callback.await().isSuccess());
        assertEquals("ilike.*Mai & Me,(2026)*", capturedRequest.url().queryParameter("title"));
        assertEquals("eq.PUBLISHED", capturedRequest.url().queryParameter("publication_status"));
        assertEquals("gt.2026-11-06", capturedRequest.url().queryParameter("release_date"));
    }

    @Test
    public void httpErrorsAreNotEmptySuccess() throws Exception {
        for (int code : new int[] {400, 401, 403, 404, 500}) {
            status = code;
            json = "{\"message\":\"DO_NOT_EXPOSE_SERVER_DETAILS\"}";
            AwaitResult<List<Movie>> callback = new AwaitResult<>();
            repository.getMoviesByCategory(MovieCategory.NOW_SHOWING, callback);
            ApiResult<List<Movie>> result = callback.await();
            assertFalse(result.isSuccess());
            assertEquals(ApiResult.ErrorType.HTTP, result.getErrorType());
            assertEquals(code, result.getHttpStatus());
            assertFalse(result.getMessage().contains("DO_NOT_EXPOSE"));
        }
    }

    @Test
    public void malformedJsonIsParseError() throws Exception {
        json = "{\"unexpected\":true}";
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.getMoviesByCategory(MovieCategory.NOW_SHOWING, callback);
        assertEquals(ApiResult.ErrorType.PARSE, callback.await().getErrorType());
    }

    @Test
    public void nullJsonIsParseError() throws Exception {
        json = "null";
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.getMoviesByCategory(MovieCategory.NOW_SHOWING, callback);
        assertEquals(ApiResult.ErrorType.PARSE, callback.await().getErrorType());
    }

    @Test
    public void timeoutIsReported() throws Exception {
        networkError = new SocketTimeoutException("sensitive diagnostic");
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.getMoviesByCategory(MovieCategory.NOW_SHOWING, callback);
        assertEquals(ApiResult.ErrorType.TIMEOUT, callback.await().getErrorType());
        assertFalse(callback.result.getMessage().contains("sensitive"));
    }

    @Test
    public void offlineIsReported() throws Exception {
        networkError = new UnknownHostException("private-host");
        AwaitResult<List<Movie>> callback = new AwaitResult<>();
        repository.getMoviesByCategory(MovieCategory.NOW_SHOWING, callback);
        assertEquals(ApiResult.ErrorType.NETWORK, callback.await().getErrorType());
    }

    @Test
    public void invalidArgumentsDoNotSendRequests() throws Exception {
        AwaitResult<Movie> detail = new AwaitResult<>();
        assertNull(repository.getMovieById("invalid", detail));
        assertEquals(ApiResult.ErrorType.VALIDATION, detail.await().getErrorType());
        AwaitResult<List<Movie>> list = new AwaitResult<>();
        assertNull(repository.getMoviesByCategory(MovieCategory.NOW_SHOWING, 101, 0, list));
        assertEquals(ApiResult.ErrorType.VALIDATION, list.await().getErrorType());
        AwaitResult<List<Movie>> search = new AwaitResult<>();
        assertNull(repository.searchMoviesByCategory(MovieCategory.UPCOMING, "  ", search));
        assertEquals(ApiResult.ErrorType.VALIDATION, search.await().getErrorType());
        AwaitResult<List<Movie>> category = new AwaitResult<>();
        assertNull(repository.getMoviesByCategory(null, category));
        assertEquals(ApiResult.ErrorType.VALIDATION, category.await().getErrorType());
        assertNull(capturedRequest);
    }

    @Test
    public void unknownFailureHasSafeMessage() {
        ApiResult<Object> result = ApiErrorHandler.fromThrowable(new RuntimeException("secret"));
        assertEquals(ApiResult.ErrorType.UNKNOWN, result.getErrorType());
        assertFalse(result.getMessage().contains("secret"));
    }

    private static class AwaitResult<T> implements RepositoryCallback<T> {
        private final CountDownLatch latch = new CountDownLatch(1);
        private ApiResult<T> result;

        @Override
        public void onResult(ApiResult<T> result) {
            this.result = result;
            latch.countDown();
        }

        ApiResult<T> await() throws InterruptedException {
            assertTrue("Callback did not complete", latch.await(5, TimeUnit.SECONDS));
            return result;
        }
    }
}
