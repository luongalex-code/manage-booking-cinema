package com.example.project_final_cinema.ui.booking;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.data.dto.BookingHoldStatusDTO;
import com.example.project_final_cinema.data.dto.BookingSeatDTO;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.home.PosterUrlResolver;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public class BookingConfirmationActivity extends AppCompatActivity {
    public static final String EXTRA_BOOKING_ID = "booking_id";
    public static final String EXTRA_SHOWTIME_ID = "showtime_id";

    private BookingConfirmationViewModel viewModel;

    private TextView tvTimer;
    private ImageView ivPoster;
    private TextView tvRatingFormat;
    private TextView tvMovieTitle;
    private TextView tvMovieGenre;
    private TextView tvMovieDuration;

    private TextView tvConfirmDate;
    private TextView tvConfirmTime;
    private TextView tvConfirmHall;
    private LinearLayout seatsContainer;
    private TextView tvConfirmQuantity;
    private TextView tvConfirmUnitPrice;
    private TextView tvConfirmTotalAmount;

    private Button btnSubmitBooking;
    private Button btnReturnSeats;

    private CountDownTimer countDownTimer;
    private boolean leavingForLogin;
    private boolean exitDialogShowing;
    private boolean expiryDialogShown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (requireLogin()) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_booking_confirmation);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.bookingConfirmationRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        initViews();
        setupListeners();

        viewModel = new ViewModelProvider(this, new BookingConfirmationViewModel.Factory(getApplicationContext()))
                .get(BookingConfirmationViewModel.class);

        observeViewModel();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { requestLeave(); }
        });

        String bookingId = getIntent().getStringExtra(EXTRA_BOOKING_ID);
        String showtimeId = getIntent().getStringExtra(EXTRA_SHOWTIME_ID);
        viewModel.init(bookingId, showtimeId);
    }

    private void initViews() {
        tvTimer = findViewById(R.id.tv_countdown_timer);
        ivPoster = findViewById(R.id.iv_confirm_movie_poster);
        tvRatingFormat = findViewById(R.id.tv_confirm_rating_format);
        tvMovieTitle = findViewById(R.id.tv_confirm_movie_title);
        tvMovieGenre = findViewById(R.id.tv_confirm_movie_genre);
        tvMovieDuration = findViewById(R.id.tv_confirm_movie_duration);

        tvConfirmDate = findViewById(R.id.tv_confirm_date);
        tvConfirmTime = findViewById(R.id.tv_confirm_time);
        tvConfirmHall = findViewById(R.id.tv_confirm_hall);
        seatsContainer = findViewById(R.id.ll_confirm_seats_container);
        tvConfirmQuantity = findViewById(R.id.tv_confirm_quantity);
        tvConfirmUnitPrice = findViewById(R.id.tv_confirm_unit_price);
        tvConfirmTotalAmount = findViewById(R.id.tv_confirm_total_amount);

        btnSubmitBooking = findViewById(R.id.btn_submit_booking_confirm);
        btnReturnSeats = findViewById(R.id.btn_return_seats);
    }

    private void setupListeners() {
        findViewById(R.id.btn_back_confirm).setOnClickListener(v -> requestLeave());
        btnReturnSeats.setText("HỦY GIỮ GHẾ");
        btnReturnSeats.setOnClickListener(v -> confirmCancellation());
        btnSubmitBooking.setText("TẢI LẠI TRẠNG THÁI");
        btnSubmitBooking.setOnClickListener(v -> viewModel.retry());
        renderState();
    }

    private void requestLeave() {
        if (viewModel == null || viewModel.getHoldStatus().getValue() == null
                || !"PENDING_PAYMENT".equals(viewModel.getHoldStatus().getValue().getStatus())) {
            finish(); // Navigation never implies a release.
            return;
        }
        if (exitDialogShowing) return;
        exitDialogShowing = true;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Rời thông tin đơn?")
                .setMessage("Đơn vẫn được giữ theo thời hạn của máy chủ. Bạn có muốn hủy giữ ghế?")
                .setPositiveButton("Giữ đơn và rời màn hình", (d, w) -> finish())
                .setNegativeButton("Hủy giữ ghế", (d, w) -> viewModel.releaseHold())
                .setNeutralButton("Ở lại", null)
                .setOnDismissListener(d -> exitDialogShowing = false).show();
    }

    private void confirmCancellation() {
        new MaterialAlertDialogBuilder(this).setTitle("Hủy giữ ghế?")
                .setMessage("Chỉ sau khi máy chủ xác nhận, yêu cầu hủy mới hoàn tất.")
                .setPositiveButton("Hủy giữ ghế", (d, w) -> viewModel.releaseHold())
                .setNegativeButton("Giữ đơn", null).show();
    }

    private void renderState() {
        BookingHoldStatusDTO snapshot = viewModel == null ? null : viewModel.getHoldStatus().getValue();
        boolean busy = viewModel != null && (Boolean.TRUE.equals(viewModel.getLoadingState().getValue())
                || Boolean.TRUE.equals(viewModel.getReleasingState().getValue()));
        boolean valid = snapshot != null;
        findViewById(R.id.ll_booking_card).setVisibility(valid ? View.VISIBLE : View.GONE);
        findViewById(R.id.ll_confirm_total_card).setVisibility(valid ? View.VISIBLE : View.GONE);
        btnReturnSeats.setEnabled(valid && !busy && "PENDING_PAYMENT".equals(snapshot.getStatus()));
        btnSubmitBooking.setEnabled(viewModel != null && !busy);
        if (!valid) {
            if (countDownTimer != null) countDownTimer.cancel();
            tvTimer.setText(busy ? "Đang tải..." : "Chưa xác minh trạng thái");
        }
    }

    private void observeViewModel() {
        viewModel.getHoldStatus().observe(this, this::bindHoldStatus);
        viewModel.getShowtime().observe(this, this::bindShowtimeDetails);

        viewModel.getLoadingState().observe(this, ignored -> renderState());
        viewModel.getReleasingState().observe(this, ignored -> renderState());

        viewModel.getReleaseSuccess().observe(this, success -> {
            if (Boolean.TRUE.equals(success)) {
                Toast.makeText(this, "Đã giải phóng ghế giữ thành công.", Toast.LENGTH_SHORT).show();
                finish();
            }
        });

        viewModel.getBookingExpired().observe(this, expired -> {
            if (Boolean.TRUE.equals(expired)) {
                showExpiredDialog();
            }
        });

        viewModel.getErrorMessage().observe(this, msg -> {
            if (msg != null && !msg.trim().isEmpty()) {
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            }
        });

        viewModel.getAuthExpired().observe(this, expired -> {
            if (Boolean.TRUE.equals(expired)) {
                Toast.makeText(this, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", Toast.LENGTH_LONG).show();
                openLogin();
            }
        });
    }

    private void bindHoldStatus(BookingHoldStatusDTO status) {
        renderState();
        if (status == null) return;
        ((TextView) findViewById(R.id.tv_confirm_toolbar_title)).setText("Trạng thái đơn: " + status.getStatus());

        if (tvConfirmTotalAmount != null) {
            tvConfirmTotalAmount.setText(status.getFormattedTotalPrice());
        }

        List<BookingSeatDTO> seats = status.getSeats();
        int count = seats != null ? seats.size() : 0;
        if (tvConfirmQuantity != null) {
            tvConfirmQuantity.setText(count + " vé");
        }

        if (seatsContainer != null) {
            seatsContainer.removeAllViews();
            if (seats != null) {
                for (int i = 0; i < seats.size(); i++) {
                    BookingSeatDTO s = seats.get(i);
                    TextView tvSeat = new TextView(this);
                    tvSeat.setText(s.getSeatCode());
                    tvSeat.setTextColor(ContextCompat.getColor(this, R.color.white));
                    tvSeat.setTextSize(12);
                    tvSeat.setTypeface(null, android.graphics.Typeface.BOLD);
                    tvSeat.setBackgroundResource(R.drawable.bg_chip_selected);
                    tvSeat.setPadding(20, 8, 20, 8);

                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    if (i > 0) params.setMarginStart(12);
                    tvSeat.setLayoutParams(params);
                    seatsContainer.addView(tvSeat);
                }
            }
        }

        if (tvConfirmUnitPrice != null) {
            StringBuilder prices = new StringBuilder();
            for (BookingSeatDTO seat : seats) {
                if (prices.length() > 0) prices.append("; ");
                prices.append(seat.getSeatCode()).append(": ")
                        .append(NumberFormat.getInstance(new Locale("vi", "VN")).format(seat.getUnitPriceVnd())).append(" đ");
            }
            tvConfirmUnitPrice.setText(prices.toString());
        }
        if ("PENDING_PAYMENT".equals(status.getStatus())) startCountdownTimer();
        else {
            if (countDownTimer != null) countDownTimer.cancel();
            tvTimer.setText(status.getStatus());
        }
    }

    private void bindShowtimeDetails(Showtime showtime) {
        if (showtime == null) return;

        Movie m = showtime.getMovie();
        if (m != null) {
            if (tvMovieTitle != null) tvMovieTitle.setText(m.getTitle());
            if (tvMovieGenre != null && m.getCountryCode() != null) {
                tvMovieGenre.setText(m.getCountryCode().toUpperCase(Locale.ROOT));
            }
            if (tvMovieDuration != null && m.getDurationMinutes() != null) {
                tvMovieDuration.setText(m.getDurationMinutes() + " phút");
            }
            if (ivPoster != null) {
                Glide.with(this)
                        .load(PosterUrlResolver.resolve(m.getPosterPath()))
                        .placeholder(R.drawable.movie_poster_placeholder)
                        .error(R.drawable.movie_poster_placeholder)
                        .fallback(R.drawable.movie_poster_placeholder)
                        .centerCrop()
                        .into(ivPoster);
            }
        }

        if (tvConfirmDate != null) tvConfirmDate.setText(showtime.getFormattedDate());
        if (tvConfirmTime != null) tvConfirmTime.setText(showtime.getFormattedStartTime());
        if (tvConfirmHall != null) {
            String room = showtime.getRoomName();
            String cinema = showtime.getCinemaName();
            if (!cinema.isEmpty() && !room.isEmpty()) {
                tvConfirmHall.setText(room + " (" + cinema + ")");
            } else if (!room.isEmpty()) {
                tvConfirmHall.setText(room);
            } else {
                tvConfirmHall.setText("Phòng chiếu");
            }
        }

        if (tvRatingFormat != null) tvRatingFormat.setVisibility(View.GONE);
    }

    private void startCountdownTimer() {
        if (countDownTimer != null) countDownTimer.cancel();
        long remaining = viewModel.getRemainingMillis();
        if (remaining <= 0) {
            tvTimer.setText("Hết thời gian hiển thị; tải lại trạng thái");
            return; // A local timer is not proof of server expiry or inventory cleanup.
        }
        countDownTimer = new CountDownTimer(remaining, 1000L) {
            @Override public void onTick(long ignored) {
                long seconds = viewModel.getRemainingMillis() / 1000L;
                tvTimer.setText(String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60));
            }
            @Override public void onFinish() {
                tvTimer.setText("Đang xác minh lại...");
                viewModel.retry();
            }
        }.start();
    }

    private void showExpiredDialog() {
        if (isFinishing() || isDestroyed() || expiryDialogShown) return;
        expiryDialogShown = true;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Thời gian giữ ghế đã hết hạn")
                .setMessage("Máy chủ xác nhận đơn đã hết hiệu lực. Sơ đồ ghế cần được tải lại; điều này không khẳng định ghế đã được dọn dẹp.")
                .setCancelable(false)
                .setPositiveButton("Đồng ý", (dialog, which) -> finish())
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (requireLogin()) return;
        if (viewModel != null) viewModel.loadData();
    }

    @Override
    protected void onPause() {
        if (countDownTimer != null) countDownTimer.cancel();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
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
        startActivity(new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
