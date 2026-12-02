package com.example.project_final_cinema.ui.booking;

import android.content.Intent;
import android.os.Bundle;
import android.app.AlertDialog;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ImageView;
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
import com.example.project_final_cinema.model.BookingConfirmationResult;
import com.example.project_final_cinema.ui.home.PosterUrlResolver;
import com.example.project_final_cinema.ui.seats.SeatSelectionActivity;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;
import okhttp3.HttpUrl;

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
    private ImageView paymentQr;
    private String loadedQrUrl;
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
        paymentQr = findViewById(R.id.iv_vietqr);
        bindData();

        viewModel = new ViewModelProvider(this, new BookingConfirmationViewModel.Factory(this))
                .get(BookingConfirmationViewModel.class);
        observe();
        viewModel.start(getIntent().getStringExtra(EXTRA_BOOKING_ID),
                getIntent().getStringExtra(EXTRA_EXPIRES_AT),
                getIntent().getStringExtra(EXTRA_SERVER_TIME),
                getIntent().getLongExtra(EXTRA_HOLD_RECEIVED_AT_MS, System.currentTimeMillis()),
                getIntent().getIntExtra(EXTRA_HOLD_SECONDS, BookingConfirmationViewModel.HOLD_SECONDS));

        findViewById(R.id.btn_back_confirm).setOnClickListener(v -> cancelAndReturn());
        findViewById(R.id.btn_return_seats).setOnClickListener(v -> cancelAndReturn());
        submitButton.setOnClickListener(v -> {
            loadedQrUrl = null;
            renderPayment();
            viewModel.refreshPayment();
        });
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { cancelAndReturn(); }
        });
    }

    @Override protected void onStart() {
        super.onStart();
        viewModel.startPolling();
    }

    @Override protected void onStop() {
        viewModel.stopPolling();
        super.onStop();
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
            findViewById(R.id.btn_return_seats).setEnabled(!busy);
            renderPayment();
        });
        viewModel.getPayment().observe(this, ignored -> renderPayment());
        viewModel.getReleased().observe(this, released -> {
            if (Boolean.TRUE.equals(released)) returnToSeats();
        });
        viewModel.getExpired().observe(this, ignored -> renderPayment());
        viewModel.getExpiryComplete().observe(this, finished -> {
            if (!Boolean.TRUE.equals(finished) || completing || isFinishing()) return;
            Toast.makeText(this, R.string.sepay_expired, Toast.LENGTH_LONG).show();
            returnToSeats();
        });
        viewModel.getError().observe(this, ignored -> renderPayment());
        viewModel.getReleaseError().observe(this, error -> {
            if (error != null) showReleaseFailure(error);
        });
    }

    private void cancelAndReturn() {
        if (completing || Boolean.TRUE.equals(viewModel.getReleasing().getValue())
                || Boolean.TRUE.equals(viewModel.getExpired().getValue())) return;
        BookingConfirmationResult payment = viewModel.getPayment().getValue();
        if (payment != null && ("EXPIRED".equals(payment.getStatus()) || "CANCELLED".equals(payment.getStatus()))) {
            returnToSeats();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.sepay_cancel_title)
                .setMessage(R.string.sepay_cancel_message)
                .setNegativeButton(R.string.sepay_keep_waiting, null)
                .setPositiveButton(R.string.sepay_cancel_title, (dialog, which) -> viewModel.releaseHold())
                .show();
    }

    private void renderPayment() {
        BookingConfirmationResult payment = viewModel.getPayment().getValue();
        String status = payment == null ? "" : payment.getStatus();
        if ("PAID".equals(status) && payment.isSuccess()) {
            if (!completing) openSuccess(payment);
            return;
        }

        boolean expired = Boolean.TRUE.equals(viewModel.getExpired().getValue());
        boolean pending = "PENDING".equals(status) && !expired;
        boolean review = payment != null && payment.requiresReview();
        int message = R.string.sepay_loading;
        if (expired || "EXPIRED".equals(status)) message = R.string.sepay_expired;
        else if (review) message = R.string.sepay_review;
        else if ("CANCELLED".equals(status)) message = R.string.sepay_cancelled;
        else if ("UNAVAILABLE".equals(status)) message = R.string.sepay_unavailable;
        else if (pending) message = R.string.sepay_pending;
        ((TextView) findViewById(R.id.tv_vietqr_status)).setText(message);

        TextView errorView = findViewById(R.id.tv_vietqr_error);
        String error = viewModel.getError().getValue();
        errorView.setText(error);
        errorView.setVisibility(error == null || expired ? View.GONE : View.VISIBLE);
        submitButton.setEnabled(!expired && !"EXPIRED".equals(status) && !"CANCELLED".equals(status)
                && !Boolean.TRUE.equals(viewModel.getReleasing().getValue()));
        findViewById(R.id.tv_vietqr_auto_check).setVisibility(pending && error == null ? View.VISIBLE : View.GONE);

        TextView details = findViewById(R.id.tv_vietqr_details);
        boolean showQr = pending && !review && !payment.getPaymentCode().isEmpty();
        findViewById(R.id.ll_vietqr_instructions).setVisibility(showQr ? View.VISIBLE : View.GONE);
        paymentQr.setVisibility(showQr ? View.VISIBLE : View.GONE);
        if (!showQr) return;

        String memo = "SEVQR " + payment.getPaymentCode();
        details.setText(getString(R.string.sepay_transfer_details, payment.getBankName(),
                payment.getAccountNumber(), payment.getHolderName(), formatMoney(payment.getTotalVnd()), memo));
        String url = new HttpUrl.Builder().scheme("https").host("vietqr.app").addPathSegment("img")
                .addQueryParameter("acc", payment.getAccountNumber()).addQueryParameter("bank", payment.getBankName())
                .addQueryParameter("holder", payment.getHolderName()).addQueryParameter("template", "compact")
                .addQueryParameter("showinfo", "true").addQueryParameter("amount", Long.toString(payment.getTotalVnd()))
                .addQueryParameter("des", memo).build().toString();
        if (!url.equals(loadedQrUrl)) {
            loadedQrUrl = url;
            Glide.with(this).load(url).fitCenter().into(paymentQr);
        }
    }

    private void openSuccess(BookingConfirmationResult payment) {
        completing = true;
        Intent intent = new Intent(this, BookingSuccessActivity.class);
        intent.putExtras(getIntent());
        intent.putExtra(BookingSuccessActivity.EXTRA_BOOKING_CODE, payment.getBookingCode());
        intent.putExtra(BookingSuccessActivity.EXTRA_TOTAL, payment.getTotalVnd());
        intent.putStringArrayListExtra(BookingSuccessActivity.EXTRA_TICKET_IDS, new ArrayList<>(payment.getTicketIds()));
        intent.putExtra(BookingSuccessActivity.EXTRA_PAYMENT_REFERENCE, payment.getPaymentReference());
        intent.putExtra(BookingSuccessActivity.EXTRA_PAYMENT_PROVIDER, payment.getPaymentProvider());
        startActivity(intent);
        finish();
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
