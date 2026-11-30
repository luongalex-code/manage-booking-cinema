package com.example.project_final_cinema.ui.tickets;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.example.project_final_cinema.model.Ticket;
import org.junit.Test;

public final class MyTicketsViewModelTest {
    @Test public void cancelledTicketsAreNotWatched() {
        assertFalse(MyTicketsViewModel.matchesFilter(ticket("VOID"),
                MyTicketsViewModel.FilterType.WATCHED));
        assertFalse(MyTicketsViewModel.matchesFilter(ticket("CANCELLED"),
                MyTicketsViewModel.FilterType.WATCHED));
        assertTrue(MyTicketsViewModel.matchesFilter(ticket("USED"),
                MyTicketsViewModel.FilterType.WATCHED));
    }

    private static Ticket ticket(String status) {
        Ticket ticket = new Ticket();
        ticket.setStatus(status);
        return ticket;
    }
}
