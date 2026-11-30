package com.example.project_final_cinema.ui.booking;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class BookingConfirmationViewModelTest {
    @Test public void deadlineUsesServerWindowAndReceiptTime() {
        long deadline = BookingConfirmationViewModel.calculateDeadlineMillis(
                "2026-11-30T12:10:00.123456+00:00",
                "2026-11-30T12:00:00.123456+00:00",
                1_000_000L,
                60);

        assertEquals(1_600_000L, deadline);
    }

    @Test public void deadlineFallsBackToDurationForInvalidServerTime() {
        assertEquals(1_600_000L, BookingConfirmationViewModel.calculateDeadlineMillis(
                null, null, 1_000_000L, 600));
    }

    @Test public void paymentRequestIdSurvivesViewModelRecreation() {
        String bookingId = "11111111-1111-1111-1111-111111111111";
        assertEquals(BookingConfirmationViewModel.paymentRequestId(bookingId),
                BookingConfirmationViewModel.paymentRequestId(bookingId));
    }
}
