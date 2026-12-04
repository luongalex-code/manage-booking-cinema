package com.example.project_final_cinema.ui.admin;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.repository.AuthRepository;
import com.example.project_final_cinema.ui.home.HomeActivity;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AdminDashboardActivity extends AppCompatActivity {
    private final Calendar[] reportDates = {
            AdminDashboardStats.reportCalendar(), AdminDashboardStats.reportCalendar(),
            AdminDashboardStats.reportCalendar(), AdminDashboardStats.reportCalendar()
    };
    private Map<String, String> reportCinemas = Collections.emptyMap();
    private String cinemaId = "";
    private boolean byMonth;
    private boolean canLoadReport;
    private AdminViewModel viewModel;
    private View logoutButton;
    private boolean loggingOut;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_dashboard);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.adminDashboardRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        if (state != null) {
            long[] dates = state.getLongArray("report_dates");
            if (dates != null && dates.length == reportDates.length) {
                for (int i = 0; i < dates.length; i++) reportDates[i].setTimeInMillis(dates[i]);
            }
            byMonth = state.getBoolean("report_month");
            cinemaId = state.getString("report_cinema", "");
        }
        viewModel = new ViewModelProvider(this, new AdminViewModel.Factory(this)).get(AdminViewModel.class);
        bindMenu();
        bindReportFilters();
        bindStats(null);
        observe();
    }

    @Override protected void onResume() {
        super.onResume();
        canLoadReport = false;
        AdminAccessGuard.verify(this, () -> {
            canLoadReport = true;
            refreshReport();
            viewModel.loadDashboard();
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        long[] dates = new long[reportDates.length];
        for (int i = 0; i < dates.length; i++) dates[i] = reportDates[i].getTimeInMillis();
        state.putLongArray("report_dates", dates);
        state.putBoolean("report_month", byMonth);
        state.putString("report_cinema", cinemaId);
    }

    private void bindReportFilters() {
        MaterialButtonToggleGroup modes = findViewById(R.id.admin_report_modes);
        modes.check(byMonth ? R.id.btn_admin_report_month : R.id.btn_admin_report_day);
        modes.addOnButtonCheckedListener((group, checkedId, checked) -> {
            if (!checked) return;
            byMonth = checkedId == R.id.btn_admin_report_month;
            refreshReport();
        });
        findViewById(R.id.btn_admin_report_from).setOnClickListener(view -> pickBoundary(true));
        findViewById(R.id.btn_admin_report_to).setOnClickListener(view -> pickBoundary(false));
        findViewById(R.id.btn_admin_report_cinema).setOnClickListener(view -> pickCinema());
        refreshReport();
    }

    private Calendar boundary(boolean from) {
        return reportDates[(byMonth ? 2 : 0) + (from ? 0 : 1)];
    }

    private void pickBoundary(boolean from) {
        Calendar current = boundary(from);
        if (byMonth) {
            pickReportMonth(from, current);
        } else {
            new DatePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert,
                    (picker, year, month, day) -> setBoundary(from, year, month, day),
                    current.get(Calendar.YEAR), current.get(Calendar.MONTH),
                    current.get(Calendar.DAY_OF_MONTH)).show();
        }
    }

    private void pickReportMonth(boolean from, Calendar current) {
        MaterialAlertDialogBuilder builder = reportDialog();
        View fields = getLayoutInflater().cloneInContext(builder.getContext())
                .inflate(R.layout.dialog_admin_report_month, null);
        EditText month = fields.findViewById(R.id.admin_report_month_input);
        EditText year = fields.findViewById(R.id.admin_report_year_input);
        month.setText(String.valueOf(current.get(Calendar.MONTH) + 1));
        year.setText(String.valueOf(current.get(Calendar.YEAR)));
        AlertDialog dialog = builder.setTitle(from ? R.string.admin_report_from_month : R.string.admin_report_to_month)
                .setView(fields)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.admin_report_apply, null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int selectedMonth = readNumber(month);
            int selectedYear = readNumber(year);
            if (selectedMonth < 1 || selectedMonth > 12) {
                month.setError(getString(R.string.admin_report_month_error));
                return;
            }
            if (selectedYear < 1900 || selectedYear > 2100) {
                year.setError(getString(R.string.admin_report_year_error));
                return;
            }
            setBoundary(from, selectedYear, selectedMonth - 1, 1);
            dialog.dismiss();
        });
    }

    private static int readNumber(EditText input) {
        try {
            return Integer.parseInt(input.getText().toString());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private void setBoundary(boolean from, int year, int month, int day) {
        Calendar selected = boundary(from);
        selected.clear();
        selected.set(year, month, day);
        if (AdminDashboardStats.periodStart(boundary(true), byMonth)
                .after(AdminDashboardStats.periodStart(boundary(false), byMonth))) {
            boundary(!from).setTimeInMillis(selected.getTimeInMillis());
        }
        refreshReport();
    }

    private void pickCinema() {
        List<String> ids = new ArrayList<>();
        ids.add("");
        ids.addAll(reportCinemas.keySet());
        String[] labels = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) labels[i] = cinemaLabel(ids.get(i));
        reportDialog().setTitle(R.string.admin_report_cinema)
                .setSingleChoiceItems(labels, ids.indexOf(cinemaId), (dialog, index) -> {
                    cinemaId = ids.get(index);
                    refreshReport();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private String cinemaLabel(String id) {
        String name = reportCinemas.get(id);
        return name == null ? getString(R.string.admin_report_all_cinemas) : name;
    }

    private MaterialAlertDialogBuilder reportDialog() {
        return new MaterialAlertDialogBuilder(this, androidx.appcompat.R.style.ThemeOverlay_AppCompat_Dark)
                .setBackground(AppCompatResources.getDrawable(this, R.drawable.bg_card));
    }

    private void refreshReport() {
        ((TextView) findViewById(R.id.btn_admin_report_from)).setText(
                getString(R.string.admin_report_from, formatBoundary(boundary(true))));
        ((TextView) findViewById(R.id.btn_admin_report_to)).setText(
                getString(R.string.admin_report_to, formatBoundary(boundary(false))));
        ((TextView) findViewById(R.id.btn_admin_report_cinema)).setText(cinemaLabel(cinemaId));
        if (canLoadReport) viewModel.filterDashboard(boundary(true), boundary(false), byMonth, cinemaId);
    }

    private String formatBoundary(Calendar date) {
        return byMonth
                ? String.format(Locale.US, "%02d/%04d", date.get(Calendar.MONTH) + 1, date.get(Calendar.YEAR))
                : String.format(Locale.US, "%02d/%02d/%04d", date.get(Calendar.DAY_OF_MONTH),
                        date.get(Calendar.MONTH) + 1, date.get(Calendar.YEAR));
    }
    private void bindMenu(){findViewById(R.id.admin_menu_scan).setOnClickListener(v->startActivity(new Intent(this,AdminTicketScannerActivity.class)));open(R.id.admin_menu_movies,"movies");open(R.id.admin_menu_cinemas,"cinemas");open(R.id.admin_menu_rooms,"rooms");open(R.id.admin_menu_seats,"seats");open(R.id.admin_menu_showtimes,"showtimes");open(R.id.admin_menu_bookings,"bookings");logoutButton=findViewById(R.id.btn_admin_logout);logoutButton.setOnClickListener(v->logout());}
    private void logout() {
        if (loggingOut) return;
        loggingOut = true;
        logoutButton.setEnabled(false);
        logoutButton.setAlpha(.5f);
        AuthRepository.getInstance(this).logout(result -> {
            if (isFinishing() || isDestroyed()) return;
            String message = result.getData();
            Toast.makeText(this, message == null ? "Đã đăng xuất." : message, Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, HomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });
    }
    private void open(int id,String entity){findViewById(id).setOnClickListener(v->startActivity(new Intent(this,AdminManagementActivity.class).putExtra(AdminManagementActivity.EXTRA_ENTITY,entity)));}
    private void observe() {
        viewModel.getDashboard().observe(this, this::bindStats);
        viewModel.getReportCinemas().observe(this, cinemas -> {
            reportCinemas = cinemas;
            boolean removedCinema = !cinemaId.isEmpty() && !cinemas.containsKey(cinemaId);
            if (removedCinema) cinemaId = "";
            TextView button = findViewById(R.id.btn_admin_report_cinema);
            button.setText(cinemaLabel(cinemaId));
            button.setEnabled(!cinemas.isEmpty());
            if (removedCinema) refreshReport();
        });
        viewModel.getLoading().observe(this, loading -> findViewById(R.id.progress_admin)
                .setVisibility(Boolean.TRUE.equals(loading) ? View.VISIBLE : View.GONE));
        viewModel.getError().observe(this, error -> {
            if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        });
        viewModel.getErrorStatus().observe(this, status -> {
            if (status != null) AdminAccessGuard.handleStatus(this, status);
        });
    }
    private void bindStats(AdminDashboardStats stats) {
        NumberFormat number = NumberFormat.getIntegerInstance(new Locale("vi", "VN"));
        String missing = getString(R.string.admin_report_no_value);
        stat(R.id.stat_movies, R.string.admin_report_movie_count, stats == null ? missing : number.format(stats.movies));
        stat(R.id.stat_showtimes, R.string.admin_report_showtime_count,
                stats == null ? missing : number.format(stats.showtimes.size()));
        TextView revenue = findViewById(R.id.admin_report_revenue);
        revenue.setText(stats == null ? missing : getString(R.string.admin_report_currency, number.format(stats.revenue)));
        TextView tickets = findViewById(R.id.admin_report_tickets);
        tickets.setText(getString(R.string.admin_report_ticket_count, stats == null ? missing : number.format(stats.tickets)));
        View showtimesButton = findViewById(R.id.btn_admin_report_showtimes);
        if (stats != null && !stats.showtimes.isEmpty()) {
            showtimesButton.setVisibility(View.VISIBLE);
            showtimesButton.setOnClickListener(view -> showReportShowtimes(stats.showtimes));
        } else {
            showtimesButton.setVisibility(View.GONE);
            showtimesButton.setOnClickListener(null);
        }
    }

    private void showReportShowtimes(List<JsonObject> showtimes) {
        String[] labels = new String[showtimes.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = AdminDashboardStats.formatShowtime(showtimes.get(i));
        reportDialog().setTitle(R.string.admin_report_view_showtimes)
                .setItems(labels, null)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void stat(int rootId, int label, String value) {
        View root = findViewById(rootId);
        ((TextView) root.findViewById(R.id.tv_stat_label)).setText(label);
        ((TextView) root.findViewById(R.id.tv_stat_value)).setText(value);
    }
}
