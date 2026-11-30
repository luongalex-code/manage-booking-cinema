package com.example.project_final_cinema.ui.moviedetail;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.home.PosterUrlResolver;
import com.example.project_final_cinema.ui.showtimes.ShowtimesActivity;
import java.util.Locale;
import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

public class MovieDetailActivity extends AppCompatActivity {
    public static final String EXTRA_MOVIE_ID = "movie_id";

    private MovieDetailViewModel viewModel;
    private View scrollDetail;
    private View bottomActionBar;
    private View progress;
    private View emptyView;
    private View errorContainer;
    private TextView errorText;
    private Button retryButton;

    private ImageView backdropBanner;
    private ImageView detailPoster;
    private TextView tvToolbarTitle;
    private TextView tvDetailTitle;
    private TextView tvBadgeStatus;
    private TextView tvBadgeFormat;
    private TextView tvBadgeAge;
    private TextView tvReleaseNotice;
    private TextView tvChipGenre;
    private TextView tvChipDuration;
    private TextView tvChipLanguage;
    private TextView tvDetailSynopsis;
    private View showtimesTeaser;
    private Button btnViewShowtimes;
    private boolean leavingForLogin;
    private PlayerView trailerPlayerView;
    private View trailerSection;
    private TextView trailerUnavailable;
    private ExoPlayer exoPlayer;
    private String currentTrailerUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (requireLogin()) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_movie_detail);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.detailRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        initViews();
        setupListeners();

        viewModel = new ViewModelProvider(this, new MovieDetailViewModel.Factory(getApplicationContext()))
                .get(MovieDetailViewModel.class);

        viewModel.getMovie().observe(this, this::bindMovieData);
        viewModel.getLoadingState().observe(this, ignored -> renderState());
        viewModel.getErrorMessage().observe(this, ignored -> renderState());
        viewModel.getEmptyState().observe(this, ignored -> renderState());

        String movieId = getIntent().getStringExtra(EXTRA_MOVIE_ID);
        viewModel.loadMovie(movieId);
    }



    private void initViews() {
        scrollDetail = findViewById(R.id.scroll_movie_detail);
        bottomActionBar = findViewById(R.id.fl_bottom_action_bar);
        progress = findViewById(R.id.progressMovieDetail);
        emptyView = findViewById(R.id.tvDetailEmpty);
        errorContainer = findViewById(R.id.detailErrorContainer);
        errorText = findViewById(R.id.tvDetailError);
        retryButton = findViewById(R.id.btnRetryDetail);

        backdropBanner = findViewById(R.id.iv_movie_backdrop_banner);
        detailPoster = findViewById(R.id.iv_movie_detail_poster);
        tvToolbarTitle = findViewById(R.id.tv_toolbar_movie_title);
        tvDetailTitle = findViewById(R.id.tv_detail_title);
        tvBadgeStatus = findViewById(R.id.tv_badge_status);
        tvBadgeFormat = findViewById(R.id.tv_badge_format);
        tvBadgeAge = findViewById(R.id.tv_badge_age);
        tvReleaseNotice = findViewById(R.id.tv_release_notice);
        tvChipGenre = findViewById(R.id.tv_chip_genre);
        tvChipDuration = findViewById(R.id.tv_chip_duration);
        tvChipLanguage = findViewById(R.id.tv_chip_language);
        tvDetailSynopsis = findViewById(R.id.tv_detail_synopsis);
        showtimesTeaser = findViewById(R.id.ll_today_showtimes_teaser);
        btnViewShowtimes = findViewById(R.id.btn_view_showtimes);
        trailerPlayerView = findViewById(R.id.player_view_trailer);
        trailerSection = findViewById(R.id.layout_trailer_section);
        trailerUnavailable = findViewById(R.id.tv_trailer_unavailable);
    }

    private void setupListeners() {
        findViewById(R.id.btn_back_detail).setOnClickListener(v -> finish());
        retryButton.setOnClickListener(v -> viewModel.retry());

        View.OnClickListener showtimesListener = v -> {
            Movie movie = viewModel.getMovie().getValue();
            if (movie != null && movie.getId() != null) {
                Intent intent = new Intent(this, ShowtimesActivity.class);
                intent.putExtra(ShowtimesActivity.EXTRA_MOVIE_ID, movie.getId());
                startActivity(intent);
            }
        };

        if (btnViewShowtimes != null) {
            btnViewShowtimes.setEnabled(true);
            btnViewShowtimes.setText(R.string.btn_view_showtimes);
            btnViewShowtimes.setOnClickListener(showtimesListener);
        }
        if (showtimesTeaser != null) {
            showtimesTeaser.setOnClickListener(showtimesListener);
        }
    }

    private void bindMovieData(Movie movie) {
        if (movie == null) return;

        String name = movie.getTitle();
        if (name == null || name.trim().isEmpty()) {
            name = getString(R.string.movie_untitled);
        }
        tvDetailTitle.setText(name);
        tvToolbarTitle.setText(name);

        String synopsis = movie.getSynopsis();
        tvDetailSynopsis.setText(synopsis != null && !synopsis.trim().isEmpty() ? synopsis
                : getString(R.string.movie_synopsis_missing));

        Integer duration = movie.getDurationMinutes();
        if (duration != null && duration > 0) {
            tvChipDuration.setText(getString(R.string.movie_duration, duration));
            tvChipDuration.setVisibility(View.VISIBLE);
        } else {
            tvChipDuration.setVisibility(View.GONE);
        }

        String ageRating = movie.getAgeRating();
        if (ageRating != null && !ageRating.trim().isEmpty()) {
            tvBadgeAge.setText(ageRating.trim());
            tvBadgeAge.setVisibility(View.VISIBLE);
        } else {
            tvBadgeAge.setVisibility(View.GONE);
        }

        String lang = movie.getLanguageCode();
        if (lang != null && !lang.trim().isEmpty()) {
            tvChipLanguage.setText(lang.trim().toUpperCase(Locale.ROOT));
            tvChipLanguage.setVisibility(View.VISIBLE);
        } else {
            tvChipLanguage.setVisibility(View.GONE);
        }

        String genres = movie.getGenreDisplayText();
        if (!genres.isEmpty()) {
            tvChipGenre.setText(genres);
            tvChipGenre.setVisibility(View.VISIBLE);
        } else {
            tvChipGenre.setVisibility(View.GONE);
        }

        String releaseDate = movie.getReleaseDate();
        if (releaseDate != null && !releaseDate.trim().isEmpty()) {
            tvReleaseNotice.setText(getString(R.string.movie_release_date, releaseDate.trim()));
            tvReleaseNotice.setVisibility(View.VISIBLE);
        } else {
            tvReleaseNotice.setVisibility(View.GONE);
        }

        String status = movie.getPublicationStatus();
        if (status != null && !status.trim().isEmpty()) {
            if ("PUBLISHED".equalsIgnoreCase(status.trim())) {
                tvBadgeStatus.setText(getString(R.string.movie_published));
            } else {
                tvBadgeStatus.setText(status.trim());
            }
            tvBadgeStatus.setVisibility(View.VISIBLE);
        } else {
            tvBadgeStatus.setVisibility(View.GONE);
        }

        if (tvBadgeFormat != null) {
            tvBadgeFormat.setVisibility(View.GONE);
        }

        if (showtimesTeaser != null) {
            showtimesTeaser.setVisibility(View.GONE);
        }

        String backdropPath = movie.getBackdropPath();

        if (backdropPath == null || backdropPath.trim().isEmpty()) {
            backdropPath = movie.getPosterPath();
        }

        Glide.with(this)
                .load(PosterUrlResolver.resolve(backdropPath))
                .placeholder(R.drawable.movie_poster_placeholder)
                .error(R.drawable.movie_poster_placeholder)
                .fallback(R.drawable.movie_poster_placeholder)
                .centerCrop()
                .into(backdropBanner);

// Hiển thị poster riêng
        Glide.with(this)
                .load(PosterUrlResolver.resolve(movie.getPosterPath()))
                .placeholder(R.drawable.movie_poster_placeholder)
                .error(R.drawable.movie_poster_placeholder)
                .fallback(R.drawable.movie_poster_placeholder)
                .centerCrop()
                .into(detailPoster);
        initializeTrailer(movie.getTrailerUrl());
    }

    private void renderState() {
        boolean loading = Boolean.TRUE.equals(viewModel.getLoadingState().getValue());
        boolean empty = Boolean.TRUE.equals(viewModel.getEmptyState().getValue());
        String error = viewModel.getErrorMessage().getValue();

        progress.setVisibility(loading ? View.VISIBLE : View.GONE);

        boolean showError = !loading && error != null && !empty;
        errorContainer.setVisibility(showError ? View.VISIBLE : View.GONE);
        if (showError) {
            errorText.setText(error);
        }

        boolean showEmpty = !loading && error == null && empty;
        emptyView.setVisibility(showEmpty ? View.VISIBLE : View.GONE);

        boolean showContent = !loading && error == null && !empty && viewModel.getMovie().getValue() != null;
        scrollDetail.setVisibility(showContent ? View.VISIBLE : View.GONE);
        bottomActionBar.setVisibility(showContent ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onStart() {
        super.onStart();

        // Kiểm tra trạng thái đăng nhập
        if (requireLogin()) {
            return;
        }

        // Khởi tạo trailer nếu dữ liệu phim đã có
        if (viewModel != null) {
            Movie movie = viewModel.getMovie().getValue();

            if (movie != null) {
                initializeTrailer(movie.getTrailerUrl());
            }
        }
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
        startActivity(new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
    private void initializeTrailer(String trailerUrl) {

        // Nếu phim không có trailer
        if (trailerUrl == null || trailerUrl.trim().isEmpty()) {
            releasePlayer();
            trailerSection.setVisibility(View.VISIBLE);
            trailerPlayerView.setVisibility(View.GONE);
            trailerUnavailable.setVisibility(View.VISIBLE);
            return;
        }

        trailerSection.setVisibility(View.VISIBLE);
        trailerPlayerView.setVisibility(View.VISIBLE);
        trailerUnavailable.setVisibility(View.GONE);

        // Tránh khởi tạo lại nếu URL không thay đổi
        if (exoPlayer != null && trailerUrl.equals(currentTrailerUrl)) {
            return;
        }

        releasePlayer();

        currentTrailerUrl = trailerUrl.trim();

        exoPlayer = new ExoPlayer.Builder(this).build();

        trailerPlayerView.setPlayer(exoPlayer);

        MediaItem mediaItem = MediaItem.fromUri(
                Uri.parse(currentTrailerUrl)
        );

        exoPlayer.setMediaItem(mediaItem);
        exoPlayer.prepare();

        // Không tự động phát khi vừa mở màn hình
        exoPlayer.setPlayWhenReady(false);
    }

    private void releasePlayer() {
        if (exoPlayer != null) {
            trailerPlayerView.setPlayer(null);
            exoPlayer.release();
            exoPlayer = null;
        }

        currentTrailerUrl = null;
    }

    @Override
    protected void onStop() {
        releasePlayer();
        super.onStop();
    }
}
