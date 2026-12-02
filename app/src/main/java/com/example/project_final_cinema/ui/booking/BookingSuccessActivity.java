package com.example.project_final_cinema.ui.booking;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.ui.home.HomeActivity;
import com.example.project_final_cinema.ui.seats.SeatSelectionActivity;
import com.example.project_final_cinema.ui.tickets.MyTicketsActivity;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;

public final class BookingSuccessActivity extends AppCompatActivity {
    public static final String EXTRA_BOOKING_CODE = "success_booking_code";
    public static final String EXTRA_TOTAL = "success_total";
    public static final String EXTRA_TICKET_IDS = "success_ticket_ids";
    public static final String EXTRA_PAYMENT_REFERENCE = "success_payment_reference";
    public static final String EXTRA_PAYMENT_PROVIDER = "success_payment_provider";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_booking_success);
        String bookingCode = getIntent().getStringExtra(EXTRA_BOOKING_CODE);
        ArrayList<String> seats = getIntent().getStringArrayListExtra(
                BookingConfirmationActivity.EXTRA_SEAT_CODES);
        long total = getIntent().getLongExtra(EXTRA_TOTAL, 0L);
        ((TextView) findViewById(R.id.tv_success_booking_code)).setText(
                bookingCode != null ? bookingCode : "");
        ((TextView) findViewById(R.id.tv_success_movie)).setText(
                textExtra(SeatSelectionActivity.EXTRA_MOVIE_TITLE));
        ((TextView) findViewById(R.id.tv_success_showtime)).setText(
                textExtra(SeatSelectionActivity.EXTRA_SHOW_TIME) + " • "
                        + textExtra(SeatSelectionActivity.EXTRA_SHOW_DATE) + " • "
                        + textExtra(SeatSelectionActivity.EXTRA_ROOM));
        ((TextView) findViewById(R.id.tv_success_seats)).setText(
                seats == null ? "" : android.text.TextUtils.join(", ", seats));
        ((TextView) findViewById(R.id.tv_success_total)).setText(
                NumberFormat.getInstance(new Locale("vi", "VN")).format(total) + " đ");
        String provider = textExtra(EXTRA_PAYMENT_PROVIDER);
        String reference = textExtra(EXTRA_PAYMENT_REFERENCE);
        ((TextView) findViewById(R.id.tv_success_payment)).setText(
                "SEPAY".equals(provider) ? "SePay VietQR • " + reference : provider + " DEMO • " + reference);
        findViewById(R.id.btn_success_view_tickets).setOnClickListener(v -> {
            startActivity(new Intent(this, MyTicketsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });
        findViewById(R.id.btn_success_home).setOnClickListener(v -> {
            startActivity(new Intent(this, HomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                findViewById(R.id.btn_success_view_tickets).performClick();
            }
        });
    }

    private String textExtra(String key) {
        String value = getIntent().getStringExtra(key);
        return value != null ? value : "";
    }
}
