package com.example.project_final_cinema.ui.home;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.auth.LoginViewModel;
import com.example.project_final_cinema.ui.moviedetail.MovieDetailActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class HomeActivity extends AppCompatActivity {
    private static final long SEARCH_DELAY_MS = 400;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private HomeViewModel viewModel;
    private RecyclerView movieList;
    private View progress;
    private View errorContainer;
    private TextView errorText;
    private TextView emptyText;
    private EditText searchInput;
    private Runnable pendingSearch;
    private LoginViewModel authViewModel;
    private boolean leavingForLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (requireLogin()) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_home);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.homeRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        viewModel = new ViewModelProvider(this, new HomeViewModel.Factory(getApplicationContext()))
                .get(HomeViewModel.class);
        movieList = findViewById(R.id.rvMovieList);
        progress = findViewById(R.id.progressMovies);
        errorContainer = findViewById(R.id.movieErrorContainer);
        errorText = findViewById(R.id.tvMoviesError);
        emptyText = findViewById(R.id.tvMoviesEmpty);
        searchInput = findViewById(R.id.etSearchMovie);
        MovieAdapter adapter = new MovieAdapter(this::onMovieSelected);
        movieList.setLayoutManager(new LinearLayoutManager(this));
        movieList.setAdapter(adapter);
        viewModel.getMovies().observe(this, movies -> adapter.submitList(movies));
        viewModel.getLoadingState().observe(this, ignored -> renderState());
        viewModel.getErrorMessage().observe(this, ignored -> renderState());
        viewModel.getEmptyState().observe(this, ignored -> renderState());
        findViewById(R.id.btnRetryMovies).setOnClickListener(view -> {
            cancelPendingSearch();
            viewModel.refreshMovies();
        });
        configureSearch();
        configureLogout();
        viewModel.loadMovies();
    }

    private void configureLogout() {
        authViewModel = new ViewModelProvider(this).get(LoginViewModel.class);
        authViewModel.getLogoutMessage().observe(this, message -> {
            if (message == null) return;
            authViewModel.consumeLogoutMessage();
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            openLogin();
        });
        BottomNavigationView navigation = findViewById(R.id.bottomNavigationView);
        navigation.setOnItemSelectedListener(item -> {
            if (item.getItemId() != R.id.nav_profile) return item.getItemId() == R.id.nav_home;
            if (!Boolean.TRUE.equals(authViewModel.getLoading().getValue())) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.auth_account_title)
                        .setMessage(R.string.auth_logout_confirm)
                        .setNegativeButton(R.string.auth_cancel, null)
                        .setPositiveButton(R.string.auth_logout, (dialog, which) -> authViewModel.logout())
                        .show();
            }
            return false;
        });
        authViewModel.getLoading().observe(this, loading -> navigation.setEnabled(!Boolean.TRUE.equals(loading)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        requireLogin();
    }

    private boolean requireLogin() {
        SessionManager session = SessionManager.getInstance(getApplicationContext());
        if (session.getAccessToken() == null) {
            openLogin();
            return true;
        }
        return false;
    }

    private void openLogin() {
        if (leavingForLogin) return;
        leavingForLogin = true;
        cancelPendingSearch();
        startActivity(new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private void configureSearch() {
        searchInput.setText(viewModel.getSearchQuery());
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (!viewModel.setSearchQuery(text.toString())) return;
                cancelPendingSearch();
                pendingSearch = () -> viewModel.loadMovies();
                searchHandler.postDelayed(pendingSearch, SEARCH_DELAY_MS);
            }
            @Override public void afterTextChanged(Editable text) {}
        });
        searchInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return false;
            cancelPendingSearch();
            viewModel.loadMovies();
            InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
            return true;
        });
        findViewById(R.id.btnHeaderSearch).setOnClickListener(view -> {
            searchInput.requestFocus();
            InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void renderState() {
        boolean loading = Boolean.TRUE.equals(viewModel.getLoadingState().getValue());
        boolean empty = Boolean.TRUE.equals(viewModel.getEmptyState().getValue());
        String error = viewModel.getErrorMessage().getValue();
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        errorContainer.setVisibility(!loading && (error != null || empty) ? View.VISIBLE : View.GONE);
        errorText.setVisibility(error != null ? View.VISIBLE : View.GONE);
        errorText.setText(error);
        emptyText.setText(viewModel.getSearchQuery().isEmpty() ? R.string.movie_empty : R.string.movie_search_empty);
        emptyText.setVisibility(!loading && error == null && empty ? View.VISIBLE : View.GONE);
        movieList.setVisibility(!loading && error == null && !empty ? View.VISIBLE : View.GONE);
    }

    protected void onMovieSelected(Movie movie) {
        if (movie == null || movie.getId() == null || movie.getId().trim().isEmpty()) return;
        Intent intent = new Intent(this, MovieDetailActivity.class);
        intent.putExtra(MovieDetailActivity.EXTRA_MOVIE_ID, movie.getId());
        startActivity(intent);
    }

    private void cancelPendingSearch() {
        if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
        pendingSearch = null;
    }

    @Override
    protected void onDestroy() {
        cancelPendingSearch();
        super.onDestroy();
    }
}
