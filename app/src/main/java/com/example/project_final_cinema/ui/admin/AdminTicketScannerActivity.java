package com.example.project_final_cinema.ui.admin;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.network.AdminApi;
import com.example.project_final_cinema.network.ApiClient;
import com.example.project_final_cinema.repository.AdminRepository;
import com.google.gson.JsonObject;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanIntentResult;
import com.journeyapps.barcodescanner.ScanOptions;
import retrofit2.Call;

public final class AdminTicketScannerActivity extends AppCompatActivity {
    private AdminRepository repository;
    private Call<?> activeCall;
    private View progress;
    private TextView status;
    private TextView details;
    private boolean launched;

    private final ActivityResultLauncher<ScanOptions> scanner = registerForActivityResult(
            new ScanContract(), this::onScanResult);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_ticket_scanner);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.adminScannerRoot), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        ApiClient.initialize(getApplicationContext());
        repository = new AdminRepository(ApiClient.createService(AdminApi.class));
        progress = findViewById(R.id.progress_admin_scanner);
        status = findViewById(R.id.tv_admin_scan_status);
        details = findViewById(R.id.tv_admin_scan_details);
        findViewById(R.id.btn_admin_scanner_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_admin_scan_again).setOnClickListener(v -> launchScanner());
    }

    @Override protected void onStart() {
        super.onStart();
        AdminAccessGuard.verify(this, () -> {
            if (!launched) { launched = true; launchScanner(); }
        });
    }

    private void launchScanner() {
        if (activeCall != null) activeCall.cancel();
        setBusy(false);
        status.setText(R.string.admin_scan_ready);
        details.setText("");
        scanner.launch(new ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt(getString(R.string.admin_scan_prompt))
                .setBeepEnabled(false)
                .setOrientationLocked(true));
    }

    private void onScanResult(ScanIntentResult result) {
        if (result == null || result.getContents() == null) {
            status.setText(R.string.admin_scan_cancelled);
            return;
        }
        AdminTicketQr.Parsed parsed = AdminTicketQr.parse(result.getContents());
        if (parsed == null) {
            status.setText(R.string.admin_scan_invalid);
            details.setText(R.string.admin_scan_invalid_hint);
            return;
        }
        setBusy(true);
        status.setText(R.string.admin_scan_checking);
        activeCall = repository.checkInBooking(parsed.bookingId, parsed.bookingCode, response -> {
            activeCall = null;
            if (isFinishing() || isDestroyed()) return;
            setBusy(false);
            if (!response.isSuccess()) {
                status.setText(R.string.admin_scan_failed);
                details.setText(response.getMessage());
                AdminAccessGuard.handleStatus(this, response.getHttpStatus());
                return;
            }
            bindSuccess(response.getData());
        });
    }

    private void bindSuccess(JsonObject json) {
        status.setText(bool(json, "already_used")
                ? R.string.admin_scan_already_used : R.string.admin_scan_success);
        details.setText(getString(R.string.admin_scan_result,
                text(json, "booking_code"), text(json, "movie_title"),
                text(json, "cinema_name"), text(json, "room_name"), number(json, "ticket_count")));
    }

    private void setBusy(boolean busy) {
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        findViewById(R.id.btn_admin_scan_again).setEnabled(!busy);
    }

    private static String text(JsonObject json, String key) {
        try { return json.get(key).getAsString(); } catch (Exception error) { return ""; }
    }
    private static int number(JsonObject json, String key) {
        try { return json.get(key).getAsInt(); } catch (Exception error) { return 0; }
    }
    private static boolean bool(JsonObject json, String key) {
        try { return json.get(key).getAsBoolean(); } catch (Exception error) { return false; }
    }

    @Override protected void onDestroy() {
        if (activeCall != null) activeCall.cancel();
        super.onDestroy();
    }
}
