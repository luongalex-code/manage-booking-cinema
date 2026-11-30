package com.example.project_final_cinema.ui.home;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.graphics.Typeface;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.MovieCategory;
import com.example.project_final_cinema.model.Profile;
import com.example.project_final_cinema.repository.ProfileRepository;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.auth.LoginViewModel;
import com.example.project_final_cinema.ui.moviedetail.MovieDetailActivity;
import com.example.project_final_cinema.ui.profile.ProfileActivity;
import com.example.project_final_cinema.ui.tickets.MyTicketsActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;
import retrofit2.Call;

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
    private View nowShowingTab;
    private View upcomingTab;
    private Runnable pendingSearch;
    private LoginViewModel authViewModel;
    private Call<List<Profile>> profileCall;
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
        nowShowingTab = findViewById(R.id.btn_tab_now_showing);
        upcomingTab = findViewById(R.id.btn_tab_upcoming);
        MovieAdapter adapter = new MovieAdapter(this::onMovieSelected);
        movieList.setLayoutManager(new LinearLayoutManager(this));
        movieList.setAdapter(adapter);
        viewModel.getMovies().observe(this, movies -> adapter.submitList(movies));
        viewModel.getLoadingState().observe(this, ignored -> renderState());
        viewModel.getErrorMessage().observe(this, ignored -> renderState());
        viewModel.getEmptyState().observe(this, ignored -> renderState());
        viewModel.getSelectedCategory().observe(this, category -> {
            renderCategoryTabs(category);
            renderState();
        });
        findViewById(R.id.btnRetryMovies).setOnClickListener(view -> {
            cancelPendingSearch();
            viewModel.refreshMovies();
        });
        configureCategoryTabs();
        configureSearch();
        configureLogout();
        configureNotifications();
        viewModel.loadMovies();
    }

    private void configureCategoryTabs() {
        nowShowingTab.setOnClickListener(view -> {
            cancelPendingSearch();
            viewModel.setCategory(MovieCategory.NOW_SHOWING);
        });
        upcomingTab.setOnClickListener(view -> {
            cancelPendingSearch();
            viewModel.setCategory(MovieCategory.UPCOMING);
        });
        renderCategoryTabs(viewModel.getSelectedCategory().getValue());
    }

    private void renderCategoryTabs(MovieCategory category) {
        boolean nowShowing = category != MovieCategory.UPCOMING;
        styleCategoryTab((TextView) nowShowingTab, nowShowing);
        styleCategoryTab((TextView) upcomingTab, !nowShowing);
    }

    private void styleCategoryTab(TextView tab, boolean selected) {
        tab.setSelected(selected);
        tab.setEnabled(!selected);
        tab.setBackgroundResource(selected ? R.drawable.bg_chip_selected : android.R.color.transparent);
        tab.setTextColor(ContextCompat.getColor(this,
                selected ? R.color.white : R.color.text_secondary));
        tab.setTypeface(tab.getTypeface(), selected ? Typeface.BOLD : Typeface.NORMAL);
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
            if (item.getItemId() == R.id.nav_tickets) {
                startActivity(new Intent(this, MyTicketsActivity.class));
                return false;
            }
            if (item.getItemId() == R.id.nav_profile) {
                startActivity(new Intent(this, ProfileActivity.class));
                return false;
            }
            return item.getItemId() == R.id.nav_home;
        });
        authViewModel.getLoading().observe(this, loading -> navigation.setEnabled(!Boolean.TRUE.equals(loading)));
    }

    private void configureNotifications() {
        findViewById(R.id.view_notification_dot).setVisibility(View.GONE);
        findViewById(R.id.fl_btn_notification).setOnClickListener(view ->
                startActivity(new Intent(this, MyTicketsActivity.class)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!requireLogin()) loadCurrentUserName();
    }

    private void loadCurrentUserName() {
        if (profileCall != null) profileCall.cancel();
        TextView userName = findViewById(R.id.tv_user_fullname);
        profileCall = ProfileRepository.getInstance(this).getCurrentProfile(result -> {
            profileCall = null;
            if (isFinishing() || isDestroyed() || !result.isSuccess() || result.getData() == null) return;
            userName.setText(getString(R.string.greeting_user_name,
                    result.getData().getDisplayName()));
        });
    }

    private boolean requireLogin() {
        SessionManager session = SessionManager.getInstance(getApplicationContext());
        if (!session.hasSession()) {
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
        MovieCategory category = viewModel.getSelectedCategory().getValue();
        boolean upcoming = category == MovieCategory.UPCOMING;
        if (viewModel.getSearchQuery().isEmpty()) {
            emptyText.setText(upcoming ? R.string.movie_upcoming_empty
                    : R.string.movie_now_showing_empty);
        } else {
            emptyText.setText(upcoming ? R.string.movie_upcoming_search_empty
                    : R.string.movie_now_showing_search_empty);
        }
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
        if (profileCall != null) profileCall.cancel();
        super.onDestroy();
    }
}
