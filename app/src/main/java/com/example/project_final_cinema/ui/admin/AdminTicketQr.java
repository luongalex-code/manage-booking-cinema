package com.example.project_final_cinema.ui.admin;

import java.util.UUID;

final class AdminTicketQr {
    private AdminTicketQr() {}

    static Parsed parse(String raw) {
        if (raw == null) return null;
        String[] parts = raw.trim().split("\\|", -1);
        if (parts.length != 5 || !"CINEAPP".equals(parts[0]) || !"1".equals(parts[1])
                || !"BOOKING".equals(parts[2]) || !validUuid(parts[3])
                || !parts[4].matches("CIN-[A-Z0-9]{8,32}")) return null;
        return new Parsed(parts[3], parts[4]);
    }

    private static boolean validUuid(String value) {
        try { UUID.fromString(value); return true; }
        catch (Exception error) { return false; }
    }

    static final class Parsed {
        final String bookingId;
        final String bookingCode;
        Parsed(String bookingId, String bookingCode) {
            this.bookingId = bookingId;
            this.bookingCode = bookingCode;
        }
    }
}
