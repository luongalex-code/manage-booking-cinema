package com.example.project_final_cinema.ui.seats;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.BookingHold;
import com.example.project_final_cinema.model.BookingSeat;
import com.example.project_final_cinema.model.Seat;
import com.example.project_final_cinema.ui.booking.BookingConfirmationActivity;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class SeatSelectionActivity extends AppCompatActivity {
    public static final String EXTRA_SHOWTIME_ID = "seat_showtime_id";
    public static final String EXTRA_MOVIE_TITLE = "seat_movie_title";
    public static final String EXTRA_MOVIE_AGE = "seat_movie_age";
    public static final String EXTRA_MOVIE_GENRES = "seat_movie_genres";
    public static final String EXTRA_MOVIE_POSTER = "seat_movie_poster";
    public static final String EXTRA_MOVIE_DURATION = "seat_movie_duration";
    public static final String EXTRA_SHOW_DATE = "seat_show_date";
    public static final String EXTRA_SHOW_TIME = "seat_show_time";
    public static final String EXTRA_ROOM = "seat_room";
    public static final String EXTRA_CINEMA = "seat_cinema";
    public static final String EXTRA_STANDARD_PRICE = "seat_standard_price";
    public static final String EXTRA_VIP_PRICE = "seat_vip_price";

    private final NumberFormat money = NumberFormat.getInstance(new Locale("vi", "VN"));
    private SeatSelectionViewModel viewModel;
    private LinearLayout matrix;
    private TextView selectedSummary;
    private TextView unitPrice;
    private TextView totalPrice;
    private Button continueButton;
    private List<Seat> currentSeats = new ArrayList<>();
    private Set<String> selectedIds;
    private boolean openedConfirmation;
    private final ActivityResultLauncher<Intent> confirmationLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                openedConfirmation = false;
                if (viewModel != null) viewModel.resumeAfterConfirmation();
            });

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_seat_selection);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.seatSelectionRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        matrix = findViewById(R.id.ll_seat_matrix_container);
        selectedSummary = findViewById(R.id.tv_selected_seats_summary);
        unitPrice = findViewById(R.id.tv_unit_price_info);
        totalPrice = findViewById(R.id.tv_total_price);
        continueButton = findViewById(R.id.btn_continue_to_confirm);

        findViewById(R.id.btn_back_seats).setOnClickListener(v -> finish());
        continueButton.setOnClickListener(v -> viewModel.holdSelectedSeats());
        bindHeader();

        viewModel = new ViewModelProvider(this, new SeatSelectionViewModel.Factory(this))
                .get(SeatSelectionViewModel.class);
        observe();
        viewModel.load(getIntent().getStringExtra(EXTRA_SHOWTIME_ID),
                getIntent().getLongExtra(EXTRA_STANDARD_PRICE, 0L),
                getIntent().getLongExtra(EXTRA_VIP_PRICE,
                        getIntent().getLongExtra(EXTRA_STANDARD_PRICE, 0L)));
    }

    private void bindHeader() {
        String title = textExtra(EXTRA_MOVIE_TITLE, "Phim chưa có tên");
        String age = textExtra(EXTRA_MOVIE_AGE, "");
        String date = textExtra(EXTRA_SHOW_DATE, "");
        String time = textExtra(EXTRA_SHOW_TIME, "");
        String room = textExtra(EXTRA_ROOM, "Phòng chiếu");
        int duration = getIntent().getIntExtra(EXTRA_MOVIE_DURATION, 0);
        ((TextView) findViewById(R.id.tv_seat_screen_movie_title)).setText(title);
        TextView ageView = findViewById(R.id.tv_seat_screen_movie_age);
        ageView.setText(age);
        ageView.setVisibility(age.isEmpty() ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.tv_seat_screen_showtime_meta))
                .setText(time + " • " + date + " • " + room);
        TextView durationView = findViewById(R.id.tv_seat_screen_duration);
        durationView.setText(duration > 0 ? duration + " phút" : "");
        durationView.setVisibility(duration > 0 ? View.VISIBLE : View.GONE);
    }

    private void observe() {
        viewModel.getSeats().observe(this, seats -> {
            currentSeats = seats != null ? seats : new ArrayList<>();
            renderSeatMatrix();
        });
        viewModel.getSelectedIds().observe(this, ids -> {
            selectedIds = ids;
            renderSeatMatrix();
            renderSummary();
        });
        viewModel.getLoading().observe(this, loading -> {
            if (Boolean.TRUE.equals(loading)) {
                matrix.removeAllViews();
                addMessage("Đang tải sơ đồ ghế...");
            }
        });
        viewModel.getSubmitting().observe(this, submitting -> {
            boolean busy = Boolean.TRUE.equals(submitting);
            continueButton.setEnabled(!busy && selectedIds != null && !selectedIds.isEmpty());
            if (busy) continueButton.setText("ĐANG GIỮ GHẾ...");
            else renderSummary();
        });
        viewModel.getError().observe(this, message -> {
            if (message != null && !message.trim().isEmpty())
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        });
        viewModel.getNotice().observe(this, message -> {
            if (message != null) Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        });
        viewModel.getBookingHold().observe(this, hold -> {
            if (hold != null && !openedConfirmation) {
                openedConfirmation = true;
                confirmationLauncher.launch(createConfirmationIntent(hold));
            }
        });
    }

    private void renderSeatMatrix() {
        if (matrix == null || currentSeats == null) return;
        matrix.removeAllViews();
        if (currentSeats.isEmpty()) {
            addMessage("Suất chiếu này chưa có sơ đồ ghế.");
            return;
        }
        Map<String, List<Seat>> rows = new LinkedHashMap<>();
        for (Seat seat : currentSeats) rows.computeIfAbsent(seat.getRowLabel(), key -> new ArrayList<>()).add(seat);
        for (Map.Entry<String, List<Seat>> entry : rows.entrySet()) {
            HorizontalScrollView scroll = new HorizontalScrollView(this);
            scroll.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView rowLabel = new TextView(this);
            rowLabel.setText(entry.getKey());
            rowLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            rowLabel.setTypeface(Typeface.DEFAULT_BOLD);
            rowLabel.setGravity(Gravity.CENTER);
            row.addView(rowLabel, new LinearLayout.LayoutParams(dp(28), dp(42)));
            for (Seat seat : entry.getValue()) row.addView(createSeatButton(seat));
            scroll.addView(row);
            matrix.addView(scroll, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    private Button createSeatButton(Seat seat) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(String.valueOf(seat.getSeatNumber() != null ? seat.getSeatNumber() : ""));
        button.setTextSize(10);
        button.setGravity(Gravity.CENTER);
        button.setPadding(0, 0, 0, 0);
        boolean selected = selectedIds != null && selectedIds.contains(seat.getId());
        button.setEnabled(seat.isAvailable());
        button.setBackgroundResource(selected ? R.drawable.bg_seat_selected
                : seat.isAvailable() ? R.drawable.bg_seat_available : R.drawable.bg_seat_booked);
        button.setTextColor(ContextCompat.getColor(this,
                selected ? R.color.white : seat.isAvailable() ? R.color.text_primary : R.color.text_tertiary));
        button.setContentDescription(seat.getSeatCode() + ", "
                + (selected ? "đang chọn" : seat.isAvailable() ? "ghế trống" : "đã đặt"));
        button.setOnClickListener(v -> viewModel.toggleSeat(seat));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(36), dp(36));
        params.setMargins(dp(3), dp(3), dp(3), dp(3));
        return buttonWithParams(button, params);
    }

    private Button buttonWithParams(Button button, LinearLayout.LayoutParams params) {
        button.setLayoutParams(params);
        return button;
    }

    private void renderSummary() {
        if (viewModel == null) return;
        List<Seat> selected = viewModel.getSelectedSeats();
        ArrayList<String> codes = new ArrayList<>();
        for (Seat seat : selected) codes.add(seat.getSeatCode());
        selectedSummary.setText(selected.isEmpty() ? "Chưa chọn ghế"
                : android.text.TextUtils.join(", ", codes) + " (" + selected.size() + " vé)");
        long standard = getIntent().getLongExtra(EXTRA_STANDARD_PRICE, 0L);
        long vip = getIntent().getLongExtra(EXTRA_VIP_PRICE, standard);
        unitPrice.setText(standard == vip ? "Đơn giá: " + formatMoney(standard) + " / vé"
                : "Tiêu chuẩn " + formatMoney(standard) + " • VIP " + formatMoney(vip));
        totalPrice.setText(formatMoney(viewModel.getTotalPrice()));
        boolean busy = Boolean.TRUE.equals(viewModel.getSubmitting().getValue());
        continueButton.setEnabled(!selected.isEmpty() && !busy);
        if (!busy) continueButton.setText(selected.isEmpty() ? getString(R.string.btn_please_select_seats)
                : getString(R.string.btn_continue_with_seats, selected.size()));
    }

    private Intent createConfirmationIntent(BookingHold hold) {
        Intent intent = new Intent(this, BookingConfirmationActivity.class);
        intent.putExtras(getIntent());
        intent.putExtra(BookingConfirmationActivity.EXTRA_BOOKING_ID, hold.getBookingId());
        intent.putExtra(BookingConfirmationActivity.EXTRA_BOOKING_CODE, hold.getBookingCode());
        intent.putExtra(BookingConfirmationActivity.EXTRA_TOTAL, hold.getTotalVnd());
        intent.putExtra(BookingConfirmationActivity.EXTRA_HOLD_SECONDS, hold.getHoldDurationSeconds());
        intent.putExtra(BookingConfirmationActivity.EXTRA_EXPIRES_AT, hold.getExpiresAt());
        intent.putExtra(BookingConfirmationActivity.EXTRA_SERVER_TIME, hold.getServerTime());
        intent.putExtra(BookingConfirmationActivity.EXTRA_HOLD_RECEIVED_AT_MS, System.currentTimeMillis());
        ArrayList<String> codes = new ArrayList<>();
        ArrayList<String> categories = new ArrayList<>();
        long[] prices = new long[hold.getSeats().size()];
        for (int i = 0; i < hold.getSeats().size(); i++) {
            BookingSeat seat = hold.getSeats().get(i);
            codes.add(seat.getSeatCode());
            categories.add(seat.getSeatCategory());
            prices[i] = seat.getUnitPriceVnd();
        }
        intent.putStringArrayListExtra(BookingConfirmationActivity.EXTRA_SEAT_CODES, codes);
        intent.putStringArrayListExtra(BookingConfirmationActivity.EXTRA_SEAT_CATEGORIES, categories);
        intent.putExtra(BookingConfirmationActivity.EXTRA_SEAT_PRICES, prices);
        return intent;
    }

    private void addMessage(String message) {
        TextView view = new TextView(this);
        view.setText(message);
        view.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(8), dp(32), dp(8), dp(32));
        matrix.addView(view);
    }

    private String formatMoney(long value) { return money.format(value) + " đ"; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private String textExtra(String key, String fallback) {
        String value = getIntent().getStringExtra(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
