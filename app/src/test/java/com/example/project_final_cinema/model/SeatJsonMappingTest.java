package com.example.project_final_cinema.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import org.junit.Test;

public class SeatJsonMappingTest {
    @Test
    public void mapsSeatIdReturnedBySeatAvailabilityView() {
        Seat seat = new Gson().fromJson("{\"seat_id\":\"11111111-1111-4111-8111-111111111111\","
                + "\"seat_code\":\"A3\",\"row_label\":\"A\",\"seat_number\":3,"
                + "\"seat_category\":\"STANDARD\",\"display_state\":\"AVAILABLE\"}", Seat.class);

        assertEquals("11111111-1111-4111-8111-111111111111", seat.getId());
        assertEquals("A3", seat.getSeatCode());
        assertTrue(seat.isAvailable());
    }
}
