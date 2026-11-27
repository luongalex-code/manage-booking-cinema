package com.example.project_final_cinema.ui.booking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.ui.home.PosterUrlResolver;
import com.example.project_final_cinema.ui.seats.SeatSelectionActivity;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;

public final class BookingConfirmationActivity extends AppCompatActivity {
    public static final String EXTRA_BOOKING_ID = "confirm_booking_id";
    public static final String EXTRA_BOOKING_CODE = "confirm_booking_code";
    public static final String EXTRA_TOTAL = "confirm_total";
    public static final String EXTRA_HOLD_SECONDS = "confirm_hold_seconds";
    public static final String EXTRA_SEAT_CODES = "confirm_seat_codes";
    public static final String EXTRA_SEAT_CATEGORIES = "confirm_seat_categories";
    public static final String EXTRA_SEAT_PRICES = "confirm_seat_prices";

    private final NumberFormat money = NumberFormat.getInstance(new Locale("vi", "VN"));
    private BookingConfirmationViewModel viewModel;
    private Button submitButton;
    private boolean completing;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_booking_confirmation);
        submitButton = findViewById(R.id.btn_submit_booking_confirm);
        bindData();

        viewModel = new ViewModelProvider(this, new BookingConfirmationViewModel.Factory(this))
                .get(BookingConfirmationViewModel.class);
        observe();
        viewModel.start(getIntent().getStringExtra(EXTRA_BOOKING_ID),
                getIntent().getIntExtra(EXTRA_HOLD_SECONDS, 600));

        findViewById(R.id.btn_back_confirm).setOnClickListener(v -> cancelAndReturn());
        findViewById(R.id.btn_return_seats).setOnClickListener(v -> cancelAndReturn());
        submitButton.setOnClickListener(v -> completeReservation());
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { cancelAndReturn(); }
        });
    }

    private void bindData() {
        String title = textExtra(SeatSelectionActivity.EXTRA_MOVIE_TITLE, "Phim chưa có tên");
        String genres = textExtra(SeatSelectionActivity.EXTRA_MOVIE_GENRES, "Chưa phân loại");
        String room = textExtra(SeatSelectionActivity.EXTRA_ROOM, "Phòng chiếu");
        String cinema = textExtra(SeatSelectionActivity.EXTRA_CINEMA, "");
        int duration = getIntent().getIntExtra(SeatSelectionActivity.EXTRA_MOVIE_DURATION, 0);
        ((TextView) findViewById(R.id.tv_confirm_movie_title)).setText(title);
        TextView ageView = findViewById(R.id.tv_confirm_movie_age);
        String age = textExtra(SeatSelectionActivity.EXTRA_MOVIE_AGE, "");
        ageView.setText(age);
        ageView.setVisibility(age.isEmpty() ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.tv_confirm_movie_genre)).setText(genres);
        ((TextView) findViewById(R.id.tv_confirm_movie_duration))
                .setText(duration > 0 ? duration + " phút" : "Chưa rõ thời lượng");
        ((TextView) findViewById(R.id.tv_confirm_rating_format))
                .setText(textExtra(SeatSelectionActivity.EXTRA_MOVIE_AGE, "") + " • 2D");
        ((TextView) findViewById(R.id.tv_confirm_date))
                .setText(textExtra(SeatSelectionActivity.EXTRA_SHOW_DATE, ""));
        ((TextView) findViewById(R.id.tv_confirm_time))
                .setText(textExtra(SeatSelectionActivity.EXTRA_SHOW_TIME, ""));
        ((TextView) findViewById(R.id.tv_confirm_hall))
                .setText(cinema.isEmpty() ? room : room + " • " + cinema);
        Glide.with(this)
                .load(PosterUrlResolver.resolve(getIntent().getStringExtra(SeatSelectionActivity.EXTRA_MOVIE_POSTER)))
                .placeholder(R.drawable.movie_poster_placeholder)
                .error(R.drawable.movie_poster_placeholder)
                .into((android.widget.ImageView) findViewById(R.id.iv_confirm_movie_poster));

        ArrayList<String> codes = getIntent().getStringArrayListExtra(EXTRA_SEAT_CODES);
        ArrayList<String> categories = getIntent().getStringArrayListExtra(EXTRA_SEAT_CATEGORIES);
        long[] prices = getIntent().getLongArrayExtra(EXTRA_SEAT_PRICES);
        if (codes == null) codes = new ArrayList<>();
        LinearLayout seatsContainer = findViewById(R.id.ll_confirm_seats_container);
        seatsContainer.removeAllViews();
        for (int i = 0; i < codes.size(); i++) {
            String category = categories != null && i < categories.size() ? categories.get(i) : "STANDARD";
            long price = prices != null && i < prices.length ? prices[i] : 0L;
            TextView row = new TextView(this);
            row.setText(codes.get(i) + "  •  " + category + "  •  " + formatMoney(price));
            row.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            row.setTextSize(14);
            row.setPadding(0, dp(4), 0, dp(4));
            seatsContainer.addView(row);
        }
        ((TextView) findViewById(R.id.tv_confirm_quantity)).setText(codes.size() + " vé");
        long total = getIntent().getLongExtra(EXTRA_TOTAL, 0L);
        ((TextView) findViewById(R.id.tv_confirm_total_amount)).setText(formatMoney(total));
        ((TextView) findViewById(R.id.tv_confirm_unit_price)).setText(
                prices != null && prices.length > 0 ? "Theo từng hạng ghế" : "Chưa có giá");
    }

    private void observe() {
        TextView countdown = findViewById(R.id.tv_countdown_timer);
        viewModel.getSecondsRemaining().observe(this, seconds -> {
            long value = seconds != null ? seconds : 0L;
            countdown.setText(String.format(Locale.US, "%02d:%02d", value / 60L, value % 60L));
        });
        viewModel.getReleasing().observe(this, releasing -> {
            boolean busy = Boolean.TRUE.equals(releasing);
            submitButton.setEnabled(!busy);
            findViewById(R.id.btn_return_seats).setEnabled(!busy);
        });
        viewModel.getConfirming().observe(this, confirming -> {
            boolean busy = Boolean.TRUE.equals(confirming);
            completing = busy;
            submitButton.setEnabled(!busy);
            submitButton.setText(busy ? "ĐANG XÁC NHẬN..." : getString(R.string.btn_confirm_booking));
            findViewById(R.id.btn_return_seats).setEnabled(!busy);
        });
        viewModel.getConfirmationResult().observe(this, result -> {
            if (result == null || !result.isSuccess()) return;
            completing = true;
            Intent intent = new Intent(this, BookingSuccessActivity.class);
            intent.putExtras(getIntent());
            intent.putExtra(BookingSuccessActivity.EXTRA_BOOKING_CODE, result.getBookingCode());
            intent.putExtra(BookingSuccessActivity.EXTRA_TOTAL, result.getTotalVnd());
            intent.putStringArrayListExtra(BookingSuccessActivity.EXTRA_TICKET_IDS,
                    new ArrayList<>(result.getTicketIds()));
            startActivity(intent);
            finish();
        });
        viewModel.getReleased().observe(this, released -> {
            if (Boolean.TRUE.equals(released)) finish();
        });
        viewModel.getExpired().observe(this, expired -> {
            if (Boolean.TRUE.equals(expired) && !completing) {
                Toast.makeText(this, "Thời gian giữ ghế đã hết. Vui lòng chọn lại.", Toast.LENGTH_LONG).show();
                finish();
            }
        });
        viewModel.getError().observe(this, error -> {
            if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        });
    }

    private void cancelAndReturn() { viewModel.releaseHold(); }
    private void completeReservation() { viewModel.confirmBooking(); }

    private String textExtra(String key, String fallback) {
        String value = getIntent().getStringExtra(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
    private String formatMoney(long value) { return money.format(value) + " đ"; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
