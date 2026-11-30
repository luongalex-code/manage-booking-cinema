package com.example.project_final_cinema.model;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class BookingTicketGroupTest {
    @Test
    public void groupsSeatsFromSameBookingIntoOneOrder() {
        Ticket a4 = ticket("ticket-a4", "booking-1", "A4", 90000L);
        Ticket a5 = ticket("ticket-a5", "booking-1", "A5", 120000L);
        Ticket b1 = ticket("ticket-b1", "booking-2", "B1", 90000L);

        List<BookingTicketGroup> groups = BookingTicketGroup.group(Arrays.asList(a4, a5, b1));

        assertEquals(2, groups.size());
        assertEquals("booking-1", groups.get(0).getBookingId());
        assertEquals(2, groups.get(0).getSeatCount());
        assertEquals(210000L, groups.get(0).getTotalVnd());
        assertEquals("2 ghế", groups.get(0).getSeatCountText());
    }

    @Test
    public void usesDiscountedBookingTotalWhenAvailable() {
        Ticket a4 = ticket("ticket-a4", "booking-1", "A4", 90000L);
        Ticket a5 = ticket("ticket-a5", "booking-1", "A5", 120000L);
        Booking booking = new Booking();
        booking.setTotalVnd(180000L);
        a4.getBookingItem().setBooking(booking);
        a5.getBookingItem().setBooking(booking);

        BookingTicketGroup group = BookingTicketGroup.group(Arrays.asList(a4, a5)).get(0);

        assertEquals(180000L, group.getTotalVnd());
    }

    private static Ticket ticket(String id, String bookingId, String seatCode, long price) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        BookingItem item = new BookingItem();
        item.setBookingId(bookingId);
        item.setSeatCodeSnapshot(seatCode);
        item.setUnitPriceVnd(price);
        ticket.setBookingItem(item);
        return ticket;
    }
}
