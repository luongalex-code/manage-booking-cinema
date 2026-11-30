package com.example.project_final_cinema.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import org.junit.Test;

public final class CancelBookingResponseTest {
    @Test public void mapsSuccessfulDemoRefund() {
        TicketApi.CancelBookingResponse result = new Gson().fromJson(
                "{\"success\":true,\"released_seat_count\":2,"
                        + "\"refund_status\":\"SUCCEEDED\",\"refund_amount_vnd\":180000,"
                        + "\"refund_reference\":\"DEMO-REFUND-ABC\","
                        + "\"payment_provider\":\"VNPAY\"}",
                TicketApi.CancelBookingResponse.class);

        assertTrue(result.isSuccess());
        assertTrue(result.isRefunded());
        assertEquals(2, result.getReleasedSeatCount());
        assertEquals(180_000L, result.getRefundAmountVnd());
        assertEquals("DEMO-REFUND-ABC", result.getRefundReference());
        assertEquals("VNPAY", result.getPaymentProvider());
    }

    @Test public void oldBookingWithoutPaymentIsNotReportedAsRefunded() {
        TicketApi.CancelBookingResponse result = new Gson().fromJson(
                "{\"success\":true,\"refund_status\":\"NOT_APPLICABLE\"}",
                TicketApi.CancelBookingResponse.class);

        assertFalse(result.isRefunded());
        assertEquals(0L, result.getRefundAmountVnd());
    }
}
