package com.example.project_final_cinema.repository;

import android.content.Context;
import android.util.AtomicFile;
import com.google.gson.Gson;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Durable, account-scoped recovery metadata. Contains no credentials; excluded from backup. */
public final class BookingIntentStore {
    public static final class IntentRecord {
        public String userId;
        public String clientRequestId;
        public String showtimeId;
        public List<String> seatIds;
        public String bookingId;
        public boolean cancelPending;
    }

    private final File directory;
    private final Gson gson = new Gson();

    public BookingIntentStore(Context context) {
        directory = context.getApplicationContext().getNoBackupFilesDir();
    }

    private AtomicFile file(String userId) throws IOException {
        try {
            return new AtomicFile(new File(directory, "booking-intent-" + UUID.fromString(userId) + ".json"));
        } catch (RuntimeException e) {
            throw new IOException("Không xác định được tài khoản đặt vé.", e);
        }
    }

    public synchronized IntentRecord load(String userId) throws IOException {
        AtomicFile target = file(userId);
        if (!target.getBaseFile().exists() && !new File(target.getBaseFile().getPath() + ".bak").exists()) return null;
        IntentRecord record;
        try {
            record = gson.fromJson(new String(target.readFully(), StandardCharsets.UTF_8), IntentRecord.class);
        } catch (RuntimeException e) {
            throw new IOException("Không đọc được yêu cầu đặt vé đã lưu.", e);
        }
        if (record == null || !userId.equals(record.userId) || record.clientRequestId == null
                || record.showtimeId == null || record.seatIds == null || record.seatIds.isEmpty()) {
            throw new IOException("Yêu cầu đặt vé đã lưu không hợp lệ; chưa thể tạo yêu cầu mới.");
        }
        return record;
    }

    public synchronized IntentRecord create(String userId, String showtimeId, List<String> seatIds) throws IOException {
        IntentRecord previous = load(userId);
        if (previous != null) return previous;
        IntentRecord record = new IntentRecord();
        record.userId = userId;
        record.showtimeId = showtimeId;
        record.clientRequestId = UUID.randomUUID().toString();
        record.seatIds = new ArrayList<>(seatIds);
        Collections.sort(record.seatIds);
        save(record); // Commit before any network mutation.
        return record;
    }

    public synchronized void save(IntentRecord record) throws IOException {
        AtomicFile target = file(record.userId);
        FileOutputStream stream = null;
        try {
            stream = target.startWrite();
            stream.write(gson.toJson(record).getBytes(StandardCharsets.UTF_8));
            target.finishWrite(stream);
        } catch (IOException e) {
            if (stream != null) target.failWrite(stream);
            throw e;
        }
    }

    public synchronized void clear(IntentRecord record) throws IOException {
        IntentRecord current = load(record.userId);
        if (current != null && current.clientRequestId.equals(record.clientRequestId)) file(record.userId).delete();
    }
}
