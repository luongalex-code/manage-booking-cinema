package com.example.project_final_cinema.ui.admin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class AdminTicketQrTest {
    @Test public void parse_acceptsCineAppBookingQr() {
        AdminTicketQr.Parsed parsed = AdminTicketQr.parse(
                "CINEAPP|1|BOOKING|11111111-1111-4111-8111-111111111111|CIN-DEMO1234");
        assertNotNull(parsed);
        assertEquals("11111111-1111-4111-8111-111111111111", parsed.bookingId);
        assertEquals("CIN-DEMO1234", parsed.bookingCode);
    }

    @Test public void parse_rejectsForeignOrMalformedQr() {
        assertNull(AdminTicketQr.parse("https://example.com"));
        assertNull(AdminTicketQr.parse("CINEAPP|1|BOOKING|bad-id|CIN-DEMO1234"));
    }
}
