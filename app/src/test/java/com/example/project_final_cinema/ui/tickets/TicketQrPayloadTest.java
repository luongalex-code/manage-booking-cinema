package com.example.project_final_cinema.ui.tickets;

import static org.junit.Assert.assertEquals;

import com.example.project_final_cinema.model.Booking;
import com.example.project_final_cinema.model.BookingItem;
import com.example.project_final_cinema.model.Ticket;
import org.junit.Test;

public class TicketQrPayloadTest {
    @Test
    public void create_buildsOneCodeForTheWholeBooking() {
        Booking booking = new Booking();
        booking.setId("11111111-1111-4111-8111-111111111111");
        booking.setBookingCode("CIN-DEMO1234");
        BookingItem item = new BookingItem();
        item.setBooking(booking);
        Ticket ticket = new Ticket();
        ticket.setBookingItem(item);

        assertEquals("CINEAPP|1|BOOKING|11111111-1111-4111-8111-111111111111|CIN-DEMO1234",
                TicketQrPayload.create(ticket));
    }

    @Test
    public void create_returnsEmptyWhenBookingDataIsMissing() {
        assertEquals("", TicketQrPayload.create(new Ticket()));
    }
}
