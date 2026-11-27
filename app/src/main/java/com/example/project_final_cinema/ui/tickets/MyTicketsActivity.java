package com.example.project_final_cinema.ui.tickets;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.Ticket;
import com.example.project_final_cinema.model.BookingTicketGroup;
import com.example.project_final_cinema.session.SessionManager;
import com.example.project_final_cinema.ui.auth.LoginActivity;
import com.example.project_final_cinema.ui.home.HomeActivity;
import com.example.project_final_cinema.ui.profile.ProfileActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.util.List;

public class MyTicketsActivity extends AppCompatActivity {

    private MyTicketsViewModel viewModel;
    private View scrollMyTickets;
    private View progress;
    private View emptyView;
    private View errorContainer;
    private TextView errorText;
    private Button retryButton;

    private TextView tvTicketsCountBadge;
    private Button btnFilterAll;
    private Button btnFilterBooked;
    private Button btnFilterWatched;

    private RecyclerView rvTicketsList;
    private TicketAdapter ticketAdapter;
    private BottomNavigationView bottomNavigation;
    private boolean leavingForLogin = false;
    private boolean firstResume = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (requireLogin()) return;
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_my_tickets);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.myTicketsRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        initViews();
        setupRecyclerView();
        setupListeners();

        viewModel = new ViewModelProvider(this, new MyTicketsViewModel.Factory(getApplicationContext()))
                .get(MyTicketsViewModel.class);

        observeViewModel();
        viewModel.loadTickets();
    }

    private void initViews() {
        scrollMyTickets = findViewById(R.id.scroll_my_tickets);
        progress = findViewById(R.id.progressMyTickets);
        emptyView = findViewById(R.id.ll_empty_state);
        errorContainer = findViewById(R.id.myTicketsErrorContainer);
        errorText = findViewById(R.id.tvMyTicketsError);
        retryButton = findViewById(R.id.btnRetryMyTickets);

        tvTicketsCountBadge = findViewById(R.id.tv_total_tickets_count_badge);
        btnFilterAll = findViewById(R.id.btn_filter_all);
        btnFilterBooked = findViewById(R.id.btn_filter_booked);
        btnFilterWatched = findViewById(R.id.btn_filter_watched);

        rvTicketsList = findViewById(R.id.rv_tickets_list);
        bottomNavigation = findViewById(R.id.bottom_navigation_tickets);
    }

    private void setupRecyclerView() {
        ticketAdapter = new TicketAdapter(this::onTicketSelected);
        rvTicketsList.setLayoutManager(new LinearLayoutManager(this));
        rvTicketsList.setAdapter(ticketAdapter);
    }

    private void setupListeners() {
        if (retryButton != null) {
            retryButton.setOnClickListener(v -> viewModel.retry());
        }

        if (btnFilterAll != null) {
            btnFilterAll.setOnClickListener(v -> viewModel.setFilter(MyTicketsViewModel.FilterType.ALL));
        }

        if (btnFilterBooked != null) {
            btnFilterBooked.setOnClickListener(v -> viewModel.setFilter(MyTicketsViewModel.FilterType.BOOKED));
        }

        if (btnFilterWatched != null) {
            btnFilterWatched.setOnClickListener(v -> viewModel.setFilter(MyTicketsViewModel.FilterType.WATCHED));
        }

        if (bottomNavigation != null) {
            bottomNavigation.setSelectedItemId(R.id.nav_tickets);
            bottomNavigation.setOnItemSelectedListener(item -> {
                if (item.getItemId() == R.id.nav_home) {
                    startActivity(new Intent(this, HomeActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                    finish();
                    return true;
                }
                if (item.getItemId() == R.id.nav_profile) {
                    startActivity(new Intent(this, ProfileActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                    finish();
                    return true;
                }
                return item.getItemId() == R.id.nav_tickets;
            });
        }
    }

    private void observeViewModel() {
        viewModel.getFilteredTickets().observe(this, this::bindTicketsList);
        viewModel.getCurrentFilter().observe(this, this::updateFilterChips);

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

    private void bindTicketsList(List<Ticket> tickets) {
        List<BookingTicketGroup> bookings = BookingTicketGroup.group(tickets);
        int count = bookings.size();
        if (tvTicketsCountBadge != null) {
            tvTicketsCountBadge.setText(count + " đơn");
        }
        ticketAdapter.setTickets(bookings);
    }

    private void updateFilterChips(MyTicketsViewModel.FilterType filter) {
        if (filter == null) filter = MyTicketsViewModel.FilterType.ALL;

        updateChipStyle(btnFilterAll, filter == MyTicketsViewModel.FilterType.ALL);
        updateChipStyle(btnFilterBooked, filter == MyTicketsViewModel.FilterType.BOOKED);
        updateChipStyle(btnFilterWatched, filter == MyTicketsViewModel.FilterType.WATCHED);
    }

    private void updateChipStyle(Button button, boolean selected) {
        if (button == null) return;
        if (selected) {
            button.setBackgroundResource(R.drawable.bg_chip_selected);
            button.setTextColor(ContextCompat.getColor(this, R.color.white));
        } else {
            button.setBackgroundResource(R.drawable.bg_chip_unselected);
            button.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void onTicketSelected(BookingTicketGroup booking) {
        if (booking == null || booking.getBookingId() == null
                || booking.getBookingId().startsWith("ticket:")) return;
        Intent intent = new Intent(this, TicketDetailActivity.class);
        intent.putExtra(TicketDetailActivity.EXTRA_BOOKING_ID, booking.getBookingId());
        startActivity(intent);
    }

    private void renderState() {
        boolean loading = Boolean.TRUE.equals(viewModel.getLoadingState().getValue());
        boolean empty = Boolean.TRUE.equals(viewModel.getEmptyState().getValue());
        String error = viewModel.getErrorMessage().getValue();

        scrollMyTickets.setVisibility(View.VISIBLE);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);

        boolean showError = !loading && error != null;
        errorContainer.setVisibility(showError ? View.VISIBLE : View.GONE);
        if (showError) {
            errorText.setText(error);
        }

        boolean showEmpty = !loading && error == null && empty;
        emptyView.setVisibility(showEmpty ? View.VISIBLE : View.GONE);

        boolean showList = !loading && error == null && !empty;
        rvTicketsList.setVisibility(showList ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (firstResume) {
            firstResume = false;
        } else if (viewModel != null) {
            viewModel.retry();
        }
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
