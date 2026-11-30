package com.example.project_final_cinema.ui.booking;

import android.content.Intent;
import android.os.Bundle;
import android.app.AlertDialog;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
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
    public static final String EXTRA_EXPIRES_AT = "confirm_expires_at";
    public static final String EXTRA_SERVER_TIME = "confirm_server_time";
    public static final String EXTRA_HOLD_RECEIVED_AT_MS = "confirm_hold_received_at_ms";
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
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.bookingConfirmationRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        submitButton = findViewById(R.id.btn_submit_booking_confirm);
        bindData();

        viewModel = new ViewModelProvider(this, new BookingConfirmationViewModel.Factory(this))
                .get(BookingConfirmationViewModel.class);
        observe();
        viewModel.start(getIntent().getStringExtra(EXTRA_BOOKING_ID),
                getIntent().getStringExtra(EXTRA_EXPIRES_AT),
                getIntent().getStringExtra(EXTRA_SERVER_TIME),
                getIntent().getLongExtra(EXTRA_HOLD_RECEIVED_AT_MS, System.currentTimeMillis()),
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
        long[] prices = getIntent().getLongArrayExtra(EXTRA_SEAT_PRICES);
        if (codes == null) codes = new ArrayList<>();
        LinearLayout seatsContainer = findViewById(R.id.ll_confirm_seats_container);
        seatsContainer.removeAllViews();
        if (!codes.isEmpty()) {
            TextView seatCodes = new TextView(this);
            seatCodes.setText(android.text.TextUtils.join(", ", codes));
            seatCodes.setTextColor(ContextCompat.getColor(this, R.color.white));
            seatCodes.setTextSize(14);
            seatCodes.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            seatCodes.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
            seatCodes.setMaxWidth(dp(180));
            seatCodes.setBackgroundResource(R.drawable.bg_chip_selected);
            seatCodes.setPadding(dp(10), dp(4), dp(10), dp(4));
            seatsContainer.addView(seatCodes);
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
            submitButton.setText(busy ? "ĐANG THANH TOÁN..." : getString(R.string.btn_confirm_booking));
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
            intent.putExtra(BookingSuccessActivity.EXTRA_PAYMENT_REFERENCE,
                    result.getPaymentReference());
            intent.putExtra(BookingSuccessActivity.EXTRA_PAYMENT_PROVIDER,
                    result.getPaymentProvider());
            startActivity(intent);
            finish();
        });
        viewModel.getReleased().observe(this, released -> {
            if (Boolean.TRUE.equals(released)) returnToSeats();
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
        viewModel.getReleaseError().observe(this, error -> {
            if (error != null) showReleaseFailure(error);
        });
    }

    private void cancelAndReturn() { viewModel.releaseHold(); }
    private void completeReservation() {
        RadioGroup methods = findViewById(R.id.rg_demo_payment_method);
        int selected = methods.getCheckedRadioButtonId();
        String provider = selected == R.id.rb_payment_momo ? "MOMO"
                : selected == R.id.rb_payment_zalopay ? "ZALOPAY" : "VNPAY";
        String label = selected == R.id.rb_payment_momo ? "Ví MoMo"
                : selected == R.id.rb_payment_zalopay ? "Ví ZaloPay" : "VNPay QR";
        new AlertDialog.Builder(this)
                .setTitle("Xác nhận thanh toán demo")
                .setMessage("Phương thức: " + label
                        + "\nSố tiền: " + formatMoney(getIntent().getLongExtra(EXTRA_TOTAL, 0L))
                        + "\n\nĐây là giao dịch mô phỏng, không trừ tiền thật.")
                .setNegativeButton("Quay lại", null)
                .setPositiveButton("Thanh toán", (dialog, which) ->
                        viewModel.confirmDemoPayment(provider))
                .show();
    }

    private void showReleaseFailure(String message) {
        if (isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(this)
                .setTitle("Chưa thể trả ghế")
                .setMessage(message + "\n\nBạn có thể thử lại hoặc vẫn thoát. Ghế sẽ tự mở khi thời gian giữ hết hạn.")
                .setNegativeButton("Vẫn thoát", (dialog, which) -> returnToSeats())
                .setPositiveButton("Thử lại", (dialog, which) -> viewModel.releaseHold())
                .show();
    }

    private void returnToSeats() {
        setResult(RESULT_CANCELED);
        finish();
    }

    private String textExtra(String key, String fallback) {
        String value = getIntent().getStringExtra(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
    private String formatMoney(long value) { return money.format(value) + " đ"; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
