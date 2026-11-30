package com.example.project_final_cinema.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.List;
import com.example.project_final_cinema.model.ShowtimeDate;
import org.junit.Test;

public class ShowtimeRepositoryTest {
    @Test public void generateDatesFromStartsAtUpcomingReleaseDate() {
        List<ShowtimeDate> dates = ShowtimeRepository.generateDatesFrom(
                "2026-12-10", 3, "Asia/Ho_Chi_Minh");
        assertEquals(3, dates.size());
        assertEquals("2026-12-10", dates.get(0).getDateYmd());
        assertEquals("2026-12-12", dates.get(2).getDateYmd());
    }

    @Test public void generateDatesFromRejectsInvalidDate() {
        assertTrue(ShowtimeRepository.generateDatesFrom(
                "2026-02-30", 3, "Asia/Ho_Chi_Minh").isEmpty());
    }
}
