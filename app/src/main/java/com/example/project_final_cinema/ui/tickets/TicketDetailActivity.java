package com.example.project_final_cinema.ui.tickets;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.Cinema;
import com.example.project_final_cinema.model.ScreeningRoom;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.model.Ticket;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.home.PosterUrlResolver;

public class TicketDetailActivity extends AppCompatActivity {
    public static final String EXTRA_TICKET_ID = "ticket_id";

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

        String ticketId = getIntent().getStringExtra(EXTRA_TICKET_ID);
        viewModel.loadTicketDetail(ticketId);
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
        qrContainer = findViewById(R.id.fl_qr_code_container);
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
            btnCancelTicket.setText(R.string.ticket_cancel_not_supported);
            btnCancelTicket.setOnClickListener(v ->
                    Toast.makeText(this, "Chức năng hủy vé chưa khả dụng trong T05 (Chỉ đọc).", Toast.LENGTH_SHORT).show());
        }
    }

    private void observeViewModel() {
        viewModel.getTicket().observe(this, this::bindTicketDetail);

        viewModel.getLoadingState().observe(this, ignored -> renderState());
        viewModel.getErrorMessage().observe(this, ignored -> renderState());
        viewModel.getEmptyState().observe(this, ignored -> renderState());

        viewModel.getAuthExpired().observe(this, expired -> {
            if (Boolean.TRUE.equals(expired)) {
                Toast.makeText(this, "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", Toast.LENGTH_LONG).show();
                openLogin();
            }
        });
    }

    private void bindTicketDetail(Ticket ticket) {
        if (ticket == null) return;

        if (tvStatusBadge != null) {
            tvStatusBadge.setText(ticket.getStatusDisplay());
        }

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

        // V03: Seat Position (Only the seat belonging to this specific ticket!)
        if (tvSeat != null) {
            String seatName = ticket.getSeatName();
            if (!seatName.isEmpty() && !"Ghế".equals(seatName)) {
                tvSeat.setText(seatName);
                tvSeat.setVisibility(View.VISIBLE);
            } else {
                tvSeat.setVisibility(View.GONE);
            }
        }

        if (tvTotalPrice != null) {
            tvTotalPrice.setText(ticket.getFormattedPrice());
        }

        // QR Code: Show ONLY if valid QR data is returned from Backend
        String qr = ticket.getQrCode();
        if (qrContainer != null) {
            if (qr != null && !qr.trim().isEmpty()) {
                qrContainer.setVisibility(View.VISIBLE);
            } else {
                qrContainer.setVisibility(View.GONE);
            }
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
        if (cancelPolicyBox != null) cancelPolicyBox.setVisibility(showContent ? View.VISIBLE : View.GONE);
        if (cancelActionAction != null) cancelActionAction.setVisibility(showContent ? View.VISIBLE : View.GONE);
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
