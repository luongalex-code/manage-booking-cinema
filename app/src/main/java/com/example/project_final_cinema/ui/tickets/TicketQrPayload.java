package com.example.project_final_cinema.ui.tickets;

import com.example.project_final_cinema.model.Booking;
import com.example.project_final_cinema.model.BookingItem;
import com.example.project_final_cinema.model.Ticket;

final class TicketQrPayload {
    private TicketQrPayload() {}

    static String create(Ticket ticket) {
        BookingItem item = ticket != null ? ticket.getBookingItem() : null;
        Booking booking = item != null ? item.getBooking() : null;
        String id = booking != null ? booking.getId() : null;
        String code = booking != null ? booking.getBookingCode() : null;
        if (blank(id) || blank(code)) return "";
        return "CINEAPP|1|BOOKING|" + id.trim() + "|" + code.trim();
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
