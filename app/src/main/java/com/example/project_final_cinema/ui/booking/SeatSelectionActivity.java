package com.example.project_final_cinema.ui.booking;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.data.dto.HoldBookingResponseDTO;
import com.example.project_final_cinema.data.dto.SeatAvailabilityDTO;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class SeatSelectionActivity extends AppCompatActivity {
    public static final String EXTRA_SHOWTIME_ID = "showtime_id";

    private SeatSelectionViewModel viewModel;

    private TextView tvMovieTitle;
    private TextView tvMovieAge;
    private TextView tvShowtimeMeta;
    private TextView tvMovieDuration;

    private LinearLayout seatMatrixContainer;

    private TextView tvSelectedSeatsSummary;
    private TextView tvUnitPriceInfo;
    private TextView tvTotalPrice;
    private Button btnContinue;

    private boolean leavingForLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (requireLogin()) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_seat_selection);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.seatSelectionRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            View toolbar = findViewById(R.id.toolbar_seats);
            if (toolbar != null) {
                toolbar.setPadding(bars.left, bars.top, bars.right, 0);
            }
            View bottomBar = findViewById(R.id.fl_seats_bottom_bar);
            if (bottomBar != null) {
                int defaultPaddingHorizontal = (int) (16 * getResources().getDisplayMetrics().density);
                int defaultPaddingVertical = (int) (8 * getResources().getDisplayMetrics().density);
                bottomBar.setPadding(bars.left + defaultPaddingHorizontal, defaultPaddingVertical, bars.right + defaultPaddingHorizontal, bars.bottom + defaultPaddingVertical);
            }
            return insets;
        });

        initViews();
        setupListeners();

        viewModel = new ViewModelProvider(this, new SeatSelectionViewModel.Factory(getApplicationContext()))
                .get(SeatSelectionViewModel.class);

        observeViewModel();

        String showtimeId = getIntent().getStringExtra(EXTRA_SHOWTIME_ID);
        viewModel.init(showtimeId);
    }

    private void initViews() {
        tvMovieTitle = findViewById(R.id.tv_seat_screen_movie_title);
        tvMovieAge = findViewById(R.id.tv_seat_screen_movie_age);
        tvShowtimeMeta = findViewById(R.id.tv_seat_screen_showtime_meta);
        tvMovieDuration = findViewById(R.id.tv_seat_screen_duration);

        seatMatrixContainer = findViewById(R.id.ll_seat_matrix_container);

        tvSelectedSeatsSummary = findViewById(R.id.tv_selected_seats_summary);
        tvUnitPriceInfo = findViewById(R.id.tv_unit_price_info);
        tvTotalPrice = findViewById(R.id.tv_total_price);
        btnContinue = findViewById(R.id.btn_continue_to_confirm);
    }

    private void setupListeners() {
        findViewById(R.id.btn_back_seats).setOnClickListener(v -> finish());

        if (btnContinue != null) {
            btnContinue.setOnClickListener(v -> viewModel.holdSeats());
        }
    }

    private void observeViewModel() {
        viewModel.getShowtime().observe(this, this::bindShowtimeBrief);

        viewModel.getSeatList().observe(this, ignored -> updateSeatGrid());
        viewModel.getMyHoldSeatIds().observe(this, ignored -> updateSeatGrid());
        viewModel.getOwnHoldError().observe(this, ignored -> updateSummaryAndGrid(viewModel.getSelectedSeats().getValue()));
        viewModel.getSelectedSeats().observe(this, this::updateSummaryAndGrid);

        viewModel.getHoldingState().observe(this, ignored -> updateSummaryAndGrid(viewModel.getSelectedSeats().getValue()));
        viewModel.getHasPendingIntent().observe(this, ignored -> updateSummaryAndGrid(viewModel.getSelectedSeats().getValue()));
        viewModel.getLoadingState().observe(this, ignored -> updateSeatGrid());
        viewModel.getRecoveredBookingId().observe(this, bookingId -> {
            if (bookingId == null) return;
            viewModel.consumeRecoveredBooking();
            openBooking(bookingId, viewModel.getBookingShowtimeId());
        });

        viewModel.getHoldSuccess().observe(this, this::handleHoldSuccess);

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

    private void bindShowtimeBrief(Showtime showtime) {
        if (showtime == null) return;

        Movie m = showtime.getMovie();
        if (m != null && tvMovieTitle != null) {
            tvMovieTitle.setText(m.getTitle());
            if (tvMovieAge != null) {
                String age = m.getAgeRating();
                tvMovieAge.setText(age != null ? age : "P");
            }
            if (tvMovieDuration != null && m.getDurationMinutes() != null) {
                tvMovieDuration.setText(m.getDurationMinutes() + " ph");
            }
        }

        updateSummaryAndGrid(viewModel.getSelectedSeats().getValue());
        if (tvShowtimeMeta != null) {
            String start = showtime.getFormattedStartTime();
            String date = showtime.getFormattedDate();
            String room = showtime.getRoomName();
            tvShowtimeMeta.setText(start + " • " + date + " • " + (!room.isEmpty() ? room : "Phòng chiếu"));
        }
    }

    private void updateSummaryAndGrid(List<SeatAvailabilityDTO> selected) {
        updateSeatGrid();

        int count = selected != null ? selected.size() : 0;
        if (tvSelectedSeatsSummary != null) {
            if (count == 0) {
                tvSelectedSeatsSummary.setText("Chưa chọn ghế");
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < count; i++) {
                    sb.append(selected.get(i).getSeatCode());
                    if (i < count - 1) sb.append(", ");
                }
                sb.append(" (").append(count).append(" vé)");
                tvSelectedSeatsSummary.setText(sb.toString());
            }
        }

        Showtime st = viewModel.getShowtime().getValue();
        long total = 0;
        boolean priced = st != null && selected != null;
        if (selected != null && st != null) {
            for (SeatAvailabilityDTO seat : selected) {
                Long price = null;
                for (com.example.project_final_cinema.model.ShowtimePrice item : st.getPrices()) {
                    if (item != null && seat.getSeatCategory().equalsIgnoreCase(item.getSeatCategory())) price = item.getUnitPriceVnd();
                }
                if (price == null || price <= 0) priced = false;
                else total += price;
            }
        }
        String ownHoldErr = viewModel.getOwnHoldError().getValue();
        if (tvUnitPriceInfo != null) {
            if (ownHoldErr != null && !ownHoldErr.trim().isEmpty()) {
                tvUnitPriceInfo.setText("Tạm tính theo hạng ghế (" + ownHoldErr + ")");
            } else {
                tvUnitPriceInfo.setText("Tạm tính theo hạng ghế; giá chính thức do máy chủ xác nhận");
            }
        }
        tvTotalPrice.setText(priced ? NumberFormat.getInstance(new Locale("vi", "VN")).format(total) + " đ" : "Chưa có giá");
        boolean pending = Boolean.TRUE.equals(viewModel.getHasPendingIntent().getValue());
        boolean busy = Boolean.TRUE.equals(viewModel.getHoldingState().getValue());
        btnContinue.setEnabled((pending || count > 0) && !busy);
        btnContinue.setText(busy ? "ĐANG KHÔI PHỤC / GIỮ GHẾ..." : getContinueButtonText());
    }

    private String getContinueButtonText() {
        if (Boolean.TRUE.equals(viewModel.getHasPendingIntent().getValue())) return "KHÔI PHỤC / XEM ĐƠN ĐANG GIỮ";
        List<SeatAvailabilityDTO> selected = viewModel.getSelectedSeats().getValue();
        int count = selected != null ? selected.size() : 0;
        if (count > 0) {
            return "TIẾP TỤC (" + count + " GHẾ)";
        }
        return "TIẾP TỤC";
    }

    private void updateSeatGrid() {
        if (seatMatrixContainer == null) return;
        seatMatrixContainer.removeAllViews();

        List<SeatAvailabilityDTO> seats = viewModel.getSeatList().getValue();
        if (seats == null || seats.isEmpty()) {
            TextView tvEmpty = new TextView(this);
            tvEmpty.setText(Boolean.TRUE.equals(viewModel.getLoadingState().getValue()) ? "Đang tải sơ đồ ghế..."
                    : "Chưa có sơ đồ ghế. Chạm để tải lại.");
            tvEmpty.setOnClickListener(v -> viewModel.retry());
            tvEmpty.setTextColor(ContextCompat.getColor(this, R.color.text_tertiary));
            tvEmpty.setPadding(24, 24, 24, 24);
            seatMatrixContainer.addView(tvEmpty);
            return;
        }

        Set<String> myHoldIds = viewModel.getMyHoldSeatIds().getValue();
        if (myHoldIds == null) myHoldIds = Collections.emptySet();

        List<SeatAvailabilityDTO> selectedList = viewModel.getSelectedSeats().getValue();
        Set<String> selectedIds = new HashSet<>();
        if (selectedList != null) {
            for (SeatAvailabilityDTO s : selectedList) {
                selectedIds.add(s.getSeatId());
            }
        }

        Map<String, List<SeatAvailabilityDTO>> rowMap = new LinkedHashMap<>();
        for (SeatAvailabilityDTO dto : seats) {
            String row = dto.getRowLabel();
            if (row == null || row.isEmpty()) row = "A";
            if (!rowMap.containsKey(row)) {
                rowMap.put(row, new ArrayList<>());
            }
            rowMap.get(row).add(dto);
        }

        int dp36 = (int) (36 * getResources().getDisplayMetrics().density);
        int dp4 = (int) (4 * getResources().getDisplayMetrics().density);

        for (Map.Entry<String, List<SeatAvailabilityDTO>> entry : rowMap.entrySet()) {
            LinearLayout rowLayout = new LinearLayout(this);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            rowLayout.setGravity(Gravity.CENTER);
            rowLayout.setPadding(0, dp4, 0, dp4);

            TextView tvRowLabel = new TextView(this);
            tvRowLabel.setText(entry.getKey());
            tvRowLabel.setTextColor(ContextCompat.getColor(this, R.color.text_tertiary));
            tvRowLabel.setTextSize(12);
            tvRowLabel.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(dp36, dp36);
            labelParams.setMargins(dp4, 0, dp4, 0);
            tvRowLabel.setLayoutParams(labelParams);
            rowLayout.addView(tvRowLabel);

            for (SeatAvailabilityDTO seat : entry.getValue()) {
                TextView tvSeat = new TextView(this);
                tvSeat.setText(seat.getSeatCode());
                tvSeat.setTextSize(10);
                tvSeat.setGravity(Gravity.CENTER);

                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp36, dp36);
                params.setMargins(dp4, 0, dp4, 0);
                tvSeat.setLayoutParams(params);

                String seatId = seat.getSeatId();
                String displayState = seat.getDisplayState();

                boolean isSelected = selectedIds.contains(seatId);
                boolean isMyHold = "HELD".equals(displayState) && myHoldIds.contains(seatId);
                boolean isBookedOrHeldByOther = !isMyHold && ("HELD".equalsIgnoreCase(displayState) || "BOOKED".equalsIgnoreCase(displayState) || "BLOCKED".equalsIgnoreCase(displayState));

                if (isSelected || isMyHold) {
                    tvSeat.setBackgroundResource(R.drawable.bg_seat_selected);
                    tvSeat.setTextColor(ContextCompat.getColor(this, R.color.white));
                } else if (isBookedOrHeldByOther) {
                    tvSeat.setBackgroundResource(R.drawable.bg_seat_booked);
                    tvSeat.setTextColor(ContextCompat.getColor(this, R.color.text_tertiary));
                } else {
                    tvSeat.setBackgroundResource(R.drawable.bg_seat_available);
                    tvSeat.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
                }

                tvSeat.setOnClickListener(v -> viewModel.toggleSeatSelection(seat));
                rowLayout.addView(tvSeat);
            }

            seatMatrixContainer.addView(rowLayout);
        }
    }

    private void handleHoldSuccess(HoldBookingResponseDTO data) {
        if (data == null || data.getBookingId() == null) return;
        viewModel.consumeHoldSuccess();

        openBooking(data.getBookingId(), data.getShowtimeId());
    }

    private void openBooking(String bookingId, String showtimeId) {
        Intent intent = new Intent(this, BookingConfirmationActivity.class);
        intent.putExtra(BookingConfirmationActivity.EXTRA_BOOKING_ID, bookingId);
        intent.putExtra(BookingConfirmationActivity.EXTRA_SHOWTIME_ID, showtimeId);
        startActivity(intent);
    }

    @Override protected void onResume() {
        super.onResume();
        if (requireLogin()) return;
        if (viewModel != null) viewModel.loadData();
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
        startActivity(new Intent(this, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
