package com.example.project_final_cinema.model;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class BookingTicketGroup {
    private final String bookingId;
    private final List<Ticket> tickets;

    private BookingTicketGroup(String bookingId, List<Ticket> tickets) {
        this.bookingId = bookingId;
        this.tickets = Collections.unmodifiableList(new ArrayList<>(tickets));
    }

    public String getBookingId() { return bookingId; }
    public List<Ticket> getTickets() { return tickets; }
    public Ticket getRepresentative() { return tickets.isEmpty() ? null : tickets.get(0); }
    public int getSeatCount() { return tickets.size(); }

    public long getTotalVnd() {
        Ticket representative = getRepresentative();
        Long bookingTotal = representative != null ? representative.getBookingTotalVnd() : null;
        if (bookingTotal != null && bookingTotal >= 0L) return bookingTotal;
        long total = 0L;
        for (Ticket ticket : tickets) {
            Long price = ticket.getPriceVnd();
            if (price != null) total += price;
        }
        return total;
    }

    public String getFormattedTotal() {
        return NumberFormat.getInstance(new Locale("vi", "VN")).format(getTotalVnd()) + " đ";
    }

    public String getSeatCountText() { return getSeatCount() + " ghế"; }

    public static List<BookingTicketGroup> group(List<Ticket> source) {
        LinkedHashMap<String, List<Ticket>> grouped = new LinkedHashMap<>();
        if (source != null) {
            for (Ticket ticket : source) {
                if (ticket == null) continue;
                String bookingId = ticket.getBookingItem() != null
                        ? ticket.getBookingItem().getBookingId() : null;
                if (bookingId == null || bookingId.trim().isEmpty()) bookingId = "ticket:" + ticket.getId();
                grouped.computeIfAbsent(bookingId, ignored -> new ArrayList<>()).add(ticket);
            }
        }
        ArrayList<BookingTicketGroup> result = new ArrayList<>();
        for (Map.Entry<String, List<Ticket>> entry : grouped.entrySet())
            result.add(new BookingTicketGroup(entry.getKey(), entry.getValue()));
        return result;
    }
}
