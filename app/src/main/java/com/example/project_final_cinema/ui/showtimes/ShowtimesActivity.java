package com.example.project_final_cinema.ui.showtimes;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.os.BundleCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.data.ServerClock;
import com.example.project_final_cinema.model.Cinema;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.ScreeningRoom;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.model.ShowtimeDate;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.home.PosterUrlResolver;
import com.example.project_final_cinema.ui.seats.SeatSelectionActivity;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ShowtimesActivity extends AppCompatActivity {
    public static final String EXTRA_MOVIE_ID = "movie_id";
    private static final String STATE_PENDING_SEATS = "pending_seats";
    private static final String STATE_SALES_END = "pending_sales_end";

    private ShowtimesViewModel viewModel;
    private View scrollShowtimes;
    private View bottomBar;
    private View progress;
    private View emptyView;
    private View errorContainer;
    private TextView errorText;
    private Button retryButton;

    private View movieSummaryCard;
    private ImageView moviePoster;
    private TextView tvMovieAge;
    private TextView tvMovieFormat;
    private TextView tvMovieRating;
    private TextView tvMovieTitle;
    private TextView tvMovieGenre;
    private TextView tvMovieDuration;

    private TextView tvMonthYearHeader;
    private RecyclerView rvDates;
    private DateAdapter dateAdapter;

    private TextView tvSelectedDateIndicator;
    private RecyclerView rvShowtimes;
    private ShowtimeSlotAdapter showtimeSlotAdapter;

    private TextView tvSummarySelectedSlot;
    private Button btnContinueToSeats;
    private Intent pendingSeatSelection;
    private long pendingSalesEnd;
    private final ActivityResultLauncher<Intent> loginLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent seats = pendingSeatSelection;
                pendingSeatSelection = null;
                if (result.getResultCode() != RESULT_OK || seats == null || !hasSession()) return;
                if (ServerClock.now() >= pendingSalesEnd) {
                    viewModel.revalidateSelection();
                    Toast.makeText(this, R.string.booking_showtime_closed, Toast.LENGTH_LONG).show();
                    return;
                }
                startActivity(seats);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingSeatSelection = BundleCompat.getParcelable(
                    savedInstanceState, STATE_PENDING_SEATS, Intent.class);
            pendingSalesEnd = savedInstanceState.getLong(STATE_SALES_END);
        }
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_showtimes);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.showtimesRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        initViews();
        setupRecyclerViews();
        setupListeners();

        viewModel = new ViewModelProvider(this, new ShowtimesViewModel.Factory(getApplicationContext()))
                .get(ShowtimesViewModel.class);

        observeViewModel();

        String movieId = getIntent().getStringExtra(EXTRA_MOVIE_ID);
        viewModel.loadShowtimes(movieId);
    }

    private void initViews() {
        scrollShowtimes = findViewById(R.id.scroll_showtimes);
        bottomBar = findViewById(R.id.fl_showtimes_bottom_bar);
        progress = findViewById(R.id.progressShowtimes);
        emptyView = findViewById(R.id.tvShowtimesEmpty);
        errorContainer = findViewById(R.id.showtimesErrorContainer);
        errorText = findViewById(R.id.tvShowtimesError);
        retryButton = findViewById(R.id.btnRetryShowtimes);

        movieSummaryCard = findViewById(R.id.ll_movie_summary_card);
        moviePoster = findViewById(R.id.iv_showtime_movie_poster);
        tvMovieAge = findViewById(R.id.tv_showtime_movie_age);
        tvMovieFormat = findViewById(R.id.tv_showtime_movie_format);
        tvMovieRating = findViewById(R.id.tv_showtime_movie_rating);
        tvMovieTitle = findViewById(R.id.tv_showtime_movie_title);
        tvMovieGenre = findViewById(R.id.tv_showtime_movie_genre);
        tvMovieDuration = findViewById(R.id.tv_showtime_movie_duration);

        tvMonthYearHeader = findViewById(R.id.tv_month_year_header);
        rvDates = findViewById(R.id.rv_dates);

        tvSelectedDateIndicator = findViewById(R.id.tv_selected_date_indicator);
        rvShowtimes = findViewById(R.id.rv_showtimes);

        tvSummarySelectedSlot = findViewById(R.id.tv_summary_selected_slot);
        btnContinueToSeats = findViewById(R.id.btn_continue_to_seats);
    }

    private void setupRecyclerViews() {
        dateAdapter = new DateAdapter(dateModel -> viewModel.selectDate(dateModel));
        rvDates.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        rvDates.setAdapter(dateAdapter);

        showtimeSlotAdapter = new ShowtimeSlotAdapter(showtime -> viewModel.selectShowtime(showtime));
        rvShowtimes.setLayoutManager(new LinearLayoutManager(this));
        rvShowtimes.setAdapter(showtimeSlotAdapter);
    }

    private void setupListeners() {
        findViewById(R.id.btn_back_showtimes).setOnClickListener(v -> finish());
        retryButton.setOnClickListener(v -> viewModel.retry());

        if (btnContinueToSeats != null) {
            btnContinueToSeats.setEnabled(false);
            btnContinueToSeats.setText(R.string.btn_continue_seat_selection);
            btnContinueToSeats.setOnClickListener(v -> openSeatSelection());
        }
    }

    private void observeViewModel() {
        viewModel.getMovie().observe(this, this::bindMovieSummary);
        viewModel.getDateList().observe(this, dates -> {
            ShowtimeDate currentSelected = viewModel.getSelectedDate().getValue();
            String selectedYmd = currentSelected != null ? currentSelected.getDateYmd() : null;
            dateAdapter.setDates(dates, selectedYmd);
        });

        viewModel.getSelectedDate().observe(this, dateModel -> {
            if (dateModel != null) {
                tvMonthYearHeader.setText("THÁNG " + dateModel.getMonthYear());
                String dayLabel = dateModel.getDayOfWeek() + ", " + dateModel.getDayOfMonth() + "/" + dateModel.getMonthYear();
                tvSelectedDateIndicator.setText(dayLabel);
                dateAdapter.setSelectedDateYmd(dateModel.getDateYmd());
            }
        });

        viewModel.getShowtimesForDate().observe(this, showtimes -> {
            Showtime currentSelected = viewModel.getSelectedShowtime().getValue();
            String selectedId = currentSelected != null ? currentSelected.getId() : null;
            showtimeSlotAdapter.setShowtimes(showtimes, selectedId);
        });

        viewModel.getSelectedShowtime().observe(this, showtime -> {
            bindSelectedShowtime(showtime);
            String selectedId = showtime != null ? showtime.getId() : null;
            showtimeSlotAdapter.setSelectedShowtimeId(selectedId);
            if (btnContinueToSeats != null) {
                boolean hasSelection = showtime != null && showtime.getId() != null && showtime.isEligibleForSelection(ServerClock.now());
                btnContinueToSeats.setEnabled(hasSelection);
            }
        });

        viewModel.getLoadingState().observe(this, ignored -> renderState());
        viewModel.getErrorMessage().observe(this, ignored -> renderState());
        viewModel.getEmptyState().observe(this, ignored -> renderState());
    }

    private void bindMovieSummary(Movie movie) {
        if (movieSummaryCard == null) return;
        if (movie == null) {
            movieSummaryCard.setVisibility(View.GONE);
            return;
        }
        movieSummaryCard.setVisibility(View.VISIBLE);

        String name = movie.getTitle();
        if (name == null || name.trim().isEmpty()) {
            name = getString(R.string.movie_untitled);
        }
        tvMovieTitle.setText(name);

        String ageRating = movie.getAgeRating();
        if (ageRating != null && !ageRating.trim().isEmpty()) {
            tvMovieAge.setText(ageRating.trim());
            tvMovieAge.setVisibility(View.VISIBLE);
        } else {
            tvMovieAge.setVisibility(View.GONE);
        }

        Integer duration = movie.getDurationMinutes();
        if (duration != null && duration > 0) {
            tvMovieDuration.setText(getString(R.string.movie_duration, duration));
            tvMovieDuration.setVisibility(View.VISIBLE);
        } else {
            tvMovieDuration.setVisibility(View.GONE);
        }

        String genres = movie.getGenreDisplayText();
        if (genres != null && !genres.trim().isEmpty()) {
            tvMovieGenre.setText(genres.trim());
            tvMovieGenre.setVisibility(View.VISIBLE);
        } else {
            tvMovieGenre.setVisibility(View.GONE);
        }

        if (tvMovieFormat != null) tvMovieFormat.setVisibility(View.GONE);
        if (tvMovieRating != null) tvMovieRating.setVisibility(View.GONE);

        Glide.with(this)
                .load(PosterUrlResolver.resolve(movie.getPosterPath()))
                .placeholder(R.drawable.movie_poster_placeholder)
                .error(R.drawable.movie_poster_placeholder)
                .fallback(R.drawable.movie_poster_placeholder)
                .centerCrop()
                .into(moviePoster);
    }

    private void bindSelectedShowtime(Showtime showtime) {
        if (showtime == null) {
            tvSummarySelectedSlot.setText("Vui lòng chọn suất chiếu");
            return;
        }

        String timeStr = showtime.getFormattedStartTime();
        if (timeStr == null || timeStr.isEmpty()) timeStr = "00:00";

        String room = showtime.getRoomName();
        String cinema = showtime.getCinemaName();
        String hallInfo;
        if (!cinema.isEmpty() && !room.isEmpty()) {
            hallInfo = room + " (" + cinema + ")";
        } else if (!room.isEmpty()) {
            hallInfo = room;
        } else if (!cinema.isEmpty()) {
            hallInfo = cinema;
        } else {
            hallInfo = "Phòng chiếu";
        }

        tvSummarySelectedSlot.setText(timeStr + " • " + hallInfo);
    }

    private void openSeatSelection() {
        Showtime showtime = viewModel.getSelectedShowtime().getValue();
        Movie movie = viewModel.getMovie().getValue();
        if (showtime == null || movie == null || !showtime.isEligibleForSelection(ServerClock.now())) {
            viewModel.revalidateSelection();
            Toast.makeText(this, "Vui lòng chọn một suất chiếu hợp lệ.", Toast.LENGTH_SHORT).show();
            return;
        }
        Long standardPrice = showtime.getPriceForCategory("STANDARD");
        Long vipPrice = showtime.getPriceForCategory("VIP");
        if (standardPrice == null && vipPrice == null) {
            Toast.makeText(this, "Suất chiếu chưa được cấu hình giá vé.", Toast.LENGTH_LONG).show();
            return;
        }
        if (standardPrice == null) standardPrice = vipPrice;
        if (vipPrice == null) vipPrice = standardPrice;
        Intent intent = new Intent(this, SeatSelectionActivity.class);
        intent.putExtra(SeatSelectionActivity.EXTRA_SHOWTIME_ID, showtime.getId());
        intent.putExtra(SeatSelectionActivity.EXTRA_MOVIE_TITLE, movie.getTitle());
        intent.putExtra(SeatSelectionActivity.EXTRA_MOVIE_AGE, movie.getAgeRating());
        intent.putExtra(SeatSelectionActivity.EXTRA_MOVIE_GENRES, movie.getGenreDisplayText());
        intent.putExtra(SeatSelectionActivity.EXTRA_MOVIE_POSTER, movie.getPosterPath());
        intent.putExtra(SeatSelectionActivity.EXTRA_MOVIE_DURATION,
                movie.getDurationMinutes() != null ? movie.getDurationMinutes() : 0);
        intent.putExtra(SeatSelectionActivity.EXTRA_SHOW_DATE, showtime.getFormattedDate());
        intent.putExtra(SeatSelectionActivity.EXTRA_SHOW_TIME, showtime.getFormattedStartTime());
        intent.putExtra(SeatSelectionActivity.EXTRA_ROOM, showtime.getRoomName());
        intent.putExtra(SeatSelectionActivity.EXTRA_CINEMA, showtime.getCinemaName());
        intent.putExtra(SeatSelectionActivity.EXTRA_STANDARD_PRICE, standardPrice);
        intent.putExtra(SeatSelectionActivity.EXTRA_VIP_PRICE, vipPrice);
        if (hasSession()) {
            startActivity(intent);
        } else if (pendingSeatSelection == null) {
            pendingSeatSelection = intent;
            Date salesClose = showtime.getSalesCloseAtDate();
            long startsAt = showtime.getStartsAtDate().getTime();
            pendingSalesEnd = salesClose == null ? startsAt : Math.min(startsAt, salesClose.getTime());
            loginLauncher.launch(new Intent(this, LoginActivity.class));
        }
    }

    private void renderState() {
        boolean loading = Boolean.TRUE.equals(viewModel.getLoadingState().getValue());
        boolean empty = Boolean.TRUE.equals(viewModel.getEmptyState().getValue());
        String error = viewModel.getErrorMessage().getValue();

        scrollShowtimes.setVisibility(View.VISIBLE);
        bottomBar.setVisibility(View.VISIBLE);

        progress.setVisibility(loading ? View.VISIBLE : View.GONE);

        boolean showError = !loading && error != null && !empty;
        errorContainer.setVisibility(showError ? View.VISIBLE : View.GONE);
        if (showError) {
            errorText.setText(error);
        }

        boolean showEmpty = !loading && error == null && empty;
        emptyView.setVisibility(showEmpty ? View.VISIBLE : View.GONE);

        boolean showShowtimesList = !loading && error == null && !empty;
        rvShowtimes.setVisibility(showShowtimesList ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putParcelable(STATE_PENDING_SEATS, pendingSeatSelection);
        outState.putLong(STATE_SALES_END, pendingSalesEnd);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.revalidateSelection();
        }
    }

    private boolean hasSession() {
        return SessionManager.getInstance(getApplicationContext()).hasSession();
    }
}
