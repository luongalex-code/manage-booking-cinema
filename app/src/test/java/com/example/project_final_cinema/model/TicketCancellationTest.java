package com.example.project_final_cinema.model;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public final class TicketCancellationTest {
    @Test public void issuedTicketCanOnlyBeCancelledAtLeastOneHourBeforeShowtime() {
        Ticket ticket = ticket("ISSUED", "2026-11-30T12:00:00+00:00");

        assertTrue(ticket.canCancel(1_796_036_399_999L));
        assertFalse(ticket.canCancel(1_796_036_400_000L));
    }

    @Test public void usedOrInvalidTicketCannotBeCancelled() {
        assertFalse(ticket("USED", "2026-11-30T12:00:00+00:00").canCancel(0L));
        assertFalse(ticket("ISSUED", "invalid").canCancel(0L));
    }

    private static Ticket ticket(String status, String startsAt) {
        Showtime showtime = new Showtime();
        showtime.setStartsAt(startsAt);
        BookingItem item = new BookingItem();
        item.setShowtime(showtime);
        Ticket ticket = new Ticket();
        ticket.setStatus(status);
        ticket.setBookingItem(item);
        return ticket;
    }
}
