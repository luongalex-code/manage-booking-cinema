package com.example.project_final_cinema.ui.tickets;

import android.content.Intent;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.data.ServerClock;
import com.example.project_final_cinema.model.Cinema;
import com.example.project_final_cinema.model.ScreeningRoom;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.model.Ticket;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.home.PosterUrlResolver;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.text.NumberFormat;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class TicketDetailActivity extends AppCompatActivity {
    public static final String EXTRA_TICKET_ID = "ticket_id";
    public static final String EXTRA_BOOKING_ID = "booking_id";

    private TicketDetailViewModel viewModel;
    private View statusBanner;
    private View stitchedCard;
    private View cancelPolicyBox;
    private View cancelActionAction;
    private View progress;
    private View emptyView;
    private View errorContainer;
    private TextView errorText;
    private Button retryButton;

    private TextView tvStatusBadge;
    private ImageView ivPoster;
    private TextView tvTicketCode;
    private TextView tvMovieTitle;
    private TextView tvFormatBadge;
    private TextView tvDurationAge;
    private TextView tvHallName;
    private TextView tvCinemaAddress;
    private TextView tvScreeningDate;
    private TextView tvScreeningTime;
    private TextView tvSeat;
    private TextView tvTotalPrice;
    private View qrContainer;
    private ImageView ivTicketQr;
    private TextView tvTicketQrCode;
    private TextView tvTicketQrHint;
    private Button btnCancelTicket;
    private boolean leavingForLogin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (requireLogin()) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_ticket_detail);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.ticketDetailRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        initViews();
        setupListeners();

        viewModel = new ViewModelProvider(this, new TicketDetailViewModel.Factory(getApplicationContext()))
                .get(TicketDetailViewModel.class);

        observeViewModel();

        String bookingId = getIntent().getStringExtra(EXTRA_BOOKING_ID);
        if (bookingId != null && !bookingId.trim().isEmpty()) {
            viewModel.loadBookingDetail(bookingId);
        } else {
            viewModel.loadTicketDetail(getIntent().getStringExtra(EXTRA_TICKET_ID));
        }
    }

    private void initViews() {
        statusBanner = findViewById(R.id.ll_ticket_status_banner);
        stitchedCard = findViewById(R.id.ll_ticket_stitched_card);
        cancelPolicyBox = findViewById(R.id.ll_cancel_policy_box);
        cancelActionAction = findViewById(R.id.ll_cancel_ticket_action);

        progress = findViewById(R.id.progressTicketDetail);
        emptyView = findViewById(R.id.tvTicketDetailEmpty);
        errorContainer = findViewById(R.id.ticketDetailErrorContainer);
        errorText = findViewById(R.id.tvTicketDetailError);
        retryButton = findViewById(R.id.btnRetryTicketDetail);

        tvStatusBadge = findViewById(R.id.tv_ticket_status_badge);
        ivPoster = findViewById(R.id.iv_ticket_detail_poster);
        tvTicketCode = findViewById(R.id.tv_ticket_code);
        tvMovieTitle = findViewById(R.id.tv_ticket_movie_title);
        tvFormatBadge = findViewById(R.id.tv_ticket_format_badge);
        tvDurationAge = findViewById(R.id.tv_ticket_duration_age);
        tvHallName = findViewById(R.id.tv_ticket_hall_name);
        tvCinemaAddress = findViewById(R.id.tv_ticket_cinema_address);
        tvScreeningDate = findViewById(R.id.tv_ticket_screening_date);
        tvScreeningTime = findViewById(R.id.tv_ticket_screening_time);
        tvSeat = findViewById(R.id.tv_ticket_detail_seat);
        tvTotalPrice = findViewById(R.id.tv_ticket_total_price);
        qrContainer = findViewById(R.id.ll_ticket_qr);
        ivTicketQr = findViewById(R.id.iv_ticket_qr);
        tvTicketQrCode = findViewById(R.id.tv_ticket_qr_code);
        tvTicketQrHint = findViewById(R.id.tv_ticket_qr_hint);
        btnCancelTicket = findViewById(R.id.btn_cancel_ticket);

        if (statusBanner != null) statusBanner.setVisibility(View.GONE);
        if (tvFormatBadge != null) tvFormatBadge.setVisibility(View.GONE);
    }

    private void setupListeners() {
        findViewById(R.id.btn_back_ticket_detail).setOnClickListener(v -> finish());

        if (retryButton != null) {
            retryButton.setOnClickListener(v -> viewModel.retry());
        }

        if (btnCancelTicket != null) {
            btnCancelTicket.setEnabled(false);
            btnCancelTicket.setText(R.string.btn_cancel_ticket);
            btnCancelTicket.setOnClickListener(v -> showCancelConfirmation());
        }
    }

    private void observeViewModel() {
        viewModel.getTicket().observe(this, this::bindTicketDetail);
        viewModel.getBookingTickets().observe(this, this::bindBookingTickets);

        viewModel.getLoadingState().observe(this, ignored -> renderState());
        viewModel.getErrorMessage().observe(this, ignored -> renderState());
        viewModel.getEmptyState().observe(this, ignored -> renderState());

        viewModel.getAuthExpired().observe(this, expired -> {
            if (Boolean.TRUE.equals(expired)) {
                Toast.makeText(this, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", Toast.LENGTH_LONG).show();
                openLogin();
            }
        });
        viewModel.getCancelling().observe(this, cancelling -> {
            if (btnCancelTicket != null) {
                boolean busy = Boolean.TRUE.equals(cancelling);
                btnCancelTicket.setEnabled(!busy && canCancel(viewModel.getTicket().getValue()));
                btnCancelTicket.setText(busy ? "ĐANG HỦY..." : getString(R.string.btn_cancel_ticket));
            }
        });
        viewModel.getCancelResult().observe(this, result -> {
            if (result != null && result.isSuccess()) {
                String message = "Đã hủy vé và trả ghế thành công.";
                if (result.isRefunded()) {
                    message += " Hoàn " + NumberFormat.getInstance(new Locale("vi", "VN"))
                            .format(result.getRefundAmountVnd()) + " đ qua "
                            + result.getPaymentProvider() + " DEMO ("
                            + result.getRefundReference() + ").";
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                setResult(RESULT_OK);
                finish();
            }
        });
        viewModel.getCancelError().observe(this, message -> {
            if (message != null && !message.trim().isEmpty())
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        });
    }

    private void bindTicketDetail(Ticket ticket) {
        if (ticket == null) return;

        if (tvStatusBadge != null) {
            tvStatusBadge.setText(ticket.getStatusDisplay());
        }
        if (btnCancelTicket != null) btnCancelTicket.setEnabled(canCancel(ticket));
        bindTicketQr(ticket);

        String code = ticket.getTicketCode();
        if (tvTicketCode != null) {
            tvTicketCode.setText(!code.isEmpty() ? "MÃ: #" + code : "");
            tvTicketCode.setVisibility(!code.isEmpty() ? View.VISIBLE : View.GONE);
        }

        if (tvMovieTitle != null) {
            tvMovieTitle.setText(ticket.getMovieTitle());
        }

        String duration = ticket.getMovieDurationText();
        if (tvDurationAge != null) {
            tvDurationAge.setText(duration);
            tvDurationAge.setVisibility(!duration.isEmpty() ? View.VISIBLE : View.GONE);
        }

        if (tvHallName != null) {
            tvHallName.setText(ticket.getCinemaAndRoomName());
        }

        // V03: Cinema Address
        if (tvCinemaAddress != null) {
            String address = getCinemaAddress(ticket);
            if (!address.isEmpty()) {
                tvCinemaAddress.setText(address);
                tvCinemaAddress.setVisibility(View.VISIBLE);
            } else {
                tvCinemaAddress.setVisibility(View.GONE);
            }
        }

        // V03: Date & Showtime
        Showtime st = ticket.getBookingItem() != null ? ticket.getBookingItem().getShowtime() : null;
        if (st != null) {
            String date = st.getFormattedDate();
            String time = st.getFormattedStartTime();
            if (tvScreeningDate != null) {
                tvScreeningDate.setText(date);
                tvScreeningDate.setVisibility(!date.isEmpty() ? View.VISIBLE : View.GONE);
            }
            if (tvScreeningTime != null) {
                tvScreeningTime.setText(time);
                tvScreeningTime.setVisibility(!time.isEmpty() ? View.VISIBLE : View.GONE);
            }
        } else {
            if (tvScreeningDate != null) tvScreeningDate.setVisibility(View.GONE);
            if (tvScreeningTime != null) tvScreeningTime.setVisibility(View.GONE);
        }

        if (ivPoster != null) {
            Glide.with(this)
                    .load(PosterUrlResolver.resolve(ticket.getMoviePosterPath()))
                    .placeholder(R.drawable.movie_poster_placeholder)
                    .error(R.drawable.movie_poster_placeholder)
                    .fallback(R.drawable.movie_poster_placeholder)
                    .centerCrop()
                    .into(ivPoster);
        }
    }

    private void bindBookingTickets(List<Ticket> tickets) {
        if (tickets == null || tickets.isEmpty()) return;
        android.widget.LinearLayout badges = findViewById(R.id.ll_ticket_seat_badges);
        badges.removeAllViews();
        Long bookingTotal = tickets.get(0).getBookingTotalVnd();
        boolean hasBookingTotal = bookingTotal != null && bookingTotal >= 0L;
        long total = hasBookingTotal ? bookingTotal : 0L;
        for (Ticket item : tickets) {
            Long price = item.getPriceVnd();
            if (!hasBookingTotal && price != null) total += price;
            TextView badge = new TextView(this);
            badge.setText(item.getSeatName());
            badge.setTextColor(ContextCompat.getColor(this, R.color.white));
            badge.setTextSize(14);
            badge.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            badge.setGravity(android.view.Gravity.CENTER);
            badge.setBackgroundResource(R.drawable.bg_chip_selected);
            badge.setPadding(dp(10), dp(4), dp(10), dp(4));
            android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMarginStart(dp(6));
            params.topMargin = dp(4);
            badges.addView(badge, params);
        }
        if (tvTotalPrice != null) {
            tvTotalPrice.setText(NumberFormat.getInstance(new Locale("vi", "VN")).format(total) + " đ");
        }
    }

    private boolean canCancel(Ticket ticket) {
        return ticket != null && ticket.canCancel(ServerClock.now());
    }

    private void bindTicketQr(Ticket ticket) {
        String payload = TicketQrPayload.create(ticket);
        boolean active = "ISSUED".equalsIgnoreCase(ticket.getStatus()) && !payload.isEmpty();
        if (qrContainer != null) qrContainer.setVisibility(View.VISIBLE);
        if (!active) {
            if (ivTicketQr != null) ivTicketQr.setVisibility(View.GONE);
            if (tvTicketQrCode != null) tvTicketQrCode.setVisibility(View.GONE);
            if (tvTicketQrHint != null) tvTicketQrHint.setText(R.string.ticket_qr_invalid);
            return;
        }
        try {
            if (ivTicketQr != null) {
                ivTicketQr.setImageBitmap(createQrBitmap(payload, dp(196)));
                ivTicketQr.setVisibility(View.VISIBLE);
            }
            String bookingCode = ticket.getBookingItem().getBooking().getBookingCode();
            if (tvTicketQrCode != null) {
                tvTicketQrCode.setText(getString(R.string.ticket_qr_booking_code, bookingCode));
                tvTicketQrCode.setVisibility(View.VISIBLE);
            }
            if (tvTicketQrHint != null) tvTicketQrHint.setText(R.string.ticket_qr_hint);
        } catch (WriterException error) {
            if (ivTicketQr != null) ivTicketQr.setVisibility(View.GONE);
            if (tvTicketQrCode != null) tvTicketQrCode.setVisibility(View.GONE);
            if (tvTicketQrHint != null) tvTicketQrHint.setText(R.string.ticket_qr_invalid);
        }
    }

    private static Bitmap createQrBitmap(String payload, int size) throws WriterException {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 1);
        BitMatrix matrix = new MultiFormatWriter().encode(
                payload, BarcodeFormat.QR_CODE, size, size, hints);
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                pixels[y * size + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size);
        return bitmap;
    }

    private void showCancelConfirmation() {
        Ticket ticket = viewModel.getTicket().getValue();
        if (!canCancel(ticket)) return;
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_cancel_booking);
        dialog.setCancelable(true);
        List<Ticket> tickets = viewModel.getBookingTickets().getValue();
        int count = tickets != null ? tickets.size() : 1;
        ((TextView) dialog.findViewById(R.id.tv_cancel_booking_message)).setText(
                "Thao tác này sẽ hủy toàn bộ " + count
                        + " ghế, vô hiệu vé và trả ghế về sơ đồ. Nếu đơn đã thanh toán demo, "
                        + "hệ thống sẽ hoàn toàn bộ số tiền. Hành động không thể hoàn tác.");
        dialog.findViewById(R.id.btn_cancel_dialog_keep).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btn_cancel_dialog_confirm).setOnClickListener(v -> {
            dialog.dismiss();
            viewModel.cancelCurrentBooking();
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.width = WindowManager.LayoutParams.MATCH_PARENT;
            params.dimAmount = 0.72f;
            window.setAttributes(params);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String getCinemaAddress(Ticket ticket) {
        if (ticket != null && ticket.getBookingItem() != null && ticket.getBookingItem().getShowtime() != null) {
            ScreeningRoom room = ticket.getBookingItem().getShowtime().getScreeningRoom();
            if (room != null && room.getCinema() != null) {
                String addr = room.getCinema().getAddressLine();
                return addr != null ? addr.trim() : "";
            }
        }
        return "";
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

        // V05: Content views & Status Banner are ONLY visible when valid ticket is loaded
        boolean showContent = !loading && error == null && !empty && viewModel.getTicket().getValue() != null;
        if (statusBanner != null) statusBanner.setVisibility(showContent ? View.VISIBLE : View.GONE);
        if (stitchedCard != null) stitchedCard.setVisibility(showContent ? View.VISIBLE : View.GONE);
        boolean cancellable = showContent && canCancel(viewModel.getTicket().getValue());
        if (cancelPolicyBox != null) cancelPolicyBox.setVisibility(cancellable ? View.VISIBLE : View.GONE);
        if (cancelActionAction != null) cancelActionAction.setVisibility(cancellable ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        requireLogin();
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
}
