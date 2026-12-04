package com.example.project_final_cinema.ui.home;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStore;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.MovieCategory;
import com.example.project_final_cinema.network.MovieApi;
import com.example.project_final_cinema.repository.MovieRepository;
import java.io.IOException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import okhttp3.Request;
import okhttp3.ResponseBody;
import okio.Timeout;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import static org.junit.Assert.*;

public class HomeViewModelTest {
    @Rule public InstantTaskExecutorRule executorRule = new InstantTaskExecutorRule();
    private FakeMovieApi api;
    private HomeViewModel viewModel;

    @Before
    public void setUp() {
        api = new FakeMovieApi();
        viewModel = new HomeViewModel(new MovieRepository(api, false));
    }

    @Test
    public void loadShowsLoadingThenSuccessWithoutDuplicateRequests() {
        viewModel.loadMovies();
        viewModel.loadMovies();
        assertEquals(1, api.calls.size());
        assertEquals(MovieCategory.NOW_SHOWING, viewModel.getSelectedCategory().getValue());
        assertEquals("NOW", api.lastEndpoint);
        assertEquals(Boolean.TRUE, viewModel.getLoadingState().getValue());
        Movie movie = movie("one");
        api.calls.get(0).complete(Collections.singletonList(movie));
        assertEquals(Boolean.FALSE, viewModel.getLoadingState().getValue());
        assertEquals(Boolean.FALSE, viewModel.getEmptyState().getValue());
        assertNull(viewModel.getErrorMessage().getValue());
        assertEquals(movie, viewModel.getMovies().getValue().get(0));
        viewModel.loadMovies();
        assertEquals(1, api.calls.size());
    }

    @Test
    public void emptyResponseIsEmptyStateNotError() {
        viewModel.loadMovies();
        api.calls.get(0).complete(Collections.emptyList());
        assertEquals(Boolean.TRUE, viewModel.getEmptyState().getValue());
        assertEquals(Boolean.FALSE, viewModel.getLoadingState().getValue());
        assertNull(viewModel.getErrorMessage().getValue());
    }

    @Test
    public void offlineCanRetryAndRecover() {
        viewModel.loadMovies();
        api.calls.get(0).fail(new UnknownHostException());
        assertNotNull(viewModel.getErrorMessage().getValue());
        assertEquals(Boolean.FALSE, viewModel.getEmptyState().getValue());
        assertEquals(Boolean.FALSE, viewModel.getLoadingState().getValue());
        viewModel.refreshMovies();
        assertNull(viewModel.getErrorMessage().getValue());
        assertEquals(Boolean.TRUE, viewModel.getLoadingState().getValue());
        api.calls.get(1).complete(Collections.singletonList(movie("recovered")));
        assertEquals("recovered", viewModel.getMovies().getValue().get(0).getTitle());
    }

    @Test
    public void httpErrorDoesNotShowEmptyState() {
        viewModel.loadMovies();
        api.calls.get(0).callback.onResponse(api.calls.get(0),
                Response.error(403, ResponseBody.create(null, "{}")));
        assertNotNull(viewModel.getErrorMessage().getValue());
        assertEquals(Boolean.FALSE, viewModel.getEmptyState().getValue());
    }

    @Test
    public void searchCancelsOldRequestAndBlankRestoresPublishedList() {
        viewModel.loadMovies();
        ControlledCall first = api.calls.get(0);
        assertTrue(viewModel.setSearchQuery("  Mai  "));
        assertTrue(first.canceled);
        assertEquals(1, api.calls.size()); // Waiting for Activity debounce.
        viewModel.loadMovies();
        assertEquals("ilike.*Mai*", api.lastFilter);
        assertEquals("NOW_SEARCH", api.lastEndpoint);
        first.complete(Collections.singletonList(movie("stale")));
        assertTrue(viewModel.getMovies().getValue().isEmpty());
        api.calls.get(1).complete(Collections.singletonList(movie("Mai")));
        assertEquals("Mai", viewModel.getMovies().getValue().get(0).getTitle());
        assertFalse(viewModel.setSearchQuery("Mai "));
        viewModel.loadMovies();
        assertEquals(2, api.calls.size());
        viewModel.setSearchQuery("  ");
        viewModel.loadMovies();
        assertNull(api.lastFilter);
        assertEquals("NOW", api.lastEndpoint);
    }

    @Test
    public void changingQueryRepeatedlyOnlyLoadsLatestQuery() {
        viewModel.setSearchQuery("M");
        viewModel.setSearchQuery("Ma");
        viewModel.setSearchQuery("Mai");
        assertEquals(0, api.calls.size());
        viewModel.loadMovies();
        assertEquals(1, api.calls.size());
        assertEquals("ilike.*Mai*", api.lastFilter);
    }

    @Test
    public void changingCategoryCancelsOldRequestAndLoadsUpcomingWithCurrentSearch() {
        viewModel.setSearchQuery("Mai");
        viewModel.loadMovies();
        ControlledCall nowSearch = api.calls.get(0);
        viewModel.setCategory(MovieCategory.UPCOMING);
        assertTrue(nowSearch.canceled);
        assertEquals(MovieCategory.UPCOMING, viewModel.getSelectedCategory().getValue());
        assertEquals(2, api.calls.size());
        assertEquals("UPCOMING_SEARCH", api.lastEndpoint);
        assertEquals("ilike.*Mai*", api.lastFilter);
        nowSearch.complete(Collections.singletonList(movie("stale")));
        assertTrue(viewModel.getMovies().getValue().isEmpty());
        api.calls.get(1).complete(Collections.singletonList(movie("future")));
        assertEquals("future", viewModel.getMovies().getValue().get(0).getTitle());
    }

    @Test
    public void invalidSearchReturnsValidationWithoutStuckLoading() {
        String longQuery = String.join("", Collections.nCopies(201, "a"));
        viewModel.setSearchQuery(longQuery);
        viewModel.loadMovies();
        assertEquals(Boolean.FALSE, viewModel.getLoadingState().getValue());
        assertNotNull(viewModel.getErrorMessage().getValue());
        assertTrue(api.calls.isEmpty());
    }

    @Test
    public void recreationKeepsLoadedViewModelAndDoesNotFetchAgain() {
        ViewModelStore store = new ViewModelStore();
        ViewModelProvider.Factory factory = new ViewModelProvider.Factory() {
            @Override public <T extends ViewModel> T create(Class<T> type) {
                return type.cast(viewModel);
            }
        };
        HomeViewModel first = new ViewModelProvider(store, factory).get(HomeViewModel.class);
        first.loadMovies();
        api.calls.get(0).complete(Collections.singletonList(movie("retained")));
        HomeViewModel recreated = new ViewModelProvider(store, factory).get(HomeViewModel.class);
        recreated.loadMovies();
        assertSame(first, recreated);
        assertEquals(1, api.calls.size());
        assertEquals("retained", recreated.getMovies().getValue().get(0).getTitle());
        store.clear();
    }

    @Test
    public void clearingCancelsRequestAndIgnoresLateCallback() {
        viewModel.loadMovies();
        ControlledCall call = api.calls.get(0);
        viewModel.onCleared();
        assertTrue(call.canceled);
        call.complete(Collections.singletonList(movie("late")));
        assertTrue(viewModel.getMovies().getValue().isEmpty());
        viewModel.refreshMovies();
        assertEquals(1, api.calls.size());
    }

    private Movie movie(String title) {
        Movie movie = new Movie();
        movie.setTitle(title);
        return movie;
    }


    private static class FakeMovieApi implements MovieApi {
        final List<ControlledCall> calls = new ArrayList<>();
        String lastFilter;
        String lastEndpoint;

        @Override
        public Call<List<Movie>> getAllPublishedMovies(
                int limit, int offset, String order) {
            lastFilter = null;
            lastEndpoint = "ALL";
            return newCall();
        }

        @Override
        public Call<List<Movie>> searchAllPublishedMovies(
                String filter, int limit, int offset, String order) {
            lastFilter = filter;
            lastEndpoint = "ALL_SEARCH";
            return newCall();
        }

        @Override
        public Call<List<Movie>> getNowShowingMovies(
                String releaseDate, String showtimeStatus,
                String showtimeEnd, int limit, int offset, String order) {
            lastFilter = null;
            lastEndpoint = "NOW";
            return newCall();
        }

        @Override
        public Call<List<Movie>> getUpcomingMovies(
                String releaseDate, int limit, int offset, String order) {
            lastFilter = null;
            lastEndpoint = "UPCOMING";
            return newCall();
        }

        @Override
        public Call<List<Movie>> searchNowShowingMovies(
                String filter, String releaseDate,
                String showtimeStatus, String showtimeEnd,
                int limit, int offset, String order) {
            lastFilter = filter;
            lastEndpoint = "NOW_SEARCH";
            return newCall();
        }

        @Override
        public Call<List<Movie>> searchUpcomingMovies(
                String filter, String releaseDate,
                int limit, int offset, String order) {
            lastFilter = filter;
            lastEndpoint = "UPCOMING_SEARCH";
            return newCall();
        }

        @Override
        public Call<List<Movie>> getMovieById(String filter) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Call<List<Movie>> getUpcomingMoviesOnShowtimeDate(String releaseDate, String filter,
                List<String> startFilters, int limit, String order) {
            return newCall();
        }

        ControlledCall newCall() {
            ControlledCall call = new ControlledCall();
            calls.add(call);
            return call;
        }
    }


    private static class ControlledCall implements Call<List<Movie>> {
        Callback<List<Movie>> callback;
        boolean canceled;
        boolean executed;

        void complete(List<Movie> movies) { callback.onResponse(this, Response.success(movies)); }
        void fail(Throwable error) { callback.onFailure(this, error); }
        @Override public void enqueue(Callback<List<Movie>> callback) { this.callback = callback; executed = true; }
        @Override public Response<List<Movie>> execute() throws IOException { throw new UnsupportedOperationException(); }
        @Override public boolean isExecuted() { return executed; }
        @Override public void cancel() { canceled = true; }
        @Override public boolean isCanceled() { return canceled; }
        @Override public Call<List<Movie>> clone() { return new ControlledCall(); }
        @Override public Request request() { return new Request.Builder().url("https://test.invalid/").build(); }
        @Override public Timeout timeout() { return Timeout.NONE; }
    }
}
