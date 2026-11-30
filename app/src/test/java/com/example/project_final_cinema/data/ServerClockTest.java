package com.example.project_final_cinema.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public final class ServerClockTest {
    @Test public void parsesHttpDateAsUtc() {
        assertEquals(Long.valueOf(1_784_509_845_000L), ServerClock.parse("Mon, 20 Jul 2026 01:10:45 GMT"));
    }

    @Test public void invalidHttpDateIsIgnored() {
        assertNull(ServerClock.parse("not-a-date"));
    }
}
