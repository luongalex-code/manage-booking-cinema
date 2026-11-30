package com.example.project_final_cinema.ui.admin;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import org.junit.Test;

public final class AdminHierarchyFilterTest {
    @Test public void roomIsFilteredByCinemaId() {
        JsonObject room = item("cinema_id", "cinema-a", "room_id", "room-a");
        assertTrue(AdminEntityAdapter.matchesHierarchy("rooms", room, "cinema-a", ""));
        assertFalse(AdminEntityAdapter.matchesHierarchy("rooms", room, "cinema-b", ""));
    }

    @Test public void seatIsFilteredByCinemaThenRoom() {
        JsonObject seat = item("cinema_id", "cinema-a", "room_id", "room-a");
        assertTrue(AdminEntityAdapter.matchesHierarchy("seats", seat, "cinema-a", "room-a"));
        assertFalse(AdminEntityAdapter.matchesHierarchy("seats", seat, "cinema-a", "room-b"));
        assertFalse(AdminEntityAdapter.matchesHierarchy("seats", seat, "cinema-b", "room-a"));
    }

    @Test public void bulkSeatRangeIsLimitedToFiftySeats() {
        assertTrue(AdminEditorActivity.validSeatRange(1, 50));
        assertFalse(AdminEditorActivity.validSeatRange(1, 51));
        assertFalse(AdminEditorActivity.validSeatRange(5, 4));
    }

    private static JsonObject item(String key1,String value1,String key2,String value2) {
        JsonObject item=new JsonObject();item.addProperty(key1,value1);item.addProperty(key2,value2);return item;
    }
}
